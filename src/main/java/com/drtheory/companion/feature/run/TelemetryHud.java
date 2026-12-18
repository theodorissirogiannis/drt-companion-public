package com.drtheory.companion.feature.run;

import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.feature.debug.DebugStreams;
import com.drtheory.companion.feature.hud.HudPos;
import com.drtheory.companion.feature.hud.RunTitle;
import com.drtheory.companion.feature.hud.StatPanel;
import com.drtheory.companion.feature.map.Captures;
import com.drtheory.companion.platform.input.KeyBindings;
import com.drtheory.companion.platform.session.Session;
import com.drtheory.companion.ui.Theme;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;

/**
 * DRT Companion run dashboard: dark translucent rounded panel, status stripe, header (REC pill, run timer),
 * the shared {@link StatPanel} sections (LOOT · COMBAT · MULTIPLIER PROCS · PROFESSIONS · RATES — each section / item can
 * be hidden in Run history → HUD settings), and toasts for mythic procs (drops are in the DRT chat section).
 * Fixed width, clamped on screen with ui.hudMargin; ui.hudCorner / hudScale / hudToasts; O toggles it.
 */
public final class TelemetryHud {

    private static final int BG = 0xC20D1017, BG_HEADER = 0xD8141923;
    private static final int REC = Theme.ON, IDLE = 0xFF6B7280, RUN = Theme.ACCENT, GOLD = 0xFFFFB020;
    private static final int PANEL_W = 210, PAD = 6;
    private static int W = PANEL_W;
    private static int lastHeight = 100;

    // ------------------------------------------------------------------ toasts

    private static final class Toast {
        final String text;
        final ItemStack icon;
        final int color;
        final long t = System.currentTimeMillis();

        Toast(String text, ItemStack icon, int color) {
            this.text = text;
            this.icon = icon;
            this.color = color;
        }
    }

    private static final List<Toast> TOASTS = new ArrayList<>();
    private static final long TOAST_MS = 3500L;

    public static void toast(String text, ItemStack icon, int color) {
        if (!Settings.HUD_TOASTS.get()) return;
        TOASTS.add(new Toast(text, icon, color));
        while (TOASTS.size() > 4) TOASTS.remove(0);
    }

