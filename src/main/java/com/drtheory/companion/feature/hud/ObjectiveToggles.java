package com.drtheory.companion.feature.hud;

import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.feature.hud.parse.BarRules;
import com.drtheory.companion.feature.hud.parse.DrPanels;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * The "Objectives" switches (pure rules over {@link Switches}).
 *
 * <p>DR's separate boss bars each have a switch that hands the bar back to DR's own display when it is off: the named elite's spawn
 * progress, the elite enemy cards and the quest cards ({@link Separate}, used by {@link BossBars#handles}). The parts inside DR's one
 * panel bar (Headhunter, Hot Zone, Dungeon, Conquest, Rift, Gateway, named elites and the mod's own Tierlock entry: {@link Part}) cannot be handed back one by one, so
 * their switches only hide that part in DRT's own drawing ({@link #filter}).
 */
public final class ObjectiveToggles {

    /** DR's separate bars that have a hand-back switch. */
    public enum Separate {
        SPAWN_PROGRESS,
        ELITE_CARD,
        QUEST_CARD
    }

    /** The parts of DR's panel bar that have a hide switch. */
    public enum Part {
        HEADHUNTER,
        HOT_ZONE,
        DUNGEON,
        CONQUEST,
        RIFT,
        GATEWAY,
        NAMED_ELITE,
        TIERLOCK
    }

    /** All eleven switches, true = DRT draws it. */
    public record Switches(
            boolean spawnProgress,
            boolean eliteCards,
            boolean questCards,
            boolean headhunter,
            boolean hotZone,
            boolean dungeon,
            boolean conquest,
            boolean rift,
            boolean gateway,
            boolean namedElite,
            boolean tierlock) {

        /** The ten switches of 3.1.0; the tierlock entry is on. */
        public Switches(
                boolean spawnProgress,
                boolean eliteCards,
                boolean questCards,
                boolean headhunter,
                boolean hotZone,
                boolean dungeon,
                boolean conquest,
                boolean rift,
                boolean gateway,
                boolean namedElite) {
            this(
                    spawnProgress,
                    eliteCards,
                    questCards,
                    headhunter,
                    hotZone,
                    dungeon,
                    conquest,
                    rift,
                    gateway,
                    namedElite,
                    true);
        }

        /** Every switch on, as a new install has them. */
        public static Switches allOn() {
            return new Switches(true, true, true, true, true, true, true, true, true, true, true);
        }

        /** The switches as the settings hold them now. */
        public static Switches current() {
            return new Switches(
                    Settings.OBJ_SPAWN_PROGRESS.get(),
                    Settings.OBJ_ELITE_CARDS.get(),
                    Settings.OBJ_QUEST_CARDS.get(),
                    Settings.OBJ_HEADHUNTER.get(),
                    Settings.OBJ_HOT_ZONE.get(),
                    Settings.OBJ_DUNGEON.get(),
                    Settings.OBJ_CONQUEST.get(),
                    Settings.OBJ_RIFT.get(),
                    Settings.OBJ_GATEWAY.get(),
                    Settings.OBJ_NAMED_ELITE.get(),
                    Settings.OBJ_TIERLOCK.get());
        }

        boolean on(Separate s) {
            return switch (s) {
                case SPAWN_PROGRESS -> spawnProgress;
                case ELITE_CARD -> eliteCards;
                case QUEST_CARD -> questCards;
            };
        }

        boolean on(Part p) {
            return switch (p) {
                case HEADHUNTER -> headhunter;
                case HOT_ZONE -> hotZone;
                case DUNGEON -> dungeon;
                case CONQUEST -> conquest;
                case RIFT -> rift;
                case GATEWAY -> gateway;
                case NAMED_ELITE -> namedElite;
                case TIERLOCK -> tierlock;
            };
        }
    }

    /**
     * Which separate bar a classified boss bar is, or null for one with no switch.
     *
     * @param kind the bar's {@link BarRules} kind; {@code right} its right-hand text ("Spawn 32/100" marks a spawn progress bar)
     */
    static @Nullable Separate separateOf(int kind, String right) {
        if (kind == BarRules.QUEST) return Separate.QUEST_CARD;
        if (kind != BarRules.ELITE) return null;
        return right != null && right.startsWith("Spawn ") ? Separate.SPAWN_PROGRESS : Separate.ELITE_CARD;
    }

    /** Whether DRT draws this bar: false hands it back to DR's own display. A bar with no switch is always DRT's. */
    static boolean drtDraws(int kind, String right, Switches s) {
        Separate sep = separateOf(kind, right);
        return sep == null || s.on(sep);
    }

    /** The part of DR's panel bar an objective belongs to, or null for one with no switch (quests, other entries). */
    static @Nullable Part partOf(DrPanels.Kind kind) {
        return switch (kind) {
            case HEADHUNTER -> Part.HEADHUNTER;
            case HOT_ZONE -> Part.HOT_ZONE;
            case DUNGEON -> Part.DUNGEON;
            case CONQUEST -> Part.CONQUEST;
            case RIFT_TEAR -> Part.RIFT;
            case GATEWAY -> Part.GATEWAY;
            case NAMED_ELITE -> Part.NAMED_ELITE;
            case TIERLOCK -> Part.TIERLOCK;
            case QUEST, REFINERY, OTHER -> null;
        };
    }

    /** The bars whose part is not switched off, in order. */
    static List<ObjectiveBars.Bar> filter(List<ObjectiveBars.Bar> bars, Switches s) {
        List<ObjectiveBars.Bar> out = new ArrayList<>(bars.size());
        for (ObjectiveBars.Bar b : bars) {
            Part p = partOf(b.kind());
            if (p == null || s.on(p)) out.add(b);
        }
        return out;
    }

    /** The bars to draw with the settings as they are now. */
    public static List<ObjectiveBars.Bar> filter(List<ObjectiveBars.Bar> bars) {
        return filter(bars, Switches.current());
    }

    private ObjectiveToggles() {}
}
