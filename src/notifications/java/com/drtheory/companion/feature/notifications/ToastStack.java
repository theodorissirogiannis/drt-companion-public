package com.drtheory.companion.feature.notifications;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.api.v0.fact.NamedFact;
import com.drtheory.companion.api.v0.fact.NoticePosted.Tone;
import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.api.v0.ui.UiAnchor;
import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.ui.CoreTokens;
import com.drtheory.companion.ui.MeasurePainter;
import com.drtheory.companion.ui.ScaledText;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;

/**
 * The short notices that slide in at a corner: the queue and the drawing. A toast lasts a few seconds, the newest four
 * are kept. While the run module's stats panel is placed they are stacked against it (below it at a top corner, above it at a
 * bottom one, whatever the player set); without it they sit at the top right. Their size is their own Move HUD scale.
 */
final class ToastStack {

    /** The width toasts share with the stats panel. */
    private static final int PANEL_W = 210;

    private static final long TOAST_MS = 3500L;
    /** The gap between the panel and the toasts. */
    private static final int GAP = 4;
    /** The stats panel's contribution id (the run module's). */
    private static final Id STATS = Id.of("hud", "stats");

    private static final class Toast {
        final String text;
        final Tone tone;
        final long t = System.currentTimeMillis();

        Toast(String text, Tone tone) {
            this.text = text;
            this.tone = tone;
        }
    }

    private static final List<Toast> TOASTS = new ArrayList<>();

    private ToastStack() {}

    /** Shows {@code text} for a few seconds; the newest four are kept. */
    static void add(String text, Tone tone) {
        TOASTS.add(new Toast(text, tone));
        while (TOASTS.size() > 4) TOASTS.remove(0);
    }

    /** A notice from a module's fact ({@code text} and {@code tone} values); a fact without text is ignored. */
    static void add(NamedFact f) {
        String text = f.string("text", "");
        if (text.isEmpty()) return;
        Tone tone;
        try {
            tone = Tone.valueOf(f.string("tone", "INFO").toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException unknown) {
            tone = Tone.INFO;
        }
        add(text, tone);
    }

    /** Forgets the toasts (the world was left). */
    static void reset() {
        TOASTS.clear();
    }

    /** How many toasts are queued (for tests). */
    static int queued() {
        return TOASTS.size();
    }

    /** Whether there is a toast to draw now. */
    static boolean showing() {
        return !TOASTS.isEmpty() && Minecraft.getInstance().player != null;
    }

    /** Whether the stats panel is placed, so the toasts follow it: the run module is on. */
    static boolean beside() {
        return Settings.MODULE_RUN.get();
    }

    /** The toasts' width: the panel's width, narrower on a small screen. */
    static int width() {
        int sw = Minecraft.getInstance().getWindow().getGuiScaledWidth();
        return Math.max(120, Math.min(PANEL_W, sw - 2 * Settings.HUD_MARGIN.get()));
    }

    /** Where the toasts sit: stacked against the stats panel while it is placed, else at the top right. */
    static UiAnchor anchor() {
        return beside() ? UiAnchor.stacked(STATS, GAP) : UiAnchor.at(UiAnchor.Edge.TOP_RIGHT);
    }

    /** The toasts' height in their own pixels (a dry run; it also drops the expired ones). */
    static int height(int w) {
        return draw(MeasurePainter.INSTANCE, 0, 0, w, false);
    }

    /** Draws the toasts on a canvas {@code w} wide, the newest on top. */
    static void render(Painter p, int w) {
        draw(p, 0, 0, w, false);
    }

    private static ColourToken accent(Tone tone) {
        return switch (tone) {
            case INFO -> CoreTokens.NEUTRAL_GREY;
            case WARN -> CoreTokens.AMBER;
            case ERROR -> CoreTokens.RED;
            case GOLD -> CoreTokens.EXP_GOLD;
        };
    }

    /** Toasts wrap onto as many lines as they need. */
    private static int draw(Painter p, int x, int y, int w, boolean upward) {
        long now = System.currentTimeMillis();
        Iterator<Toast> it = TOASTS.iterator();
        while (it.hasNext()) if (now - it.next().t > TOAST_MS) it.remove();
        int ty = y;
        for (int i = TOASTS.size() - 1; i >= 0; i--) {
            Toast t = TOASTS.get(i);
            long age = now - t.t;
            float in = Math.min(1F, age / 180F);
            float a = Math.max(0F, Math.min(in, Math.min(1F, (TOAST_MS - age) / 400F)));
            int textX = x + 7;
            List<String> lines = ScaledText.wrap(
                    Minecraft.getInstance().font, t.text, (int) ((w - (textX - x) - 5) / ScaledText.textScale()));
            int th = Math.max(16, 6 + lines.size() * 9);
            int drop = (int) ((1F - easeOut(in)) * 6) * (upward ? 1 : -1);
            int top = (upward ? ty - th : ty) + drop;
            if (t.tone == Tone.GOLD)
                roundRect(p, x - 1, top - 1, w + 2, th + 2, accent(t.tone).withAlphaByte((int) (a * 0x70)));
            roundRect(p, x, top, w, th, CoreTokens.HUD_PANEL_DARK.withAlpha(a));
            p.fill(x, top + 1, 2, th - 2, accent(t.tone).withAlphaByte((int) (a * 255)));
            ColourToken ink = CoreTokens.WHITE.withAlphaByte(Math.max(0x10, (int) (a * 255)));
            for (int l = 0; l < lines.size(); l++) ScaledText.text(p, lines.get(l), textX, top + 4 + l * 9, ink, true);
            ty = upward ? top - 2 : top + th + 2;
        }
        return Math.max(0, upward ? y - ty - 2 : ty - y - 2);
    }

    /** A filled rectangle with its four corner pixels cut. */
    private static void roundRect(Painter p, int x, int y, int w, int h, ColourToken c) {
        p.fill(x + 1, y, w - 2, h, c);
        p.fill(x, y + 1, 1, h - 2, c);
        p.fill(x + w - 1, y + 1, 1, h - 2, c);
    }

    private static float easeOut(float t) {
        return 1F - (1F - t) * (1F - t);
    }
}
