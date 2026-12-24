package com.drtheory.companion.hud;

import com.drtheory.companion.platform.item.DrItem;
import com.drtheory.companion.platform.item.DrTags;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;

/** The profession EXP readings the HUD's profession bar shows beside the item's XP; kept with the chat facts, whatever the HUD module is. */
public final class ProfessionXp {

    /** The last "+ N EXP ... [x/y]" reading per profession: the held tool's level then, and the level's total. Never saved. */
    public record XpReading(int level, long max) {}

    private static final Map<String, XpReading> PROF_XP = new HashMap<>();

    /** Profession EXP line: remember the level's total for the x / X label, for the tool level held now only. */
    public static void profXp(String prof, long cur, long max) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null) return;
        int level = DrItem.num(mc.player.getMainHandItem(), DrTags.LEVEL, 0);
        // A level-up line reports the old level's total: only totals the current XP fits under count.
        if (level > 0 && cur <= max) PROF_XP.put(prof, new XpReading(level, max));
    }

    /**
     * The XP total to show beside {@code cur}: the one read at this very level, and never one below {@code cur} (a total that the XP has
     * passed belongs to another level or an old reading). 0 when unknown: the bar then shows the XP alone.
     */
    public static long knownMax(XpReading r, int level, long cur) {
        return r != null && r.level() == level && r.max() >= cur && r.max() > 0 ? r.max() : 0;
    }

    /** The reading for a profession, or null. */
    public static XpReading of(String prof) {
        return PROF_XP.get(prof);
    }

    /** Forgets every reading (on disconnect). */
    public static void reset() {
        PROF_XP.clear();
    }

    private ProfessionXp() {}
}
