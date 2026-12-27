package com.drtheory.companion.core.skills;

import com.drtheory.companion.core.combat.AbilityState;
import com.drtheory.companion.core.combat.Names;
import com.drtheory.companion.core.text.LineKinds;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.regex.Matcher;
import org.jspecify.annotations.Nullable;

/**
 * Which skill-tree passives are working now, as status lines (owner's list, 2026-12-24: only the bonuses that depend on time
 * or a condition). Fed by kills, combat lines, the HP share, blocking and Speed; a passive shows only with points in it. Pure.
 *
 * <ul>
 *   <li>On a kill: Adrenaline (8 s), Soul Harvest (its "Current" seconds), Leech (5 s).
 *   <li>At the start of a fight (a hit dealt, a hit taken from a mob or player, or a combat notice, after {@link #COMBAT_MS}
 *       without one; fall, lava and other environment damage and heals are no fight): Analysis, Adroitness, Ambush and First
 *       Strike for 4 s plus It's Just My Nature's seconds.
 *   <li>Below 50 % HP: Arcane Obscurity, Mortal Transmutation, Blood Transfusion, Necrotic Invigoration; below 25 %: Undying.
 *   <li>In a fight: Gladiator and Juggernaut, one stack a second up to their value.
 *   <li>Champion: 2 % armour a second in a fight, up to its value. Overwhelming Odds: cooldown recovery per hostile mob
 *       within 25 blocks (up to 5).
 *   <li>Bloodthirsty (Berserk's modifier, when chosen): 12 % life steal for 10 s after Berserk wears off.
 *   <li>Defender while blocking and 4 s after; Relentless Pursuit while a Speed it may have given lasts (not for a Rogue,
 *       whose The Fast gives Speed).
 *   <li>Allies (party or guild members) within 15 blocks: Strength in Numbers (per ally, up to 4) and Zeal Aura; Guardian
 *       Angel while one of them is below 50 % HP. Devotion Aura and Cleansing Aura also work on you alone, so they show no
 *       row (owner, 2026-12-26: no always-on passive).
 *   <li>A chosen skill modifier while its ability lasts: The Phalanx, Rejuvenation, Undying Will and Consecration during
 *       Divine Protection, Invigorating Presence, Executioner and The Furious during The Fast, Deadly Blows, Ragnarok and Iron
 *       Core during Berserk, Bloodied Frenzy and Empowered Cleave during Death's Grasp (until its
 *       explosion, or the end of its window). Which ability runs, and for how long, is the shared {@link AbilityState}
 *       ({@link ClassAbilities} holds the lengths); this class only reads it.
 * </ul>
 *
 * <p>An active ability keeps running across a world change (owner, 2026-12-26: a realm or dungeon teleport does not cancel
 * Divine Protection, The Fast, Berserk or Death's Grasp): {@link #leftWorld} forgets the fight, kill and block timers and the
 * counts, never an ability; a disconnect clears them with {@link AbilityState#clear}.
 */
public final class Passives {

    /** A fight lasts this long after its last combat line (DR's "PvE Combat" timer). */
    public static final long COMBAT_MS = 6000L;
    /** After a combat line, the time the fight lasts before DR's action bar shows its combat timer. */
    static final long GRACE_MS = 1500L;

    private long drCombatEnd = -1;

    /** The tail of a held line that depends on the HP share, and of one that depends on allies nearby. */
    public static final String LOW_HP = "low HP", NEARBY = "nearby";

    /**
     * One status line. {@code end} 0: it lasts while its condition holds, {@code held} names that condition ({@link #LOW_HP},
     * {@link #NEARBY}); {@code stacks} / {@code max} for a stacking one (else 0).
     */
    public record Line(String name, String text, long start, long end, int stacks, int max, String held) {
        public Line(String name, String text, long start, long end, int stacks, int max) {
            this(name, text, start, end, stacks, max, LOW_HP);
        }
    }

