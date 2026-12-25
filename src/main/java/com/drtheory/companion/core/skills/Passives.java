package com.drtheory.companion.core.skills;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/**
 * Which skill-tree passives are working now, as status lines (owner's list, 2026-12-24: only the bonuses that depend on time
 * or a condition). Fed by kills, combat lines, the HP share, blocking and Speed; a passive shows only with points in it. Pure.
 *
 * <ul>
 *   <li>On a kill: Adrenaline (8 s), Soul Harvest (its "Current" seconds), Leech (5 s).
 *   <li>At the start of a fight (a combat line after {@link #COMBAT_MS} without one): Analysis, Adroitness, Ambush and First
 *       Strike for 4 s plus It's Just My Nature's seconds.
 *   <li>Below 50 % HP: Arcane Obscurity, Mortal Transmutation, Blood Transfusion, Necrotic Invigoration; below 25 %: Undying.
 *   <li>In a fight: Gladiator and Juggernaut, one stack a second up to their value.
 *   <li>Bloodthirsty (Berserk's modifier, when chosen): 12 % life steal for 10 s after Berserk wears off.
 *   <li>Defender while blocking and 4 s after; Relentless Pursuit while a Speed it may have given lasts (not for a Rogue,
 *       whose The Fast gives Speed).
 * </ul>
 */
public final class Passives {

    /** A fight lasts this long after its last combat line (DR's "PvE Combat" timer). */
    public static final long COMBAT_MS = 6000L;

    /**
     * One status line. {@code end} 0: it lasts while its condition holds; {@code stacks} / {@code max} for a stacking one (else
     * 0).
     */
    public record Line(String name, String text, long start, long end, int stacks, int max) {}

    private static final String[] START = {"Analysis", "Adroitness", "Ambush", "First Strike"};

    private final Function<String, SkillTree.@Nullable Node> tree;
    private long killAt = -1, fightStart = -1, lastCombat = -1, blockedAt = -1, berserkEnded = -1;

    /** Bloodthirsty's life steal after Berserk ends, as its hover says ("For 10 seconds after Berserk ends, gain 12% Life Steal"). */
    static final long BLOODTHIRSTY_MS = 10_000L;

    /** {@code tree} gives a node of the player's tree by name, null when unknown. */
    public Passives(Function<String, SkillTree.@Nullable Node> tree) {
        this.tree = tree;
    }

    public void kill(long now) {
        killAt = now;
    }

    public void combatLine(long now) {
        if (!inFight(now)) fightStart = now;
        lastCombat = now;
    }

    /** The player's class ability {@code ability} wore off ("&lt;you&gt;'s Berserk has worn off."). */
    public void abilityEnded(String ability, long now) {
        if ("Berserk".equals(ability)) berserkEnded = now;
    }

    public void blocking(long now) {
        blockedAt = now;
    }

    public void reset() {
        killAt = fightStart = lastCombat = blockedAt = berserkEnded = -1;
    }

    private boolean inFight(long now) {
        return lastCombat >= 0 && now - lastCombat < COMBAT_MS;
    }

    private SkillTree.@Nullable Node has(String name) {
        SkillTree.Node n = tree.apply(name);
        return n != null && n.level() > 0 ? n : null;
    }

    /**
     * The lines working at {@code now}. {@code hp} is the HP share (0–1, negative when unknown), {@code speedLeftMs} the
     * Speed effect's time left (0 without one), {@code rogue} whether the player's class is Rogue.
     */
    public List<Line> active(long now, float hp, long speedLeftMs, boolean rogue) {
        List<Line> out = new ArrayList<>();
        if (killAt >= 0) {
            timed(out, "Adrenaline", "+%s energy regen", killAt, 8000L, now);
            SkillTree.Node soul = has("Soul Harvest");
            if (soul != null) timed(out, "Soul Harvest", "Strength", killAt, Math.round(soul.value() * 1000), now);
            timed(out, "Leech", "+%s life steal", killAt, 5000L, now);
        }
        if (fightStart >= 0) {
            SkillTree.Node nature = has("It's Just My Nature");
            long len = 4000L + (nature == null ? 0 : Math.round(nature.value() * 1000));
            String[] texts = {"+%s accuracy", "+%s execute chance", "+%s DPS", "+%s crit chance"};
            for (int i = 0; i < START.length; i++) timed(out, START[i], texts[i], fightStart, len, now);
        }
        if (hp >= 0 && hp < 0.5F) {
            held(out, "Arcane Obscurity", "+%s reflect and thorns");
            held(out, "Mortal Transmutation", "+%s life steal");
            held(out, "Blood Transfusion", "+%s HP recovery");
            held(out, "Necrotic Invigoration", "+%s energy regen");
            if (hp < 0.25F) held(out, "Undying", "Resistance +%s");
        }
        if (inFight(now) && fightStart >= 0) {
            int secs = (int) ((now - fightStart) / 1000L);
            stacking(out, "Gladiator", "+%d%% healing", secs, now);
            stacking(out, "Juggernaut", "+%d armour", secs, now);
        }
        if (berserkEnded >= 0 && has("Bloodthirsty") != null && now < berserkEnded + BLOODTHIRSTY_MS)
            out.add(new Line("Bloodthirsty", "+12% life steal", berserkEnded, berserkEnded + BLOODTHIRSTY_MS, 0, 0));
        if (blockedAt >= 0) timed(out, "Defender", "+%s armour", blockedAt, 4000L, now);
        SkillTree.Node pursuit = has("Relentless Pursuit");
        if (pursuit != null && !rogue && speedLeftMs > 0)
            out.add(new Line("Relentless Pursuit", "Speed", now, now + speedLeftMs, 0, 0));
        return out;
    }

    private void timed(List<Line> out, String name, String text, long from, long len, long now) {
        SkillTree.Node n = has(name);
        if (n == null || len <= 0 || now >= from + len) return;
        out.add(new Line(name, String.format(text, n.current()), from, from + len, 0, 0));
    }

    private void held(List<Line> out, String name, String text) {
        SkillTree.Node n = has(name);
        if (n != null) out.add(new Line(name, String.format(text, n.current()), 0, 0, 0, 0));
    }

    private void stacking(List<Line> out, String name, String text, int secs, long now) {
        SkillTree.Node n = has(name);
        if (n == null) return;
        int max = (int) Math.round(n.value());
        if (max <= 0) return;
        int k = Math.min(secs, max);
        out.add(new Line(name, String.format(text, k), fightStart, 0, k, max));
    }
}
