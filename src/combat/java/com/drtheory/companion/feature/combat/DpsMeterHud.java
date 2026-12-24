package com.drtheory.companion.feature.combat;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.api.v0.HudPhase;
import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.api.v0.ui.UiAnchor;
import com.drtheory.companion.api.v0.ui.UiContribution;
import com.drtheory.companion.api.v0.ui.UiLayout;
import com.drtheory.companion.api.v0.ui.UiNode;
import com.drtheory.companion.api.v0.ui.UiSurface;
import com.drtheory.companion.api.v0.ui.VanillaPart;
import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.ui.CoreTokens;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * The DPS meter window as the combat module's UI contribution, drawn from the lines and fight state {@link DpsMeter} keeps. It
 * shows while the combat module runs and its {@code dps} switch is on, whatever the DRT HUD switch says; the layout key is
 * {@code dps} (the id {@code drtcompanion:hud/dps}), so a saved offset keeps working.
 */
public final class DpsMeterHud {

    /** The contribution id; its layout key is {@code dps}. */
    static final Id ID = Id.of("hud", "dps");

    /** Draw position among the panels (after the objectives, before the mini quests). */
    static final int ORDER = 90;

    /** The right edge's distance from the screen's edge and the drop under the screen's middle. */
    private static final int MARGIN = 6, DROP = 60;

    private static final float TXT = 0.6F;
    private static final int W = 128, ROW_H = 11, TITLE_H = 11;

    /** The meter, movable (Move HUD entry {@code dps}), anchored to the screen's right edge a little under the middle. */
    public static UiContribution contribution(UiLayout layout) {
        return UiContribution.of(
                        ID,
                        UiSurface.OVERLAY,
                        UiAnchor.to(VanillaPart.SCREEN, UiAnchor.Edge.RIGHT, UiAnchor.Edge.RIGHT, -MARGIN, DROP),
                        ORDER,
                        () -> model(layout))
                .visibleWhen(CombatSettings.DPS_HUD)
                .inPhase(HudPhase.PANELS);
    }

    /** What one frame of the window shows. */
    private record View(List<DpsMeter.Line> lines, List<CombatLines.Row> extra, boolean full, int height) {}

    /**
     * WoW-meter style (Details! / Skada): a title strip, then one full-width bar per line — PvE Dealt, PvE Taken, PvP
     * Dealt, PvP Taken (those with a fight in the last ~28 s) — filled relative to the biggest DPS shown, with the name on
     * the left and "DPS · fight total" on the right, all in one text size. Dealt green / gold, taken red; a finished
     * fight's bar dims. No target names (the Damage chat has them).
     */
    private static UiNode model(UiLayout layout) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return null;
        long now = System.currentTimeMillis();
        boolean full = Settings.combatFull();
        boolean preview = !DpsMeter.anyShown(now);
        if (preview && !layout.editing()) return null;
        List<DpsMeter.Line> lines = DpsMeter.lines(now, preview);
        List<CombatLines.Row> extra = List.of();
        if (full) {
            long window = DpsMeter.FIGHT_GAP + DpsMeter.LINGER;
            extra = preview ? CombatLines.sample() : CombatLines.rows(CombatLive.live(window), CombatLive.pvp(window));
        }
        int h = TITLE_H + lines.size() * ROW_H + 1 + (extra.isEmpty() ? 0 : (extra.size() + 1) * ROW_H);
        View view = new View(lines, extra, full, h);
        return new UiNode.Canvas("dps", W, h, (p, cw, ch, pt) -> draw(p, view));
    }

    private static void draw(Painter p, View v) {
        double top = 1;
        for (DpsMeter.Line l : v.lines()) top = Math.max(top, l.dps());
        // Window: dark body, title strip with an accent underline.
        p.fill(0, 0, W, v.height(), CombatTokens.BODY);
        p.fill(0, 0, W, TITLE_H, CombatTokens.TITLE);
        p.fill(0, TITLE_H - 1, W, 1, CoreTokens.ACCENT);
        text(p, "Damage", 3, 2, CoreTokens.WHITE);
        String mode = v.full() ? "per second · fight" : "per second · median hit";
        text(p, mode, W - 3 - w(p, mode), 2, CoreTokens.MUTED);
        int ry = TITLE_H + 1;
        int idx = 1;
        for (DpsMeter.Line l : v.lines()) {
            boolean live = l.live();
            double dps = l.dps(), total = l.total();
            int fill = (int) Math.round((W - 2) * Math.min(1.0, dps / top));
            p.fill(1, ry, W - 2, ROW_H - 1, CoreTokens.SCRIM_25);
            int rgb = l.colour() & 0xFFFFFF;
            ColourToken bar = CombatTokens.data((live ? CoreTokens.SCRIM_75.argb() : CoreTokens.SCRIM_38.argb()) | rgb);
            p.fill(1, ry, fill, ROW_H - 1, bar);
            p.fill(1, ry, fill, 1, CoreTokens.HOVER); // a hint of gloss on top
            String left = idx++ + ". " + l.name();
            String right = DpsMeter.fmt(dps) + "/s · " + DpsMeter.fmt(v.full() ? total : l.median());
            ColourToken tc = live ? CoreTokens.WHITE : CoreTokens.NEUTRAL_GREY;
            text(p, left, 4, ry + 2, tc);
            text(p, right, W - 4 - w(p, right), ry + 2, tc);
            ry += ROW_H;
        }
        if (!v.extra().isEmpty()) drawExtra(p, v.extra(), ry);
    }

    /** The Beta lines: a thin header, then one row each (label left, value right, cut to the window's width). */
    private static void drawExtra(Painter p, List<CombatLines.Row> rows, int y) {
        p.fill(1, y, W - 2, ROW_H - 1, CombatTokens.EXTRA_HEADER);
        text(p, "Combat estimates", 4, y + 2, CoreTokens.COMBAT_GOLD);
        String beta = "Beta";
        text(p, beta, W - 4 - w(p, beta), y + 2, CoreTokens.COMBAT_GOLD);
        y += ROW_H;
        for (CombatLines.Row r : rows) {
            p.fill(1, y, W - 2, ROW_H - 1, CoreTokens.SCRIM_19);
            int room = W - 8;
            String left = fit(p, r.left(), r.right().isEmpty() ? room : room / 2);
            text(p, left, 4, y + 2, CombatTokens.data(r.colour()));
            if (!r.right().isEmpty()) {
                String right = fit(p, r.right(), room - w(p, left) - 4);
                text(p, right, W - 4 - w(p, right), y + 2, CoreTokens.WHITE);
            }
            y += ROW_H;
        }
    }

    private static String fit(Painter p, String s, int maxPx) {
        String t = s;
        while (t.length() > 1 && w(p, t) > maxPx) t = t.substring(0, t.length() - 1);
        return t;
    }

    /** All meter text: one size, with a shadow (readable over the bars). */
    private static void text(Painter p, String s, int x, int y, ColourToken colour) {
        p.pushScale(x, y, TXT);
        p.text(Component.literal(s), x, y, colour, true);
        p.popScale();
    }

    private static int w(Painter p, String s) {
        return (int) Math.ceil(p.width(Component.literal(s)) * TXT);
    }

    private DpsMeterHud() {}
}