    /** What makes a row show; the HUD's settings switch rows by group. */
    public enum Group {
        KILL,
        FIGHT_START,
        LOW_HP,
        STACKING,
        NEARBY,
        MODIFIER,
        OTHER
    }

    private static final java.util.Map<String, Group> GROUPS = java.util.Map.ofEntries(
            java.util.Map.entry("Adrenaline", Group.KILL),
            java.util.Map.entry("Soul Harvest", Group.KILL),
            java.util.Map.entry("Leech", Group.KILL),
            java.util.Map.entry("Analysis", Group.FIGHT_START),
            java.util.Map.entry("Adroitness", Group.FIGHT_START),
            java.util.Map.entry("Ambush", Group.FIGHT_START),
            java.util.Map.entry("First Strike", Group.FIGHT_START),
            java.util.Map.entry("Arcane Obscurity", Group.LOW_HP),
            java.util.Map.entry("Mortal Transmutation", Group.LOW_HP),
            java.util.Map.entry("Blood Transfusion", Group.LOW_HP),
            java.util.Map.entry("Necrotic Invigoration", Group.LOW_HP),
            java.util.Map.entry("Undying", Group.LOW_HP),
            java.util.Map.entry("Gladiator", Group.STACKING),
            java.util.Map.entry("Juggernaut", Group.STACKING),
            java.util.Map.entry("Champion", Group.STACKING),
            java.util.Map.entry("Strength in Numbers", Group.NEARBY),
            java.util.Map.entry("Zeal Aura", Group.NEARBY),
            java.util.Map.entry("Guardian Angel", Group.NEARBY),
            java.util.Map.entry("Overwhelming Odds", Group.NEARBY),
            java.util.Map.entry("Bloodthirsty", Group.MODIFIER),
            java.util.Map.entry("The Phalanx", Group.MODIFIER),
            java.util.Map.entry("Rejuvenation", Group.MODIFIER),
            java.util.Map.entry("Undying Will", Group.MODIFIER),
            java.util.Map.entry("Consecration", Group.MODIFIER),
            java.util.Map.entry("Invigorating Presence", Group.MODIFIER),
            java.util.Map.entry("Executioner", Group.MODIFIER),
            java.util.Map.entry("The Furious", Group.MODIFIER),
            java.util.Map.entry("Deadly Blows", Group.MODIFIER),
            java.util.Map.entry("Ragnarok", Group.MODIFIER),
            java.util.Map.entry("Iron Core", Group.MODIFIER),
            java.util.Map.entry("Bloodied Frenzy", Group.MODIFIER),
            java.util.Map.entry("Empowered Cleave", Group.MODIFIER));

    private static final List<String> ROWS = List.of(
            "Adrenaline",
            "Soul Harvest",
            "Leech",
            "Analysis",
            "Adroitness",
            "Ambush",
            "First Strike",
            "Arcane Obscurity",
            "Mortal Transmutation",
            "Blood Transfusion",
            "Necrotic Invigoration",
            "Undying",
            "Gladiator",
            "Juggernaut",
            "Champion",
            "Strength in Numbers",
            "Zeal Aura",
            "Guardian Angel",
            "Overwhelming Odds",
            "Bloodthirsty",
            "The Phalanx",
            "Rejuvenation",
            "Undying Will",
            "Consecration",
            "Invigorating Presence",
            "Executioner",
            "The Furious",
            "Deadly Blows",
            "Ragnarok",
            "Iron Core",
            "Bloodied Frenzy",
            "Empowered Cleave",
            "Defender",
            "Relentless Pursuit");

    /** The name of every row {@link #active} can emit, in menu order; each has a HUD setting of its own. */
    public static List<String> rowNames() {
        return ROWS;
    }

    /** The group of the row for node {@code name}; {@link Group#OTHER} (Defender, Relentless Pursuit) when it has none. */
    public static Group group(String name) {
        return GROUPS.getOrDefault(name, Group.OTHER);
    }

    private static final String[] START = {"Analysis", "Adroitness", "Ambush", "First Strike"};

