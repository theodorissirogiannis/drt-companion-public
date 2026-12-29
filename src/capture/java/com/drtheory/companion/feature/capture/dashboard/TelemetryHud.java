package com.drtheory.companion.feature.capture.dashboard;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.api.v0.HudPhase;
import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.api.v0.ui.UiAnchor;
import com.drtheory.companion.api.v0.ui.UiContribution;
import com.drtheory.companion.api.v0.ui.UiNode;
import com.drtheory.companion.api.v0.ui.UiSurface;
import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.core.diag.Channels;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.feature.capture.Counters;
import com.drtheory.companion.feature.capture.RunSettings;
import com.drtheory.companion.feature.capture.RunStore;
import com.drtheory.companion.feature.capture.RunTitle;
import com.drtheory.companion.feature.capture.RunTokens;
import com.drtheory.companion.feature.capture.RunTracker;
import com.drtheory.companion.feature.capture.dashboard.api.PanelSource;
import com.drtheory.companion.platform.input.KeyBindings;
import com.drtheory.companion.platform.session.Session;
import com.drtheory.companion.ui.CoreTokens;
import com.drtheory.companion.ui.MeasurePainter;
import com.drtheory.companion.ui.ScaledText;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * DRT Companion run dashboard: dark translucent rounded panel, status stripe, header (REC pill, run timer),
 * the shared {@link StatPanel} sections (LOOT · COMBAT · MULTIPLIER PROCS · PROFESSIONS · RATES — each section / item can
 * be hidden in Run history → HUD settings). The notifications module's toasts anchor to it ({@code UiAnchor.after}). The contribution is the panel's real
 * size (fixed width, measured height, times the scale), placed by the host at the corner of {@code run.hudCorner} with
 * the HUD margin; O toggles it.
 */
public final class TelemetryHud {

    private static final int PAD = 6;
    /** The panel's fixed width. */
    private static final int PANEL_W = 210;

    private static int W = PANEL_W;
    private static int lastHeight = 100;

    /** Live counters as a StatPanel source. */
    public static PanelSource source(final Counters c) {
        return new PanelSource() {
            @Override
            public long get(String cat, String key) {
                return c.get(cat, key);
            }

            @Override
            public long total(String cat) {
                return c.total(cat);
            }

            @Override
            public Map<String, Long> map(String cat) {
                return c.map(cat);
            }
        };
    }

    // ------------------------------------------------------------------ contribution

    /** The panel's contribution id and layout key: the key the player's saved offset has always had. */
    static final Id ID = Id.of("hud", "stats");

    /**
     * The stats panel as a contribution of the run module: a canvas of the panel's real size, a Move HUD element under the key {@code stats} (its saved
     * offset and scale apply; the corner setting is its home, read at every placement). It shows while Capture's module runs and the panel switch is
     * on, whatever the DRT HUD switch says.
     */
    public static UiContribution contribution() {
        return UiContribution.of(ID, UiSurface.OVERLAY, UiAnchor.at(UiAnchor.Edge.TOP_RIGHT), 10, TelemetryHud::model)
                .withAnchor(() -> UiAnchor.at(edgeOf(RunSettings.HUD_CORNER.get())))
                .underScreens()
                .inPhase(HudPhase.FRAME);
    }

