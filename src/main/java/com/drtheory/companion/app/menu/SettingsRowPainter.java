package com.drtheory.companion.app.menu;

import static com.drtheory.companion.ui.Theme.ACCENT;
import static com.drtheory.companion.ui.Theme.OFF;
import static com.drtheory.companion.ui.Theme.ON;

import com.drtheory.companion.app.menu.SettingsTable.Row;
import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.core.domain.ProcKind;
import com.drtheory.companion.core.domain.ProcPlace;
import com.drtheory.companion.core.io.Lang;
import com.drtheory.companion.core.text.Stamp;
import com.drtheory.companion.core.text.TextFit;
import com.drtheory.companion.core.wipe.Wipe;
import com.drtheory.companion.feature.debug.DebugPrune;
import com.drtheory.companion.feature.debug.DebugSessions;
import com.drtheory.companion.feature.hud.HudLayout;
import com.drtheory.companion.feature.hud.HudPos;
import com.drtheory.companion.feature.hud.PlayerState;
import com.drtheory.companion.feature.hud.StatPanel;
import com.drtheory.companion.feature.map.CaveMode;
import com.drtheory.companion.feature.map.NameMode;
import com.drtheory.companion.feature.map.view.MiniMapConfig;
import com.drtheory.companion.feature.orbing.OrbSettings;
import com.drtheory.companion.feature.run.RunStore;
import com.drtheory.companion.ui.Theme;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Draws one row of the Settings list, by its kind. */
final class SettingsRowPainter {

    private final Font font;
    private final SettingsDebug debug;
    private final SettingsWipes wipes;
    /** Where each stepper value was last painted ({left, width}), so a click splits the very pixels the player sees. */
    private final java.util.Map<Row, int[]> painted = new java.util.HashMap<>();

    private int lastLeft = -1, lastWidth;

    SettingsRowPainter(Font font, SettingsDebug debug, SettingsWipes wipes) {
        this.font = font;
        this.debug = debug;
        this.wipes = wipes;
    }

    /** The row being drawn and the window's width: the text fitting ({@link #fit}) needs both. */
    private Row current;

    private int windowW;
    /** The full text of each row whose text was cut with an ellipsis in its last draw (shown as a tooltip on hover). */
    private final java.util.Map<Row, String> clipped = new java.util.HashMap<>();

    /** The full text of {@code r} when it is drawn cut, or null. */
    String clippedText(Row r) {
        return clipped.get(r);
    }

    /** {@code text} cut to {@code maxPx} screen pixels at the panel text scale; the full text is kept for the row's tooltip. */
    private String fit(String text, int maxPx) {
        TextFit.Fitted f = TextFit.trim(text, maxPx, s -> StatPanel.width(font, s));
        if (f.cut()) clipped.put(current, ChatFormatting.stripFormatting(text));
        return f.text();
    }

    /** Label (cut to the room left of the value), then the description in small print under it, wrapped to as many lines as it needs. */
    private void labelAndDesc(GuiGraphicsExtractor g, String label, String desc, int px, int y, int color) {
        TextFit.Fitted l = TextFit.trim(label, windowW - 26 - 110, font::width);
        if (l.cut()) clipped.put(current, ChatFormatting.stripFormatting(label));
        g.text(font, l.text(), px + 26, y + 2, color, false);
        g.pose().pushMatrix();
        g.pose().translate(px + 26, y + 12);
        g.pose().scale(SettingsLayout.DESC_SCALE, SettingsLayout.DESC_SCALE);
        int line = 0;
        for (String d : SettingsLayout.descLines(desc, windowW, font::width))
            g.text(
                    font,
                    d,
                    0,
                    (int) (line++ * SettingsLayout.DESC_LINE_H / SettingsLayout.DESC_SCALE),
                    0xFF7C8596,
                    false);
        g.pose().popMatrix();
    }