    private final Function<String, SkillTree.@Nullable Node> tree;
    private final AbilityState abilities;
    private long killAt = -1, fightStart = -1, lastCombat = -1, blockedAt = -1;
    /** The newest start-of-combat reset (The Fast) already left behind by a world change: only a later one counts. */
    private long resetsSeen = -1;

    private int alliesNear, alliesLow, enemiesNear;

    /** Overwhelming Odds counts at most this many enemies. */
    static final int ENEMIES_MAX = 5;

    /** Bloodthirsty's life steal after Berserk ends, as its hover says ("For 10 seconds after Berserk ends, gain 12% Life Steal"). */
    static final long BLOODTHIRSTY_MS = 10_000L;

    /** {@code tree} gives a node of the player's tree by name, null when unknown; {@code abilities} says which ability runs. */
    public Passives(Function<String, SkillTree.@Nullable Node> tree, AbilityState abilities) {
        this.tree = tree;
        this.abilities = abilities;
    }

    /** The running class abilities this reads (written by the chat table, or by a test). */
    public AbilityState abilities() {
        return abilities;
    }

    public void kill(long now) {
        killAt = now;
    }

    /** A combat line ({@code LineKinds.isCombatLine}): only one that {@link #fightLine} accepts starts or extends a fight. */
    public void combatLine(String clean, long now) {
        if (fightLine(clean)) combatLine(now);
    }

    /**
     * Whether a combat line is part of a fight: a hit dealt, a hit taken from a mob or player, or a combat notice. Not a heal,
     * and not damage from the environment ("-900 HP (FALL)", "LAVA", "IN FIRE"), which DR names in capitals.
     */
    static boolean fightLine(String clean) {
        String s = clean.trim();
        if (LineKinds.COMBAT_OUT.matcher(s).matches()
                || LineKinds.COMBAT_NOTICE.matcher(s).matches()) return true;
        Matcher in = LineKinds.COMBAT_IN.matcher(s);
        return in.matches() && !Names.environment(in.group(3));
    }

    /** Another world (a realm, a dungeon, a teleport): the fight and the kill and block timers are over; abilities run on. */
    public void leftWorld() {
        killAt = fightStart = lastCombat = blockedAt = -1;
        resetsSeen = lastReset();
        alliesNear = alliesLow = enemiesNear = 0;
    }

    public void combatLine(long now) {
        if (!inFight(now)) fightStart = now;
        lastCombat = now;
    }

    /** Allies (party or guild members) within 15 blocks now, and how many of them are below 50 % HP. */
    public void allies(int near, int low) {
        alliesNear = Math.max(0, near);
        alliesLow = Math.max(0, Math.min(low, alliesNear));
    }

    /** Hostile mobs within 25 blocks now. */
    public void enemies(int near) {
        enemiesNear = Math.max(0, near);
    }

    public void blocking(long now) {
        blockedAt = now;
    }

    public void reset() {
        drCombatEnd = -1;
        killAt = fightStart = lastCombat = blockedAt = -1;
        resetsSeen = lastReset();
        alliesNear = alliesLow = enemiesNear = 0;
    }

    /** When the player last activated an ability that resets the start-of-combat bonuses (The Fast), -1 never. */
    private long lastReset() {
        long at = -1;
        for (ClassAbilities.Ability a : ClassAbilities.all())
            if (a.resetsStartOfCombat()) at = Math.max(at, abilities.startedAt(a.name()));
        return at;
    }

    /** When the start-of-combat window began: the fight's start, or a later activation of an ability that resets it; -1 when neither. */
    private long startWindow() {
        long reset = lastReset();
        return reset > resetsSeen ? Math.max(fightStart, reset) : fightStart;
    }

    /**
     * In a fight: while DR's own combat timer runs once it is known (so Shadowmeld's shorter timer and Scoundrel's drop out of
     * combat count as DR counts them), or {@link #GRACE_MS} after a combat line before the action bar shows the timer;
     * {@link #COMBAT_MS} after the last combat line while DR's timer is not known.
     */
    private boolean inFight(long now) {
        if (lastCombat < 0) return false;
        if (drCombatEnd < 0) return now - lastCombat < COMBAT_MS;
        return drCombatEnd > now || now - lastCombat < GRACE_MS;
    }

