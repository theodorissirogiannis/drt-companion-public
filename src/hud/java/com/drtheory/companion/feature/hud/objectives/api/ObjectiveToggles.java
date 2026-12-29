package com.drtheory.companion.feature.hud.objectives.api;

import com.drtheory.companion.feature.hud.HudSettings;
import com.drtheory.companion.platform.hudtext.parse.BarRules;
import com.drtheory.companion.platform.hudtext.parse.DrPanels;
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
        QUEST_CARD,
        /** DR's player bar ("Lv .. HP .."). */
        PLAYER_BAR,
        /** DR's zone pop-up bar. */
        ZONE_POPUP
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
            boolean tierlock,
            boolean playerBar,
            boolean zonePopup) {

        /** The switches before the player bar and zone pop-up got theirs (both on). */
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
                boolean namedElite,
                boolean tierlock) {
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
                    tierlock,
                    true,
                    true);
        }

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
            return new Switches(true, true, true, true, true, true, true, true, true, true, true, true, true);
        }

        /** The switches as the settings hold them now. */
        public static Switches current() {
            return new Switches(
                    HudSettings.OBJ_SPAWN_PROGRESS.get(),
                    HudSettings.OBJ_ELITE_CARDS.get(),
                    HudSettings.OBJ_QUEST_CARDS.get(),
                    HudSettings.OBJ_HEADHUNTER.get(),
                    HudSettings.OBJ_HOT_ZONE.get(),
                    HudSettings.OBJ_DUNGEON.get(),
                    HudSettings.OBJ_CONQUEST.get(),
                    HudSettings.OBJ_RIFT.get(),
                    HudSettings.OBJ_GATEWAY.get(),
                    HudSettings.OBJ_NAMED_ELITE.get(),
                    HudSettings.OBJ_TIERLOCK.get(),
                    HudSettings.OBJ_PLAYER_BAR.get(),
                    HudSettings.OBJ_ZONE_POPUP.get());
        }

        public boolean on(Separate s) {
            return switch (s) {
                case SPAWN_PROGRESS -> spawnProgress;
                case ELITE_CARD -> eliteCards;
                case QUEST_CARD -> questCards;
                case PLAYER_BAR -> playerBar;
                case ZONE_POPUP -> zonePopup;
            };
        }

        public boolean on(Part p) {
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
        if (kind == BarRules.PLAYER_BAR) return Separate.PLAYER_BAR;
        if (kind == BarRules.ZONE_POPUP) return Separate.ZONE_POPUP;
        if (kind != BarRules.ELITE) return null;
        return right != null && right.startsWith("Spawn ") ? Separate.SPAWN_PROGRESS : Separate.ELITE_CARD;
    }

    /** Whether DRT draws this bar: false hands it back to DR's own display. A bar with no switch is always DRT's. */
    public static boolean drtDraws(int kind, String right, Switches s) {
        Separate sep = separateOf(kind, right);
        return sep == null || s.on(sep);
    }

    /** The part of DR's panel bar an objective belongs to, or null for one with no switch (quests, other entries). */
    public static @Nullable Part partOf(DrPanels.Kind kind) {
        return switch (kind) {
            case HEADHUNTER -> Part.HEADHUNTER;
            case HOT_ZONE -> Part.HOT_ZONE;
            case DUNGEON -> Part.DUNGEON;
            case CONQUEST -> Part.CONQUEST;
            case RIFT_TEAR -> Part.RIFT;
            case GATEWAY -> Part.GATEWAY;
            case NAMED_ELITE -> Part.NAMED_ELITE;
            case TIERLOCK -> Part.TIERLOCK;
            case QUEST, PARCHMENT, REFINERY, OTHER -> null;
        };
    }

    private ObjectiveToggles() {}
}
