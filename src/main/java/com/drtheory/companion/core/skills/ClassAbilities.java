package com.drtheory.companion.core.skills;

import com.drtheory.companion.core.text.LineKinds;
import java.util.List;
import java.util.regex.Matcher;
import org.jspecify.annotations.Nullable;

/**
 * DR's four class abilities (The Fast, Divine Protection, Berserk, Death's Grasp): their names and chat spellings, how long
 * each runs, whether DR prints a "worn off" line, and the default cooldown lengths of the HUD's slots; also reads the three
 * chat lines about them. One table for every module (the passives, the ability slots, the combat module's attribution), so a
 * length is corrected in one place. Pure.
 */
public final class ClassAbilities {

    /** The default cooldown lengths of the status-row slots until a full cycle teaches the real one (owner's capture, 2026-11-28). */
    public static final long POTION_COOLDOWN_MS = 60_000L,
            DASH_COOLDOWN_MS = 7_000L,
            ABILITY_COOLDOWN_MS = 37_000L,
            ARTIFACT_COOLDOWN_MS = 4_000L;

    /** How long an ability DR announces but this table does not know is assumed to run, when no "worn off" line comes. */
    public static final long UNKNOWN_ACTIVE_MS = 30_000L;

    /**
     * One class ability. {@code activeMs}: how long it runs (owner's chat, 2026-12: Divine Protection 10 s in 27 casts, The Fast 8 s
     * in 457, Berserk 10 s). {@code wornOffLine}: whether DR prints "&lt;you&gt;'s X has worn off." (Death's Grasp does not).
     * {@code resetsStartOfCombat}: DR's text "Reset start-of-combat bonuses" (The Fast restarts Analysis, Adroitness, Ambush and First
     * Strike). {@code blastFromMs}/{@code blastToMs}: Death's Grasp's explosion window after the activation line (0 for the others): the ✾
     * lines come 5.1 to 5.3 s after it ({@link #GRASP_BLAST_TYPICAL_MS}, owner's tests 2026-12-24 and 12-26). {@code modifiers}: the
     * skill-tree modifiers that apply while it runs.
     */
    public record Ability(
            String name,
            List<String> spellings,
            long activeMs,
            boolean wornOffLine,
            boolean resetsStartOfCombat,
            long blastFromMs,
            long blastToMs,
            List<String> modifiers) {

        /**
         * Its default cooldown: DR's "Cooldown: N Seconds" from the skill dialog ({@link SkillCatalog}), {@link #ABILITY_COOLDOWN_MS}
         * when the catalog has none. A full cycle in the HUD teaches the real length over it.
         */
        public long cooldownMs() {
            SkillCatalog.AbilityEntry e = SkillCatalog.ability(name);
            return e == null ? ABILITY_COOLDOWN_MS : e.cooldownSeconds() * 1000L;
        }

        /** The class tree it belongs to ("Rogue", "Reaver", "Warrior", "Paladin"), from its first modifier. */
        public @Nullable String cls() {
            return SkillCatalog.classOf(modifiers.get(0));
        }

        /** Whether it has an explosion after its activation (Death's Grasp). */
        public boolean hasBlast() {
            return blastToMs > 0;
        }

        /** How long after the activation line the ability still counts as running when nothing ended it. */
        public long windowMs() {
            return Math.max(activeMs, blastToMs);
        }
    }

    public static final Ability THE_FAST = new Ability(
            "The Fast",
            List.of("The Fast"),
            8_000L,
            true,
            true,
            0,
            0,
            List.of("Executioner", "The Furious", "Invigorating Presence"));
    public static final Ability DIVINE_PROTECTION = new Ability(
            "Divine Protection",
            List.of("Divine Protection"),
            10_000L,
            true,
            false,
            0,
            0,
            List.of("The Phalanx", "Rejuvenation", "Undying Will", "Consecration"));
    public static final Ability BERSERK = new Ability(
            "Berserk",
            List.of("Berserk"),
            10_000L,
            true,
            false,
            0,
            0,
            List.of("Deadly Blows", "Ragnarok", "Iron Core"));
    /** DR's cooldown line spells it "Deaths Grasp". */
    public static final Ability DEATHS_GRASP = new Ability(
            "Death's Grasp",
            List.of("Death's Grasp", "Deaths Grasp"),
            5_000L,
            false,
            false,
            4_500L,
            7_000L,
            List.of("Binding", "Blood Siphon", "Bloodied Frenzy", "Empowered Cleave"));

