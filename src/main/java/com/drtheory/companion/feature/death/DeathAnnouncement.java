package com.drtheory.companion.feature.death;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * The announcement of a death message: a centred title-style text on the player's own screen, big, fading in and out over about five
 * seconds. It is drawn by the HUD, never sent to chat, and it does not touch the game's own title (DR sends region titles through it).
 */
public final class DeathAnnouncement {

    static final long FADE_IN_MS = 250L, HOLD_MS = 3500L, FADE_OUT_MS = 1000L;
    static final long TOTAL_MS = FADE_IN_MS + HOLD_MS + FADE_OUT_MS;
    private static final float[] SCALES = {3F, 2.5F, 2F, 1.5F};
    private static final int DEATH_RGB = 0xFF5555, KILL_RGB = 0xFFD24A;

    /** The text split into lines and the scale it is drawn at. */
    record Layout(List<String> lines, float scale) {}

    private static String text = "";
    private static int rgb = DEATH_RGB;
    private static long shownAt = -TOTAL_MS;

    /** Shows a message: a death in red, a kill in gold. A new one replaces the one on screen. */
    public static void show(String message, boolean kill) {
        text = message;
        rgb = kill ? KILL_RGB : DEATH_RGB;
        shownAt = System.currentTimeMillis();
    }

    /** Forgets what is on screen (disconnect). */
    public static void reset() {
        shownAt = -TOTAL_MS;
        text = "";
    }

    /** 0 to 1: how visible the announcement is {@code age} ms after it was shown. */
    static float alpha(long age) {
        if (age < 0 || age >= TOTAL_MS) return 0F;
        if (age < FADE_IN_MS) return age / (float) FADE_IN_MS;
        if (age < FADE_IN_MS + HOLD_MS) return 1F;
        return 1F - (age - FADE_IN_MS - HOLD_MS) / (float) FADE_OUT_MS;
    }

    /** The biggest scale at which the text fits on one line in 80 % of the screen width; below 1.5 x it wraps into lines. */
    static Layout layout(String message, int screenWidth, ToIntFunction<String> width) {
        float maxW = screenWidth * 0.8F;
        for (float s : SCALES) if (width.applyAsInt(message) * s <= maxW) return new Layout(List.of(message), s);
        float s = SCALES[SCALES.length - 1];
        List<String> lines = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (String word : message.split(" ")) {
            String next = cur.length() == 0 ? word : cur + " " + word;
            if (cur.length() > 0 && width.applyAsInt(next) * s > maxW) {
                lines.add(cur.toString());
                cur = new StringBuilder(word);
            } else {
                cur = new StringBuilder(next);
            }
        }
        if (cur.length() > 0) lines.add(cur.toString());
        return new Layout(lines, s);
    }

    /** The HUD element: draws the message while it is visible. */
    public static void render(GuiGraphicsExtractor g, DeltaTracker dt) {
        float a = alpha(System.currentTimeMillis() - shownAt);
        if (a <= 0F || text.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        Layout lay = layout(text, g.guiWidth(), mc.font::width);
        int argb = Math.max(5, Math.round(a * 255)) << 24 | rgb;
        int lineH = Math.round(10 * lay.scale());
        int y = Math.round(g.guiHeight() * 0.26F);
        for (String line : lay.lines()) {
            float w = mc.font.width(line) * lay.scale();
            g.pose().pushMatrix();
            g.pose().translate(g.guiWidth() / 2F - w / 2F, y);
            g.pose().scale(lay.scale(), lay.scale());
            g.text(mc.font, line, 0, 0, argb, true);
            g.pose().popMatrix();
            y += lineH;
        }
    }

    private DeathAnnouncement() {}
}
