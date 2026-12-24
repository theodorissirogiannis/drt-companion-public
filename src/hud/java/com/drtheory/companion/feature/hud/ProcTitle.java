package com.drtheory.companion.feature.hud;

import com.drtheory.companion.api.v0.HudPhase;
import com.drtheory.companion.api.v0.ui.DataPalettes;
import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.api.v0.ui.UiAnchor;
import com.drtheory.companion.api.v0.ui.UiContribution;
import com.drtheory.companion.api.v0.ui.UiNode;
import com.drtheory.companion.api.v0.ui.UiSurface;
import com.drtheory.companion.api.v0.ui.VanillaPart;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.ui.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;

/**
 * A short centred title ("Item Find!") on an Item Find proc: it shows for {@link #SHOW_MS}, fades out over the last
 * {@link #FADE_MS} and blocks nothing. The drop's rarity colours it when the drop announcement arrives within
 * {@link #FALLBACK_MS}; otherwise it shows in gold.
 */
public final class ProcTitle {

    static final long SHOW_MS = 1500L, FADE_MS = 400L, FALLBACK_MS = 800L;

    private static final String TEXT = "§lItem Find!";
    private static long expectAt;
    private static long shownAt;
    private static int rgb = Theme.ITEM_FIND_GOLD;

    private ProcTitle() {}

    /** An Item Find proc arrived: the title shows in gold unless {@link #drop} colours it in time. */
    public static void expect(long now) {
        if (HudSettings.PROC_ITEM_FIND_TITLE.get()) expectAt = now;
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

    /** The contribution id; not a Move HUD element. */
    static final Id PROC_TITLE = Id.of("hud", "proc_title");

    /** The title's draw position among the panels: the last of them. */
    static final int ORDER = 130;

    /** The title's scale and where it hangs: centred, {@link #ABOVE} px above the crosshair. */
    private static final float SCALE = 3F;

    static final int ABOVE = 60;

    /** The title as a contribution: a fixed spot above the crosshair, never moved. */
    static UiContribution contribution() {
        return UiContribution.of(
                        PROC_TITLE,
                        UiSurface.OVERLAY,
                        UiAnchor.to(VanillaPart.CROSSHAIR, UiAnchor.Edge.CENTER, UiAnchor.Edge.CENTER, 0, -ABOVE),
                        ORDER,
                        ProcTitle::model)
                .asFixed()
                .overContainers()
                .inPhase(HudPhase.PANELS);
    }

    private static UiNode model() {
        long now = System.currentTimeMillis();
        if (fallbackDue(expectAt, now)) drop(now, Theme.ITEM_FIND_GOLD);
        if (shownAt == 0 || alpha(now - shownAt) <= 0F) return null;
        Font font = Minecraft.getInstance().font;
        Component text = Component.literal(TEXT);
        return new UiNode.Canvas(
                "proc_title",
                (int) Math.ceil(font.width(text) * SCALE),
                (int) Math.ceil(font.lineHeight * SCALE),
                (g, w, h, pt) -> draw(g, text));
    }

    /** The title at its full size from the canvas's corner, in the drop's colour, fading by the time since it showed. */
    static void draw(Painter g, Component text) {
        float a = shownAt == 0 ? 0F : alpha(System.currentTimeMillis() - shownAt);
        if (a <= 0F) return;
        int alpha = Math.max(8, (int) (a * 255));
        g.pushPose();
        g.scale(SCALE, SCALE);
        g.text(text, 0, 0, DataPalettes.drop(rgb).withAlphaByte(alpha), true);
        g.popPose();
    }
}