    /** The "◀ value ▶" text of a stepper row, or null for a row that is not a stepper. */
    static String stepperValue(Row r) {
        String v;
        switch (r.kind()) {
            case 5 -> v = Settings.PLATE_SCALE.get() + "%";
            case 8 ->
                v = r.key().equals("mmNames")
                        ? NameMode.parse(Settings.MAP_NAMES.get()).label()
                        : CaveMode.parse(Settings.MAP_CAVES.get()).id();
            case 9 -> v = MiniMapConfig.choiceLabel(r.key());
            case 10 -> v = HudPos.mode(r.key()).label();
            case 11 ->
                v = r.key().equals("defaultLimit")
                        ? (OrbSettings.defaultLimit() == 0
                                ? Lang.get("drtcompanion.menu.noLimit")
                                : String.valueOf(OrbSettings.defaultLimit()))
                        : OrbSettings.minimumPctOf(r.key()) + " %";
            case 12 -> v = Settings.DEBUG_KEEP_DAYS.get() + " days";
            case 17 -> v = "T" + Settings.EVENT_MIN_TIER.get();
            case 18 -> v = Settings.combatFull() ? "Full" : "Basic";
            case 20 ->
                v = ProcPlace.parse(Settings.procLine(ProcKind.byId(r.key())).stored())
                        .label();
            case 21 -> v = Settings.DEBUG_RADIUS.get() + " blocks";
            case 23 -> {
                String f = Settings.procSoundFile(ProcKind.byId(r.key())).stored();
                v = f == null || f.isEmpty() ? Lang.get("drtcompanion.menu.builtIn") : f;
            }
            case 22 -> {
                int mb = Settings.DEBUG_MAX_MB.get();
                v = mb == 0 ? Lang.get("drtcompanion.menu.noCap") : DebugPrune.human(mb * (1L << 20));
            }
            default -> {
                return null;
            }
        }
        return "◀ " + v + " ▶";
    }

    /** Whether a click at {@code mx} on this stepper row lies on its up (▶) half. */
    boolean stepsUp(Row r, double mx, int px, int pw) {
        String v = stepperValue(r);
        if (v == null) return false;
        int[] at = painted.get(r);
        if (at != null) return SettingsLayout.onUpHalf(mx, at[0], at[1]);
        return SettingsLayout.onUpSide(mx, px, pw, StatPanel.width(font, v));
    }

    /** A stepper's value at the right: "◀ value ▶". */
    private void value(GuiGraphicsExtractor g, String val, int px, int pw, int y, int color) {
        lastWidth = StatPanel.width(font, val);
        lastLeft = px + pw - 14 - lastWidth;
        StatPanel.text(g, font, val, lastLeft, y + 3, color, false);
    }

    /**
     * @param px the window's left edge, @param pw its width, @param y the row's top, @param h its height
     * @param modOn whether the tab's module is on, @param tab the open tab
     */
    void draw(GuiGraphicsExtractor g, Row r, int px, int pw, int y, int h, boolean modOn, String tab) {
        lastLeft = -1;
        current = r;
        windowW = pw;
        clipped.remove(r);
        try {
            drawRow(g, r, px, pw, y, h, modOn, tab);
        } finally {
            if (lastLeft >= 0 && stepperValue(r) != null) painted.put(r, new int[] {lastLeft, lastWidth});
        }
    }