    /** Live counters as a StatPanel source. */
    public static StatPanel.Source source(final Counters c) {
        return new StatPanel.Source() {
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

    // ------------------------------------------------------------------ render

    /** Fabric HudElement (registered in DrtCompanion). */
    public static void render(GuiGraphicsExtractor g, DeltaTracker dt) {
        if (!Session.hudEnabled()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        Font fr = mc.font;
        float scale = Settings.HUD_SCALE.get();
        int sw = (int) (g.guiWidth() / scale), sh = (int) (g.guiHeight() / scale);
        int m = Settings.HUD_MARGIN.get();
        W = Math.max(120, Math.min(PANEL_W, sw - 2 * m));

        StatPanel.useHudScale(
                scale); // small HUD: bigger, brighter, shadowed text (HudTextScale); reset below for the other screens
        try {
            renderPanel(g, fr, scale, sw, sh, m);
        } finally {
            StatPanel.resetScale();
        }
    }

    private static void renderPanel(GuiGraphicsExtractor g, Font fr, float scale, int sw, int sh, int m) {
        RunTracker.Run run = RunTracker.current();
        List<StatPanel.Section> sections = run == null
                ? new ArrayList<StatPanel.Section>()
                : StatPanel.sections(source(run.c), System.currentTimeMillis() - run.startedAt);
        int h = layout(g, fr, run, sections, 0, 0, false);
        String corner = Settings.HUD_CORNER.get().toUpperCase(Locale.ROOT);
        boolean right = corner.endsWith("RIGHT"), bottom = corner.startsWith("BOTTOM");
        int x = right ? sw - W - m : m;
        int y = bottom ? sh - h - m : m;
        x = Math.max(m, Math.min(x, sw - W - m));
        y = Math.max(m, Math.min(y, Math.max(m, sh - h - m)));

        HudPos.push(g, "stats");
        g.pose().pushMatrix();
        g.pose().scale(scale, scale);
        layout(g, fr, run, sections, x, y, true);
        renderToasts(g, fr, x, bottom ? y - 4 : y + h + 4, bottom);
        g.pose().popMatrix();
        HudPos.pop(g);
        HudPos.bounds("stats", (int) (x * scale), (int) (y * scale), (int) (W * scale), (int) (h * scale));
    }

    private static int layout(
            GuiGraphicsExtractor g,
            Font fr,
            RunTracker.Run run,
            List<StatPanel.Section> sections,
            int x,
            int y,
            boolean draw) {
        boolean hasRun = run != null;
        int accent = !Session.capturing() ? IDLE : hasRun ? RUN : REC;
        int inner = W - PAD * 2 - 2;
        int left = x + PAD + 2;
        int cy = y;
        if (draw) {
            roundRect(g, x, y, W, lastHeight, BG);
            roundRect(g, x, y, W, 17, BG_HEADER);
            g.fill(x, y + 2, x + 2, y + lastHeight - 2, accent);
            g.text(fr, "§lDRT COMPANION", left, y + 5, StatPanel.VALUE, true);
            // Capture and debug are separate switches: "● REC", "○ IDLE", each with " ● DBG" while debug capture is on
            // and " ● CAP" while a map capture scans (" ○ CAP" paused).
            String pill = (Session.capturing() ? "● REC" : "○ IDLE")
                    + (DebugStreams.any() ? " ● DBG" : "")
                    + (Captures.anyActive() ? " ● CAP" : Captures.anyRunning() ? " ○ CAP" : "");
            int pw = fr.width(pill) + 8;
            roundRect(g, x + W - PAD - pw, y + 3, pw, 11, (accent & 0x00FFFFFF) | 0x33000000);
            g.text(fr, pill, x + W - PAD - pw + 4, y + 5, accent, false);
        }
        cy += 21;
        if (hasRun) {
            String dur = "§r  §7" + RunTracker.formatDuration(System.currentTimeMillis() - run.startedAt);
            String ttl = runTitle(run);
            while (ttl.length() > 4 && fr.width("§l" + ttl + dur) > inner + 2)
                ttl = ttl.substring(0, ttl.length() - 2).trim() + "…"; // a long dungeon name never runs off the panel
            String head = "§l" + ttl + dur;
            if (draw)
                g.text(fr, head, left, cy, StatPanel.VALUE, true); // the region's alignment is the minimap caption's
            cy += 12;
            String area = RunTracker.currentArea();
            if (area != null) {
                if (draw) StatPanel.text(g, fr, "§7Area §f" + area, left, cy - 1, StatPanel.VALUE, false);
                cy += 10;
            }
        } else {
            if (draw) {
                g.text(fr, "No active run", left, cy, StatPanel.LABEL, false);
                g.text(
                        fr,
                        "leave town or press "
                                + KeyBindings.run().getTranslatedKeyMessage().getString(),
                        left,
                        cy + 10,
                        StatPanel.MUTED,
                        false);
            }
            cy += 22;
        }
        cy += StatPanel.draw(g, fr, sections, left, cy, inner, draw, true);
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

    /** Toasts wrap onto as many lines as they need (the green pickup toast clipped at one line). */
    private static void renderToasts(GuiGraphicsExtractor g, Font fr, int x, int y, boolean upward) {
        long now = System.currentTimeMillis();
        Iterator<Toast> it = TOASTS.iterator();
        while (it.hasNext()) if (now - it.next().t > TOAST_MS) it.remove();
        int ty = y;
        for (int i = TOASTS.size() - 1; i >= 0; i--) {
            Toast t = TOASTS.get(i);
            long age = now - t.t;
            float in = Math.min(1F, age / 180F);
            float a = Math.max(0F, Math.min(in, Math.min(1F, (TOAST_MS - age) / 400F)));
            boolean hasIcon = t.icon != null && !t.icon.isEmpty();
            int textX = x + (hasIcon ? 20 : 7);
            List<String> lines = StatPanel.wrap(fr, t.text, (int) ((W - (textX - x) - 5) / StatPanel.textScale()));
            int th = Math.max(16, 6 + lines.size() * 9);
            int drop = (int) ((1F - easeOut(in)) * 6) * (upward ? 1 : -1);
            int top = (upward ? ty - th : ty) + drop;
            boolean gold = t.color == GOLD || t.color == 0xFFFFAA00;
            if (gold) roundRect(g, x - 1, top - 1, W + 2, th + 2, ((int) (a * 0x70) << 24) | 0xFFAA00);
            roundRect(g, x, top, W, th, ((int) (a * 0xC8) << 24) | 0x0D1017);
            g.fill(x, top + 1, x + 2, top + th - 1, ((int) (a * 255) << 24) | (t.color & 0xFFFFFF));
            if (hasIcon && a > 0.6F) StatPanel.icon(g, t.icon, x + 5, top + (th - 12) / 2, 0.75F);
            int alpha = Math.max(0x10, (int) (a * 255)) << 24;
            for (int l = 0; l < lines.size(); l++) {
                g.pose().pushMatrix();
                g.pose().translate(textX, top + 4 + l * 9);
                g.pose().scale(StatPanel.textScale(), StatPanel.textScale());
                g.text(fr, lines.get(l), 0, 0, alpha | 0xFFFFFF, true);
                g.pose().popMatrix();
            }
            ty = upward ? top - 2 : top + th + 2;
        }
    }

    static void roundRect(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
        g.fill(x + 1, y, x + w - 1, y + h, color);
        g.fill(x, y + 1, x + 1, y + h - 1, color);
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, color);
    }

    private static float easeOut(float t) {
        return 1F - (1F - t) * (1F - t);
    }
}
