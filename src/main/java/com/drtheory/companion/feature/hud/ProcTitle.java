package com.drtheory.companion.feature.hud;

import com.drtheory.companion.core.config.Settings;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * A short centred title ("Item Find!") on an Item Find proc: it shows for {@link #SHOW_MS}, fades out over the last
 * {@link #FADE_MS} and blocks nothing. The drop's rarity colours it when the drop announcement arrives within
 * {@link #FALLBACK_MS}; otherwise it shows in gold.
 */
public final class ProcTitle {

    static final long SHOW_MS = 1500L, FADE_MS = 400L, FALLBACK_MS = 800L;
    /** The colour when no drop colours the title. */
    public static final int GOLD = 0xFFAA00;

    private static final String TEXT = "§lItem Find!";
    private static long expectAt;
    private static long shownAt;
    private static int rgb = GOLD;

    private ProcTitle() {}

    /** An Item Find proc arrived: the title shows in gold unless {@link #drop} colours it in time. */
    public static void expect(long now) {
        if (Settings.PROC_ITEM_FIND_TITLE.get()) expectAt = now;
    }

    /** The drop of the proc arrived: the title shows in its colour (RGB). */
    public static void drop(long now, int colour) {
        if (expectAt == 0) return;
        expectAt = 0;
        shownAt = now;
        rgb = colour;
    }

    /** Forgets the title (a disconnect). */
    public static void reset() {
        expectAt = 0;
        shownAt = 0;
    }

    /** True once a proc has waited {@link #FALLBACK_MS} for a drop that never came. */
    static boolean fallbackDue(long expectAt, long now) {
        return expectAt != 0 && now - expectAt >= FALLBACK_MS;
    }

    /** The title's opacity 0..1 at {@code age} ms: full, then fading over the last {@link #FADE_MS}; 0 once over. */
    static float alpha(long age) {
        if (age < 0 || age >= SHOW_MS) return 0F;
        return age < SHOW_MS - FADE_MS ? 1F : (SHOW_MS - age) / (float) FADE_MS;
    }

    public static void render(GuiGraphicsExtractor g, DeltaTracker dt) {
        long now = System.currentTimeMillis();
        if (fallbackDue(expectAt, now)) drop(now, GOLD);
        float a = shownAt == 0 ? 0F : alpha(now - shownAt);
        if (a <= 0F) return;
        Minecraft mc = Minecraft.getInstance();
        float scale = 3F;
        int w = mc.font.width(TEXT);
        int alpha = Math.max(8, (int) (a * 255));
        g.pose().pushMatrix();
        g.pose().translate(g.guiWidth() / 2F, g.guiHeight() / 3F);
        g.pose().scale(scale, scale);
        g.text(mc.font, TEXT, -w / 2, -4, (alpha << 24) | rgb, true);
        g.pose().popMatrix();
    }
}
