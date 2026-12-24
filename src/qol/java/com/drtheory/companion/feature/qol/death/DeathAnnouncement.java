package com.drtheory.companion.feature.qol.death;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.api.v0.HudPhase;
import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.api.v0.ui.UiAnchor;
import com.drtheory.companion.api.v0.ui.UiContribution;
import com.drtheory.companion.api.v0.ui.UiNode;
import com.drtheory.companion.api.v0.ui.UiSurface;
import com.drtheory.companion.core.id.Id;
import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;
import net.minecraft.network.chat.Component;

/**
 * The announcement of a death message: a centred title-style text on the player's own screen, big, fading in and out over about five
 * seconds. It is drawn by the HUD, never sent to chat, and it does not touch the game's own title (DR sends region titles through it).
 */
public final class DeathAnnouncement {

    static final long FADE_IN_MS = 250L, HOLD_MS = 3500L, FADE_OUT_MS = 1000L;
    static final long TOTAL_MS = FADE_IN_MS + HOLD_MS + FADE_OUT_MS;
    private static final float[] SCALES = {3F, 2.5F, 2F, 1.5F};

    /** The text split into lines and the scale it is drawn at. */
    record Layout(List<String> lines, float scale) {}

    private static String text = "";
    private static boolean kill;
    private static long shownAt = -TOTAL_MS;

    /** Shows a message: a death in red, a kill in gold. A new one replaces the one on screen. */
    public static void show(String message, boolean kill) {
        text = message;
        DeathAnnouncement.kill = kill;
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

    /** The contribution's id (the old element's). */
    static final Id ID = Id.of("death", "message");

    /** The message as a fixed full-frame OVERLAY contribution, in the foreground phase after the map's elements. */
    static UiContribution contribution() {
        return UiContribution.of(
                        ID,
                        UiSurface.OVERLAY,
                        UiAnchor.fill(),
                        DeathFeature.HUD_ORDER,
                        () -> alpha(System.currentTimeMillis() - shownAt) <= 0F || text.isEmpty()
                                ? null
                                : new UiNode.Canvas(
                                        "death", UiNode.Canvas.FRAME, UiNode.Canvas.FRAME, DeathAnnouncement::render))
                .asFixed()
                .overContainers()
                .inPhase(HudPhase.FOREGROUND);
    }

    /** Draws the message while it is visible. */
    static void render(Painter p, int frameWidth, int frameHeight, float partialTick) {
        float a = alpha(System.currentTimeMillis() - shownAt);
        if (a <= 0F || text.isEmpty()) return;
        Layout lay = layout(text, frameWidth, line -> p.width(Component.literal(line)));
        ColourToken colour =
                (kill ? DeathTokens.KILL : DeathTokens.DEATH).withAlphaByte(Math.max(5, Math.round(a * 255)));
        int lineH = Math.round(10 * lay.scale());
        int y = Math.round(frameHeight * 0.26F);
        for (String line : lay.lines()) {
            float w = p.width(Component.literal(line)) * lay.scale();
            int x = Math.round(frameWidth / 2F - w / 2F);
            p.pushScale(x, y, lay.scale());
            try {
                p.text(Component.literal(line), x, y, colour, true);
            } finally {
                p.popScale();
            }
            y += lineH;
        }
    }

    private DeathAnnouncement() {}
}