    /** DR's combat timer: -1 not known, 0 ended, else when it runs out (see the HUD's action-bar timers). */
    public void drCombat(long endsAt) {
        drCombatEnd = endsAt;
    }

    private SkillTree.@Nullable Node has(String name) {
        SkillTree.Node n = tree.apply(name);
        return n != null && n.isTaken() ? n : null;
    }

    /**
     * The lines working at {@code now}. {@code hp} is the HP share (0–1, negative when unknown), {@code speedLeftMs} the
     * Speed effect's time left (0 without one), {@code rogue} whether the player's class is Rogue.
     */
    public List<Line> active(long now, float hp, long speedLeftMs, boolean rogue) {
        return active(now, hp, speedLeftMs, rogue, 0);
    }

    /** As {@link #active(long, float, long, boolean)}; {@code weaponTier} is the held main-hand weapon's tier (0 none), for The Furious. */
    public List<Line> active(long now, float hp, long speedLeftMs, boolean rogue, int weaponTier) {
        List<Line> out = new ArrayList<>();
        if (killAt >= 0) {
            timed(out, "Adrenaline", "+%s Nrg/s", killAt, 8000L, now);
            SkillTree.Node soul = has("Soul Harvest");
            if (soul != null) timed(out, "Soul Harvest", "Strength", killAt, Math.round(soul.value() * 1000), now);
            timed(out, "Leech", "+%s%% Lifesteal", killAt, 5000L, now);
        }
        long window = startWindow();
        if (window >= 0) {
            SkillTree.Node nature = has("It's Just My Nature");
            long len = 4000L + (nature == null ? 0 : Math.round(nature.value() * 1000));
            String[] texts = {"+%s%% Acc", "+%s%% Execute", "+%s%% DPS", "+%s%% Crit"};
            for (int i = 0; i < START.length; i++) timed(out, START[i], texts[i], window, len, now);
        }
        if (hp >= 0 && hp < 0.5F) {
            held(out, "Arcane Obscurity", "+%s%% Reflect & Thorns");
            held(out, "Mortal Transmutation", "+%s%% Lifesteal");
            held(out, "Blood Transfusion", "+%s HP/s");
            held(out, "Necrotic Invigoration", "+%s Nrg/s");
            if (hp < 0.25F) held(out, "Undying", "Resistance %s");
        }
        if (inFight(now) && fightStart >= 0) {
            int secs = (int) ((now - fightStart) / 1000L);
            stacking(out, "Gladiator", "+%d%% Healing", secs, now);
            stacking(out, "Juggernaut", "+%d Armor", secs, now);
            SkillTree.Node champion = has("Champion");
            int cap = champion == null ? 0 : (int) Math.round(champion.value());
            if (cap > 0) {
                int k = Math.min(2 * secs, cap);
                out.add(new Line("Champion", "+" + k + "% Armor", fightStart, 0, k, cap));
            }
        }
        long berserkEnded = abilities.endedAt(ClassAbilities.BERSERK.name());
        if (berserkEnded >= 0 && has("Bloodthirsty") != null && now < berserkEnded + BLOODTHIRSTY_MS)
            out.add(new Line("Bloodthirsty", "+12% Lifesteal", berserkEnded, berserkEnded + BLOODTHIRSTY_MS, 0, 0));
        if (blockedAt >= 0) timed(out, "Defender", "+%s Armor", blockedAt, 4000L, now);
        SkillTree.Node numbers = has("Strength in Numbers");
        if (numbers != null && alliesNear > 0) {
            int k = Math.min(alliesNear, 4);
            out.add(new Line(
                    "Strength in Numbers",
                    "+" + number(numbers.value() * k) + "% HP (" + k + ")",
                    now,
                    0,
                    0,
                    0,
                    NEARBY));
        }
        SkillTree.Node zeal = has("Zeal Aura");
        if (zeal != null && alliesNear > 0)
            out.add(new Line(
                    "Zeal Aura", "+" + number(zeal.value()) + " Nrg/s (" + alliesNear + ")", now, 0, 0, 0, NEARBY));
        SkillTree.Node angel = has("Guardian Angel");
        if (angel != null && alliesLow > 0)
            out.add(new Line(
                    "Guardian Angel",
                    "+" + number(angel.value()) + " Armor (" + alliesLow + ")",
                    now,
                    0,
                    0,
                    0,
                    NEARBY));
        SkillTree.Node odds = has("Overwhelming Odds");
        if (odds != null && enemiesNear > 0) {
            int k = Math.min(enemiesNear, ENEMIES_MAX);
            String text = "+" + number(odds.value() * k) + "% CDR (" + enemiesNear + ")";
            out.add(new Line("Overwhelming Odds", text, now, 0, 0, 0, NEARBY));
        }
        modifier(out, "Deadly Blows", "+12% Crit", ClassAbilities.BERSERK, now);
        modifier(out, "Ragnarok", "+15% Block & Nrg/s", ClassAbilities.BERSERK, now);
        modifier(out, "Iron Core", "Impairness Immunity", ClassAbilities.BERSERK, now);
        modifier(out, "Executioner", "+15% Execute", ClassAbilities.THE_FAST, now);
        if (weaponTier > 0)
            modifier(out, "The Furious", "+" + 3 * weaponTier + " Pierce", ClassAbilities.THE_FAST, now);
        modifier(out, "The Phalanx", "Resistance", ClassAbilities.DIVINE_PROTECTION, now);
        modifier(out, "Rejuvenation", "+2% HP/s", ClassAbilities.DIVINE_PROTECTION, now);
        modifier(out, "Undying Will", "Slow Immunity", ClassAbilities.DIVINE_PROTECTION, now);
        modifier(out, "Consecration", "+25% Pure", ClassAbilities.DIVINE_PROTECTION, now);
        modifier(out, "Invigorating Presence", "Strength", ClassAbilities.THE_FAST, now);
        modifier(out, "Bloodied Frenzy", frenzyText(hp), ClassAbilities.DEATHS_GRASP, now);
        modifier(out, "Empowered Cleave", "+100% Cleave & Slow", ClassAbilities.DEATHS_GRASP, now);
        SkillTree.Node pursuit = has("Relentless Pursuit");
        if (pursuit != null && !rogue && speedLeftMs > 0)
            out.add(new Line("Relentless Pursuit", "Speed", now, now + speedLeftMs, 0, 0));
        return out;
    }