    private void drawRow(GuiGraphicsExtractor g, Row r, int px, int pw, int y, int h, boolean modOn, String tab) {
        int labelColor = modOn ? StatPanel.VALUE : StatPanel.MUTED;
        int valueColor = modOn ? ACCENT : StatPanel.MUTED;
        switch (r.kind()) {
            case 0 ->
                StatPanel.text(
                        g,
                        font,
                        (SettingsTable.folded(tab, r.key()) ? "§7▸ " : "§7▾ ") + "§l" + r.label(),
                        px + 10,
                        y + 3,
                        StatPanel.MUTED,
                        false);
            case 5 -> {
                labelAndDesc(g, r.label(), r.desc(), px, y, labelColor);
                value(g, stepperValue(r), px, pw, y, valueColor);
            }
            case 8 -> {
                labelAndDesc(g, r.label(), r.desc(), px, y, labelColor);
                value(g, stepperValue(r), px, pw, y, valueColor);
            }
            case 10 -> {
                labelAndDesc(g, r.label(), r.desc(), px, y, labelColor);
                value(g, stepperValue(r), px, pw, y, valueColor);
            }
            case 11 -> {
                labelAndDesc(g, r.label(), r.desc(), px, y, labelColor);
                value(g, stepperValue(r), px, pw, y, valueColor);
            }
            case 9 -> {
                labelAndDesc(g, r.label(), r.desc(), px, y, labelColor);
                value(g, stepperValue(r), px, pw, y, valueColor);
            }
            case 6 -> session(g, r, px, pw, y);
            case 15 -> wipe(g, r, px, pw, y);
            case 16 ->
                StatPanel.text(g, font, fit(wipes.statusLine(), pw - 26 - 12), px + 26, y + 1, StatPanel.MUTED, false);
            case 19 -> {
                boolean isOn = r.setting().stored();
                checkbox(g, px + 12, y + 3, isOn, true);
                labelAndDesc(g, r.label(), r.desc(), px, y, labelColor);
                String play = Lang.get("drtcompanion.menu.play");
                value(g, play, px, pw, y, valueColor);
                String state = isOn ? Lang.get("drtcompanion.menu.on") : Lang.get("drtcompanion.menu.off");
                StatPanel.text(
                        g,
                        font,
                        state,
                        px + pw - 74 - StatPanel.width(font, state),
                        y + 3,
                        isOn ? ON : 0xFFF87171,
                        false);
            }
            case 20 -> {
                labelAndDesc(g, r.label(), r.desc(), px, y, labelColor);
                value(g, stepperValue(r), px, pw, y, valueColor);
            }
            case 23 -> {
                labelAndDesc(g, r.label(), r.desc(), px, y, labelColor);
                value(g, fit(stepperValue(r), pw / 2), px, pw, y, valueColor);
            }
            case 18 -> {
                labelAndDesc(g, r.label(), r.desc(), px, y, labelColor);
                value(g, stepperValue(r), px, pw, y, valueColor);
            }
            case 17 -> {
                labelAndDesc(g, r.label(), r.desc(), px, y, labelColor);
                value(g, stepperValue(r), px, pw, y, valueColor);
            }
            case 21 -> {
                labelAndDesc(g, r.label(), r.desc(), px, y, labelColor);
                value(g, stepperValue(r), px, pw, y, valueColor);
            }
            case 22 -> {
                labelAndDesc(g, r.label(), r.desc(), px, y, StatPanel.VALUE);
                value(g, stepperValue(r), px, pw, y, ACCENT);
            }
            case 12 -> {
                labelAndDesc(g, r.label(), r.desc(), px, y, StatPanel.VALUE);
                value(g, stepperValue(r), px, pw, y, ACCENT);
            }
            case 14 -> {
                long now = System.currentTimeMillis();
                boolean chat = r.key().equals("clearChatHistory");
                boolean done =
                        chat ? SettingsActions.chatClearedRecently(now) : SettingsActions.trinketsResetRecently(now);
                labelAndDesc(
                        g,
                        r.label(),
                        done
                                ? "§a"
                                        + (chat
                                                ? Lang.get("drtcompanion.menu.chatHistoryDeleted")
                                                : PlayerState.REFRESH_HINT)
                                : r.desc(),
                        px,
                        y,
                        labelColor);
                value(
                        g,
                        done ? Lang.get("drtcompanion.menu.cleared") : Lang.get("drtcompanion.menu.reset"),
                        px,
                        pw,
                        y,
                        valueColor);
            }
            case 13 -> {
                StatPanel.text(g, font, fit(debug.pruneLabel(), pw - 26 - 100), px + 26, y + 1, StatPanel.VALUE, false);
                boolean armed = debug.pruneArmed(System.currentTimeMillis());
                String act = debug.pruning()
                        ? Lang.get("drtcompanion.menu.deleting")
                        : armed ? Lang.get("drtcompanion.menu.confirm") : Lang.get("drtcompanion.menu.delete");
                StatPanel.text(g, font, act, px + pw - 14 - StatPanel.width(font, act), y + 1, StatPanel.MUTED, false);
            }
            case 7 ->
                StatPanel.text(
                        g,
                        font,
                        fit("§7" + (r.key().equals("usage") ? debug.usageLine() : r.label()), pw - 26 - 12),
                        px + 26,
                        y + 1,
                        StatPanel.MUTED,
                        false);
            case 1, 4 -> option(g, r, px, pw, y, h, modOn);
            default -> statsRow(g, r, px, pw, y, modOn);
        }
    }

    private void session(GuiGraphicsExtractor g, Row r, int px, int pw, int y) {
        DebugSessions.Info si = debug.sessionInfo(r.key());
        boolean act = SettingsDebug.active(r.key());
        String when = si == null ? r.key() : Stamp.full(si.startMs());
        String line = when + "  §7"
                + (si == null
                        ? ""
                        : SettingsLayout.duration(si, act, System.currentTimeMillis()) + "  ·  "
                                + RunStore.human(si.bytes()));
        StatPanel.text(g, font, fit(line, pw - 26 - 90), px + 26, y + 1, StatPanel.VALUE, false);
        boolean armed = debug.sessionArmed(r.key(), System.currentTimeMillis());
        String act2 = act
                ? Lang.get("drtcompanion.menu.active")
                : armed ? Lang.get("drtcompanion.menu.confirm") : Lang.get("drtcompanion.menu.delete");
        StatPanel.text(g, font, act2, px + pw - 14 - StatPanel.width(font, act2), y + 1, StatPanel.MUTED, false);
    }