    /** The screen edge of a {@code run.hudCorner} value ({@code TOP_RIGHT} for an unknown one). */
    static UiAnchor.Edge edgeOf(String corner) {
        try {
            return UiAnchor.Edge.valueOf(corner.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException unknown) {
            return UiAnchor.Edge.TOP_RIGHT;
        }
    }

    private static UiNode model() {
        Minecraft mc = Minecraft.getInstance();
        if (!Session.hudEnabled() || mc.player == null) return null;
        float scale = RunSettings.HUD_SCALE.get();
        int m = Settings.HUD_MARGIN.get();
        int sw = (int) (mc.getWindow().getGuiScaledWidth() / scale);
        W = Math.max(120, Math.min(PANEL_W, sw - 2 * m));
        int h = measure(scale);
        return new UiNode.Canvas(
                "stats", (int) Math.ceil(W * scale), (int) Math.ceil(h * scale), (p, cw, ch, pt) -> render(p, scale));
    }

    /** The panel's height now, in its own (unscaled) pixels: one dry run into a painter that draws nothing. */
    static int measure(float scale) {
        StatPanel.useHudScale(scale);
        try {
            RunTracker.Run run = RunTracker.current();
            return layout(MeasurePainter.INSTANCE, run, sections(run), 0, 0, false);
        } finally {
            ScaledText.reset();
        }
    }

    private static List<StatPanel.Section> sections(RunTracker.Run run) {
        return run == null
                ? new ArrayList<StatPanel.Section>()
                : StatPanel.sections(source(run.c), System.currentTimeMillis() - run.startedAt);
    }

    /** Draws the panel at the canvas's top left. */
    static void render(Painter p, float scale) {
        StatPanel.useHudScale(
                scale); // small HUD: bigger, brighter, shadowed text (TextScale); reset below for the other screens
        try {
            RunTracker.Run run = RunTracker.current();
            List<StatPanel.Section> sections = sections(run);
            layout(p, run, sections, 0, 0, false);
            p.pushScale(0, 0, scale);
            layout(p, run, sections, 0, 0, true);
            p.popScale();
        } finally {
            ScaledText.reset();
        }
    }

    private static int layout(
            Painter p, RunTracker.Run run, List<StatPanel.Section> sections, int x, int y, boolean draw) {
        boolean hasRun = run != null;
        ColourToken accent = !Session.saving() ? RunTokens.IDLE : hasRun ? CoreTokens.ACCENT : CoreTokens.ON;
        int inner = W - PAD * 2 - 2;
        int left = x + PAD + 2;
        int cy = y;
        if (draw) {
            roundRect(p, x, y, W, lastHeight, RunTokens.BG);
            roundRect(p, x, y, W, 17, RunTokens.BG_HEADER);
            p.fill(x, y + 2, 2, lastHeight - 4, accent);
            p.text(Component.literal("\u00a7lDRT COMPANION"), left, y + 5, CoreTokens.VALUE, true);
            // Capture and debug are separate switches: "● REC", "○ IDLE", with " ● DBG" while debug capture is on.
            String pill = (Session.saving() ? "\u25cf REC" : "\u25cb IDLE") + (Channels.any() ? " \u25cf DBG" : "");
            int pw = p.width(Component.literal(pill)) + 8;
            roundRect(p, x + W - PAD - pw, y + 3, pw, 11, RunTokens.pill(accent));
            p.text(Component.literal(pill), x + W - PAD - pw + 4, y + 5, accent);
        }
        cy += 21;
        if (hasRun) {
            String dur = "\u00a7r  \u00a77" + RunTracker.formatDuration(System.currentTimeMillis() - run.startedAt);
            String ttl = runTitle(run);
            while (ttl.length() > 4 && p.width(Component.literal("\u00a7l" + ttl + dur)) > inner + 2)
                ttl = ttl.substring(0, ttl.length() - 2).trim()
                        + "\u2026"; // a long dungeon name never runs off the panel
            String head = "\u00a7l" + ttl + dur;
            if (draw) p.text(Component.literal(head), left, cy, CoreTokens.VALUE, true);
            cy += 12;
            String area = RunTracker.currentArea();
            if (area != null) {
                if (draw) ScaledText.text(p, "\u00a77Area \u00a7f" + area, left, cy - 1, CoreTokens.VALUE, false);
                cy += 10;
            }
        } else {
            if (draw) {
                p.text(Component.literal("No active run"), left, cy, CoreTokens.MUTED);
                p.text(
                        Component.literal("leave town or press "
                                + KeyBindings.run().getTranslatedKeyMessage().getString()),
                        left,
                        cy + 10,
                        CoreTokens.FAINT);
            }
            cy += 22;
        }
        cy += StatPanel.draw(p, sections, left, cy, inner, draw, true);
        // LAST DROP removed (user): drops are in the DRT chat section now.
        cy += 4;
        int h = cy - y;
        if (!draw) lastHeight = h;
        return h;
    }

    private static String titleId, title;
    private static long titleAt;

    /** The HUD's run title: the run's name when it has one ("BANDIT TROVE #1"), else "RUN #n". The names file is read at most every 2 s. */
    private static String runTitle(RunTracker.Run run) {
        long now = System.currentTimeMillis();
        if (!run.id.equals(titleId) || now - titleAt > 2000L) {
            titleId = run.id;
            titleAt = now;
            title = RunStore.customName(run.id);
        }
        return RunTitle.of(title, run.number);
    }

    /** A filled rectangle with its four corner pixels cut. */
    private static void roundRect(Painter p, int x, int y, int w, int h, ColourToken c) {
        p.fill(x + 1, y, w - 2, h, c);
        p.fill(x, y + 1, 1, h - 2, c);
        p.fill(x + w - 1, y + 1, 1, h - 2, c);
    }
}