    /** A chosen modifier's row from its ability's start to its end. */
    private void modifier(List<Line> out, String name, String text, ClassAbilities.Ability ability, long now) {
        long from = abilities.activeSince(ability.name(), now);
        if (from < 0 || has(name) == null) return;
        out.add(new Line(name, text, from, abilities.endsAt(ability.name()), 0, 0));
    }

    /** Bloodied Frenzy: 0.75 % effect per 1 % of missing HP. */
    private static String frenzyText(float hp) {
        double pct = hp < 0 ? 0 : Math.round((1 - Math.min(1f, hp)) * 75 * 100) / 100.0;
        return "+" + number(pct) + "% Death's Grasp";
    }

    /** 1.5 and 2 as "1.5" and "2". */
    private static String number(double v) {
        return v == Math.rint(v) ? String.valueOf((long) v) : String.valueOf(Math.round(v * 100) / 100.0);
    }

    private void timed(List<Line> out, String name, String text, long from, long len, long now) {
        SkillTree.Node n = has(name);
        if (n == null || len <= 0 || now >= from + len) return;
        out.add(new Line(name, String.format(text, number(n.value())), from, from + len, 0, 0));
    }

    private void held(List<Line> out, String name, String text) {
        SkillTree.Node n = has(name);
        if (n != null) out.add(new Line(name, String.format(text, number(n.value())), 0, 0, 0, 0));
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
