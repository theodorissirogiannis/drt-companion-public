package com.drtheory.companion.platform.hudtext;

import com.drtheory.companion.core.text.Strip;
import com.drtheory.companion.platform.BossEvents;
import com.drtheory.companion.platform.hudtext.parse.DrPanels;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.LerpingBossEvent;
import org.jspecify.annotations.Nullable;

/**
 * What {@link DrBarsReader} read from DR's boss bars on the last tick: the read model the core publishes from (session
 * location, party status, the player's area, conquest bars) and the HUD module draws from. Only the reader writes it.
 */
public final class DrBarsState {

    /** The player as the region tab, the tall HP bar and the tab list give it. */
    public static final class Player {
        /** level 0 = not known yet; xpPct -1 = not known (DR's HUD shows no XP %). */
        public int level, hp, hpMax, xpPct;
        /** cls from the tab list; area › region from DR's region tab ("Cyrene" › "Cyrene Plains"); zone from its icon. */
        public String cls, region, area, zone;

        public float progress;
        /** The plain bar this was read from, so a draw can take its live progress (null otherwise). */
        public UUID barId;
        /** Overhealth in HP (DR's "+N" after the HP; else its bar segments or vanilla absorption hearts), 0 when none. */
        public int over;
        /** Divine Protection's guard in HP (DR's grey shield cells as a share of the bar × max HP), 0 when none. */
        public int guard;
    }

    /** What DR's enemy bar says about one enemy: the share of its bar, the HP number it prints, and the maximum those two make. */
    public record BarReading(String name, float fraction, int hp, int max) {}

    private static @Nullable Player player;
    private static int energy = -1, mana = -1;
    private static List<DrHudText.Effect> effects = List.of();
    private static DrPanels.@Nullable Panel panel;
    private static List<DrHudText.Slot> slots = List.of();
    private static List<String> keys = List.of();
    private static Set<String> eliteNames = Set.of();
    private static List<BarReading> targetBars = List.of();
    private static List<Object[]> cards = List.of();
    private static long drHudSeen = 0;
    private static int tabLevel;

    private DrBarsState() {}

    /** The player bar from the last frame, or null (nothing drawn yet, or the HUD stopped drawing). */
    public static @Nullable Player player() {
        return player;
    }

    /** Energy ring frame (0-40) from the last frame; -1 = not drawn. */
    public static int energy() {
        return energy;
    }

    /** Mana ring frame (0-40) from the last frame; -1 = not drawn. */
    public static int mana() {
        return mana;
    }

    /** Status effects from the last frame (never null). */
    public static List<DrHudText.Effect> effects() {
        return Collections.unmodifiableList(effects);
    }

    /** DR's party / objectives panel from the last frame, or null. */
    public static DrPanels.@Nullable Panel panel() {
        return panel;
    }

    /** Status-row slots from the last frame (never null). */
    public static List<DrHudText.Slot> slots() {
        return Collections.unmodifiableList(slots);
    }

    /** Key labels of the slots from the last frame (never null). */
    public static List<String> keys() {
        return Collections.unmodifiableList(keys);
    }

    /** Names of the enemy frames drawn last frame (never null). */
    public static Set<String> eliteNames() {
        return Collections.unmodifiableSet(eliteNames);
    }

    /** The drawing reports the names of the enemy frames it drew this frame (the mob health frame skips a mob that has one). */
    public static void setEliteNames(Set<String> names) {
        eliteNames = names;
    }

    /** The cards the last tick collected (quest and elite rows), for the drawing; not to be changed. */
    public static List<Object[]> cards() {
        return cards;
    }

    /** The level in DR's tab-list header, 0 until it was read. */
    public static int tabLevel() {
        return tabLevel;
    }

    /** Whether a DR glyph HUD bar was seen lately: the crescents read the ring instead of the XP bar while it is. */
    public static boolean drHud() {
        return System.currentTimeMillis() - drHudSeen < 3000L;
    }

    /**
     * The enemy bar DR draws for {@code plateName}'s entity this frame, or null when it draws none: a name ending in the bar's name (the
     * plate may carry a mark glyph before it). The head card takes its fraction and HP from it, so card and bar never disagree.
     */
    public static @Nullable BarReading targetBar(String plateName) {
        return targetBar(targetBars, plateName);
    }

    static @Nullable BarReading targetBar(List<BarReading> bars, @Nullable String plateName) {
        if (plateName == null) return null;
        String n = Strip.strip(plateName).trim();
        for (BarReading r : bars) if (!r.name().isEmpty() && n.endsWith(r.name())) return r;
        return null;
    }

    /**
     * A plain bar's progress now: the event interpolates by wall clock, so a draw reads it live; {@code stored} (the tick's
     * snapshot) when the bar is gone or {@code id} is null.
     */
    public static float liveProgress(@Nullable UUID id, float stored) {
        if (id == null) return stored;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null) return stored;
        LerpingBossEvent e = BossEvents.of(mc).get(id);
        return e == null ? stored : e.getProgress();
    }

    // ---- what the reader writes

    /** A new frame starts: nothing is known until the bars are read again. */
    static void frameStart() {
        player = null;
        energy = -1;
        mana = -1;
        cards = List.of();
    }

    static void setPlayer(Player p) {
        player = p;
    }

    /** Merges one bar's ring frames into this frame's (the highest of the bars). */
    static void ring(int e, int m) {
        energy = Math.max(energy, e);
        mana = Math.max(mana, m);
    }

    /** A DR glyph HUD bar was seen just now. */
    static void glyphSeen() {
        drHudSeen = System.currentTimeMillis();
    }

    static void setTabLevel(int level) {
        tabLevel = level;
    }

    /** The result of one parse. */
    static void frame(
            List<DrHudText.Effect> fx,
            List<DrHudText.Slot> sl,
            List<String> ks,
            DrPanels.@Nullable Panel pn,
            List<Object[]> found,
            List<BarReading> targets) {
        effects = fx;
        slots = sl;
        keys = ks;
        panel = pn;
        cards = found;
        targetBars = targets;
    }

    /** Forgets everything read. */
    static void clear() {
        frameStart();
        effects = List.of();
        panel = null;
        slots = List.of();
        keys = List.of();
        eliteNames = Set.of();
        targetBars = List.of();
        drHudSeen = 0;
        tabLevel = 0;
    }

    static int cardCount() {
        return cards.size();
    }
}