    /** A wipe: date and name, what it holds, and the two actions (Archive or Restore, Delete). */
    private void wipe(GuiGraphicsExtractor g, Row r, int px, int pw, int y) {
        Wipe w = wipes.find(r.key());
        if (w == null) return;
        long now = System.currentTimeMillis();
        String state = w.isArchived()
                ? Lang.get("drtcompanion.menu.archivedRows", w.archived().total())
                : "";
        StatPanel.text(
                g,
                font,
                fit(w.date() + "  " + w.name() + state, pw - 170 - 26),
                px + 26,
                y + 1,
                StatPanel.VALUE,
                false);
        boolean busy = wipes.busy();
        String main = w.isArchived()
                ? Lang.get("drtcompanion.menu.restore")
                : wipes.armed("a:" + w.id(), now)
                        ? Lang.get("drtcompanion.menu.confirm")
                        : Lang.get("drtcompanion.menu.archive");
        String del = w.isArchived()
                ? ""
                : wipes.armed("d:" + w.id(), now)
                        ? Lang.get("drtcompanion.menu.confirm")
                        : Lang.get("drtcompanion.menu.delete");
        if (busy) main = "§8" + net.minecraft.ChatFormatting.stripFormatting(main);
        StatPanel.text(g, font, main, px + pw - 140, y + 1, StatPanel.MUTED, false);
        StatPanel.text(g, font, del, px + pw - 14 - StatPanel.width(font, del), y + 1, StatPanel.MUTED, false);
    }

    private void option(GuiGraphicsExtractor g, Row r, int px, int pw, int y, int h, boolean modOn) {
        boolean master = r.kind() == 4,
                isOn = SettingsActions.on(r),
                // the clean-up of old sessions works with the Debug module off, so its switch does too
                enabled =
                        master
                                || modOn
                                || r.key().equals("debugPruneAuto")
                                || r.key().equals("compressLogs");
        if (master) g.fill(px + 6, y, px + pw - 6, y + h - 1, 0x30000000);
        checkbox(g, px + 12, y + 3, isOn, enabled);
        labelAndDesc(
                g,
                (master ? "§l" : "") + r.label() + (master ? Lang.get("drtcompanion.menu.moduleSuffix") : ""),
                r.desc(),
                px,
                y,
                enabled ? StatPanel.VALUE : StatPanel.MUTED);
        String state = !enabled
                ? Lang.get("drtcompanion.menu.moduleOff")
                : isOn ? Lang.get("drtcompanion.menu.on") : Lang.get("drtcompanion.menu.off");
        value(g, state, px, pw, y, !enabled ? StatPanel.MUTED : isOn ? ON : 0xFFF87171);
    }

    private void statsRow(GuiGraphicsExtractor g, Row r, int px, int pw, int y, boolean modOn) {
        boolean enabled = modOn && (r.kind() == 2 || HudLayout.sectionOn(r.section()));
        boolean isOn = r.kind() == 2 ? HudLayout.sectionOn(r.key()) : HudLayout.itemSwitch(r.section(), r.key());
        int indent = r.kind() == 3 ? 26 : 12;
        checkbox(g, px + indent, y + 1, isOn, enabled);
        g.text(
                font,
                TextFit.trim(r.kind() == 2 ? "§l" + r.label() : r.label(), pw - indent - 14 - 20, font::width)
                        .text(),
                px + indent + 14,
                y + 1,
                enabled ? StatPanel.VALUE : StatPanel.MUTED,
                false);
    }

    private static void checkbox(GuiGraphicsExtractor g, int x, int y, boolean on, boolean enabled) {
        int frame = enabled ? Theme.MUTED : Theme.OFF;
        g.fill(x, y, x + 9, y + 9, frame);
        g.fill(x + 1, y + 1, x + 8, y + 8, Theme.FIELD);
        if (on) g.fill(x + 2, y + 2, x + 7, y + 7, enabled ? ON : OFF);
    }
}