    /** When Death's Grasp's explosion typically lands after the activation line (5.1 to 5.3 s). */
    public static final long GRASP_BLAST_TYPICAL_MS = 5_200L;

    private static final List<Ability> ALL = List.of(THE_FAST, DIVINE_PROTECTION, BERSERK, DEATHS_GRASP);

    private ClassAbilities() {}

    /** The four abilities. */
    public static List<Ability> all() {
        return ALL;
    }

    /** The ability a chat name means (any spelling), or null for anything else (an artifact, a typo). */
    public static @Nullable Ability of(String name) {
        String n = name.trim();
        for (Ability a : ALL) for (String s : a.spellings()) if (s.equalsIgnoreCase(n)) return a;
        return null;
    }

    /** The canonical name of {@code name} when it is a class ability, else {@code name} trimmed. */
    public static String canonical(String name) {
        Ability a = of(name);
        return a != null ? a.name() : name.trim();
    }

    /** The class ability that lists {@code modifier} among its modifiers, or null. */
    public static @Nullable Ability ofModifier(String modifier) {
        for (Ability a : ALL) if (a.modifiers().contains(modifier)) return a;
        return null;
    }

    /** Every spelling of every class ability, as a regex alternation for the action bar's "[5s]" timers. */
    public static String namesRegex() {
        StringBuilder sb = new StringBuilder();
        for (Ability a : ALL)
            for (String s : a.spellings())
                sb.append(sb.length() == 0 ? "" : "|").append(java.util.regex.Pattern.quote(s));
        return sb.toString();
    }

    /**
     * A chat line about an ability: {@code player} the one named (null for a cooldown line, which names nobody), {@code name}
     * as the line wrote it, {@code ability} the class ability it means (null for an artifact or an unknown name), {@code secs}
     * the cooldown's seconds (0 for the other kinds).
     */
    public record Line(
            Kind kind,
            @Nullable String player,
            String name,
            @Nullable Ability ability,
            int secs) {}

    /** What a chat line says about an ability. */
    public enum Kind {
        ACTIVATED,
        WORN_OFF,
        COOLDOWN
    }

    /**
     * The line the ability timers act on: {@code me}'s own ability activated or worn off, or any on-cooldown line; null for
     * anything else (another player's ability, a line about something else).
     */
    public static @Nullable Line parse(String clean, @Nullable String me) {
        Line l = activated(clean);
        if (l != null && me != null && me.equals(l.player())) return l;
        l = wornOff(clean);
        if (l != null && me != null && me.equals(l.player())) return l;
        return onCooldown(clean);
    }

    /** "[DOG] Player1 has activated The Fast." */
    public static @Nullable Line activated(String clean) {
        Matcher m = LineKinds.ABILITY_ACTIVATED.matcher(clean);
        return m.matches() ? new Line(Kind.ACTIVATED, m.group(1), m.group(2).trim(), of(m.group(2)), 0) : null;
    }

    /** "[DOG] Player1's The Fast has worn off." */
    public static @Nullable Line wornOff(String clean) {
        Matcher m = LineKinds.ABILITY_WORN_OFF.matcher(clean);
        return m.matches() ? new Line(Kind.WORN_OFF, m.group(1), m.group(2).trim(), of(m.group(2)), 0) : null;
    }

    /** "The Fast is on cooldown for another 34s." (also "Deaths Grasp", and an artifact's own line). */
    public static @Nullable Line onCooldown(String clean) {
        Matcher m = LineKinds.ABILITY_ON_COOLDOWN.matcher(clean);
        return m.matches()
                ? new Line(Kind.COOLDOWN, null, m.group(1).trim(), of(m.group(1)), Integer.parseInt(m.group(2)))
                : null;
    }
}
