package com.drtheory.companion.app.menu;

import com.drtheory.companion.api.v0.Issue;
import com.drtheory.companion.app.SafetyControl;
import com.drtheory.companion.app.host.ModuleState;
import com.drtheory.companion.app.host.ModuleStates;
import com.drtheory.companion.app.menu.SettingsTable.Row;
import com.drtheory.companion.core.config.ModuleSwitches;
import com.drtheory.companion.core.diag.debug.DebugSessions;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.core.io.Lang;
import com.drtheory.companion.core.text.ByteSize;
import com.drtheory.companion.core.text.Stamp;
import com.drtheory.companion.core.text.TextFit;
import com.drtheory.companion.core.wipe.Wipe;
import com.drtheory.companion.hud.HostLayout;
import com.drtheory.companion.ui.CoreTokens;
import com.drtheory.companion.ui.ModText;
import com.drtheory.companion.ui.ScaledText;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.jspecify.annotations.Nullable;

/** Draws one row of the Settings list, by its kind. */
final class SettingsRowPainter {

    private final Font font;
    private final SettingsDebug debug;
    private final SettingsWipes wipes;
    /** Where each stepper value was last painted ({left, width}), so a click splits the very pixels the player sees. */
    private final java.util.Map<Row, int[]> painted = new java.util.HashMap<>();

    private int lastLeft = -1, lastWidth;
    private final ThemeRows themes;

    SettingsRowPainter(Font font, SettingsDebug debug, SettingsWipes wipes) {
        this.font = font;
        this.debug = debug;
        this.wipes = wipes;
        this.themes = new ThemeRows(font);
    }

    /** The Theme tab's rows (cards, preview, hue slider). */
    ThemeRows themes() {
        return themes;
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
        TextFit.Fitted f = TextFit.trim(text, maxPx, s -> ScaledText.width(font, s));
        if (f.cut()) clipped.put(current, ChatFormatting.stripFormatting(text));
        return f.text();
    }

    /** Label (cut to the room left of the value), then the description in small print under it, wrapped to as many lines as it needs. */
    private void labelAndDesc(GuiGraphicsExtractor g, String label, String desc, int px, int y, int color) {
        labelAndDesc(g, label, desc, px, y, color, 0);
    }

    private void labelAndDesc(GuiGraphicsExtractor g, String label, String desc, int px, int y, int color, int indent) {
        TextFit.Fitted l = TextFit.trim(label, windowW - 26 - 110, font::width);
        if (l.cut()) clipped.put(current, ChatFormatting.stripFormatting(label));
        ModText.text(g, font, l.text(), px + 26, y + 2, color, false);
        g.pose().pushMatrix();
        g.pose().translate(px + 26, y + 12);
        g.pose().scale(SettingsLayout.DESC_SCALE, SettingsLayout.DESC_SCALE);
        int line = 0;
        for (String d : SettingsLayout.descLines(desc, windowW - indent, font::width))
            ModText.text(
                    g,
                    font,
                    d,
                    0,
                    (int) (line++ * SettingsLayout.DESC_LINE_H / SettingsLayout.DESC_SCALE),
                    CoreTokens.DESC_TEXT.argb(),
                    false);
        g.pose().popMatrix();
    }

    /** The "◀ value ▶" text of a stepper row, or null for a row that is not a stepper. */
    static String stepperValue(Row r) {
        String v;
        switch (r.kind()) {
            case 10 -> v = HostLayout.mode(r.key()).label();
            case SettingsTable.STEPPER, SettingsTable.CHOICE, SettingsTable.CUSTOM -> v = SettingsActions.entryValue(r);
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
        return SettingsLayout.onUpSide(mx, px, pw, ScaledText.width(font, v));
    }

    /** A stepper's value at the right: "◀ value ▶". */
    private void value(GuiGraphicsExtractor g, String val, int px, int pw, int y, int color) {
        lastWidth = ScaledText.width(font, val);
        lastLeft = px + pw - 14 - lastWidth;
        ScaledText.text(g, font, val, lastLeft, y + 3, color, false);
    }

    /**
     * @param px the window's left edge, @param pw its width, @param y the row's top, @param h its height
     * @param tab the open tab
     */
    void draw(GuiGraphicsExtractor g, Row r, int px, int pw, int y, int h, String tab) {
        lastLeft = -1;
        current = r;
        windowW = pw;
        clipped.remove(r);
        try {
            drawRow(g, r, px, pw, y, h, tab);
        } finally {
            if (lastLeft >= 0 && stepperValue(r) != null) painted.put(r, new int[] {lastLeft, lastWidth});
        }
    }

    private void drawRow(GuiGraphicsExtractor g, Row r, int px, int pw, int y, int h, String tab) {
        int labelColor = CoreTokens.VALUE.argb();
        int valueColor = CoreTokens.ACCENT.argb();
        switch (r.kind()) {
            case 0 ->
                ScaledText.text(
                        g,
                        font,
                        (SettingsTable.folded(tab, r.key()) ? "§7▸ " : "§7▾ ") + "§l" + r.label(),
                        px + 10,
                        y + 3,
                        CoreTokens.FAINT.argb(),
                        false);
            case 10 -> {
                labelAndDesc(g, r.label(), r.desc(), px, y, labelColor);
                value(g, stepperValue(r), px, pw, y, valueColor);
            }
            case 6 -> session(g, r, px, pw, y);
            case 15 -> wipe(g, r, px, pw, y);
            case 16 ->
                ScaledText.text(
                        g, font, fit(wipes.statusLine(), pw - 26 - 12), px + 26, y + 1, CoreTokens.FAINT.argb(), false);
            case SettingsTable.STEPPER, SettingsTable.CHOICE, SettingsTable.CUSTOM -> {
                labelAndDesc(g, r.label(), r.desc(), px, y, labelColor);
                value(g, stepperValue(r), px, pw, y, valueColor);
            }
            case SettingsTable.BUG_REPORT -> {
                labelAndDesc(g, r.label(), r.desc(), px, y, labelColor);
                value(g, "[ " + Lang.get("drtcompanion.menu.run") + " ]", px, pw, y, valueColor);
            }
            case SettingsTable.MOVE_HUD -> {
                labelAndDesc(g, r.label(), r.desc(), px, y, labelColor);
                value(g, "[ " + Lang.get("drtcompanion.menu.run") + " ]", px, pw, y, valueColor);
            }
            case SettingsTable.DIAG_ACTION -> {
                labelAndDesc(g, r.label(), r.desc(), px, y, labelColor);
                value(g, "[ " + Lang.get("drtcompanion.menu.run") + " ]", px, pw, y, valueColor);
            }
            case SettingsTable.VERBOSE -> {
                labelAndDesc(g, r.label(), r.desc(), px, y, labelColor);
                value(
                        g,
                        Lang.get(SafetyControl.verbose(r.key()) ? "drtcompanion.menu.on" : "drtcompanion.menu.off"),
                        px,
                        pw,
                        y,
                        valueColor);
            }
            case SettingsTable.ACTION -> {
                labelAndDesc(g, r.label(), r.desc(), px, y, labelColor);
                value(g, "[ " + Lang.get("drtcompanion.menu.run") + " ]", px, pw, y, valueColor);
            }
            case SettingsTable.TEXT, SettingsTable.COLOUR -> {
                labelAndDesc(g, r.label(), r.desc(), px, y, labelColor);
                String v = SettingsActions.entryValue(r);
                if (SettingsActions.editing(r)) v = v + "_";
                value(g, fit(v, pw / 2), px, pw, y, valueColor);
                if (r.kind() == SettingsTable.COLOUR && SettingsActions.validColour(SettingsActions.entryValue(r))) {
                    int rgb = SettingsActions.colourOf(r);
                    int sx = lastLeft - 14;
                    g.fill(sx, y + 2, sx + 10, y + 12, CoreTokens.MUTED.argb());
                    g.fill(sx + 1, y + 3, sx + 9, y + 11, net.minecraft.util.ARGB.opaque(rgb));
                }
            }
            case 7 ->
                ScaledText.text(
                        g,
                        font,
                        fit("§7" + (r.key().equals("usage") ? debug.usageLine() : r.label()), pw - 26 - 12),
                        px + 26,
                        y + 1,
                        CoreTokens.FAINT.argb(),
                        false);
            case 24 -> module(g, r, px, pw, y);
            case SettingsTable.THEME_CARDS, SettingsTable.THEME_PREVIEW, SettingsTable.THEME_HUE ->
                themes.draw(g, r, px, pw, y, h);
            case SettingsTable.ISSUE -> issue(g, r, px, pw, y);
            case 1 -> option(g, r, px, pw, y, h);
            default -> {}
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
                                + ByteSize.human(si.bytes()));
        ScaledText.text(g, font, fit(line, pw - 26 - 90), px + 26, y + 1, CoreTokens.VALUE.argb(), false);
        boolean armed = debug.sessionArmed(r.key(), System.currentTimeMillis());
        String act2 = act
                ? Lang.get("drtcompanion.menu.active")
                : armed ? Lang.get("drtcompanion.menu.confirm") : Lang.get("drtcompanion.menu.delete");
        ScaledText.text(
                g, font, act2, px + pw - 14 - ScaledText.width(font, act2), y + 1, CoreTokens.FAINT.argb(), false);
    }

    /** A wipe: date and name, what it holds, and the two actions (Archive or Restore, Delete). */
    private void wipe(GuiGraphicsExtractor g, Row r, int px, int pw, int y) {
        Wipe w = wipes.find(r.key());
        if (w == null) return;
        long now = System.currentTimeMillis();
        String state = w.isArchived()
                ? Lang.get("drtcompanion.menu.archivedRows", w.archived().total())
                : "";
        ScaledText.text(
                g,
                font,
                fit(w.date() + "  " + w.name() + state, pw - 170 - 26),
                px + 26,
                y + 1,
                CoreTokens.VALUE.argb(),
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
        ScaledText.text(g, font, main, px + pw - 140, y + 1, CoreTokens.FAINT.argb(), false);
        ScaledText.text(
                g, font, del, px + pw - 14 - ScaledText.width(font, del), y + 1, CoreTokens.FAINT.argb(), false);
    }

    /** Whether the Re-enable button of a crashed module row was hit at {@code x} (the right edge of the row). */
    static boolean onReenable(int x, int px, int pw) {
        return x >= px + pw - 14 - REENABLE_W;
    }

    private static final int REENABLE_W = 70;

    private static final int FIX_GAP = 6;

    /** The fix buttons painted at the right of each issue row: left edge and width of each, in order. */
    private final java.util.Map<Row, int[]> fixBoxes = new java.util.IdentityHashMap<>();

    /** An open issue of the Diagnostics tab: its title and detail, and one "[ label ]" button for each fix at the right. */
    private void issue(GuiGraphicsExtractor g, Row r, int px, int pw, int y) {
        Issue is = ModuleStates.health().get(Id.parse(r.key()));
        int color = is == null || is.severity() == Issue.Severity.INFO
                ? CoreTokens.VALUE.argb()
                : is.severity() == Issue.Severity.ERROR ? CoreTokens.RED_SOFT.argb() : CoreTokens.AMBER.argb();
        labelAndDesc(g, r.label(), r.desc(), px, y, color);
        List<Issue.Fix> fixes = is == null ? List.of() : is.fixes();
        int[] boxes = new int[fixes.size() * 2];
        int right = px + pw - 14;
        for (int k = fixes.size() - 1; k >= 0; k--) {
            Issue.Fix f = fixes.get(k);
            String label = "[ " + Lang.get(f.labelKey(), f.labelArgs().toArray()) + " ]";
            int w = ScaledText.width(font, label);
            ScaledText.text(g, font, label, right - w, y + 3, CoreTokens.ACCENT.argb(), false);
            boxes[k * 2] = right - w;
            boxes[k * 2 + 1] = w;
            right -= w + FIX_GAP;
        }
        fixBoxes.put(r, boxes);
    }

    /** The index of the fix button of the issue row {@code r} under {@code x} as last painted, or -1. */
    int fixAt(Row r, double x) {
        int[] b = fixBoxes.get(r);
        if (b == null) return -1;
        for (int k = 0; k < b.length / 2; k++) if (x >= b[k * 2] && x < b[k * 2] + b[k * 2 + 1]) return k;
        return -1;
    }

    /** The Modules tab: the switch, the module's state and what it requires or uses; a crashed module has Re-enable. */
    private void module(GuiGraphicsExtractor g, Row r, int px, int pw, int y) {
        Id id = Id.parse(r.key());
        ModuleState st = r.setting() == null ? ModuleStates.state(id) : null;
        boolean on = r.setting() != null
                ? r.setting().stored()
                : ModuleSwitches.enabled(r.key(), ModuleStates.defaultEnabled(id));
        String label;
        int color;
        boolean parentOff = r.section() != null && !ModuleTree.on(r.section());
        if (!on || st == ModuleState.DISABLED) {
            label = Lang.get("drtcompanion.menu.mod.off");
            color = CoreTokens.FAINT.argb();
        } else if (parentOff) {
            label = Lang.get("drtcompanion.menu.mod.parentOff");
            color = CoreTokens.FAINT.argb();
        } else if (st == ModuleState.CRASHED) {
            label = Lang.get("drtcompanion.menu.mod.crashed");
            color = CoreTokens.RED_SOFT.argb();
        } else if (st == ModuleState.UNSATISFIED) {
            label = Lang.get("drtcompanion.menu.mod.missing");
            color = CoreTokens.AMBER.argb();
        } else {
            label = Lang.get("drtcompanion.menu.mod.active");
            color = CoreTokens.ON.argb();
        }
        int indent = SettingsLayout.moduleIndent(r);
        checkbox(g, px + 12 + indent, y + 3, on, true);
        labelAndDesc(
                g,
                (indent > 0 ? "§8└ §r" : "") + r.label(),
                moduleDesc(r),
                px + indent,
                y,
                parentOff ? CoreTokens.FAINT.argb() : CoreTokens.VALUE.argb(),
                indent);
        int right = px + pw - 14;
        if (st == ModuleState.CRASHED) {
            String re = Lang.get("drtcompanion.menu.modReenable");
            ScaledText.text(g, font, re, right - ScaledText.width(font, re), y + 3, CoreTokens.ACCENT.argb(), false);
            right -= REENABLE_W;
        }
        ScaledText.text(g, font, label, right - ScaledText.width(font, label), y + 3, color, false);
    }

    /** The small print of a module row: its description, what it requires and uses, and the reason it is not active; null for none. */
    static @Nullable String moduleDesc(Row r) {
        Id id = Id.parse(r.key());
        ModuleState st = r.setting() == null ? ModuleStates.state(id) : null;
        List<String> parts = new ArrayList<>();
        if (r.desc() != null) parts.add(r.desc());
        List<Id> requires = ModuleStates.requires(id);
        List<Id> uses = ModuleStates.uses(id);
        if (!requires.isEmpty()) parts.add(Lang.get("drtcompanion.menu.modRequires", join(requires)));
        if (!uses.isEmpty()) parts.add(Lang.get("drtcompanion.menu.modUses", join(uses)));
        String reason = ModuleStates.reason(id);
        if (st != null && st != ModuleState.ACTIVE && !reason.isEmpty()) parts.add(reason);
        return parts.isEmpty() ? null : String.join(" · ", parts);
    }

    private static String join(List<Id> ids) {
        List<String> out = new ArrayList<>();
        for (Id i : ids) {
            ModuleTree.Node nd = ModuleTree.node(i.toString());
            String name = nd == null ? null : Lang.find("drtcompanion.settings.modules.m." + nd.name() + ".name");
            out.add(name == null ? i.toString() : name);
        }
        return String.join(", ", out);
    }

    private void option(GuiGraphicsExtractor g, Row r, int px, int pw, int y, int h) {
        boolean isOn = SettingsActions.on(r), needsOther = r.gated(), enabled = !needsOther;
        checkbox(g, px + 12, y + 3, isOn, enabled);
        labelAndDesc(g, r.label(), r.desc(), px, y, enabled ? CoreTokens.VALUE.argb() : CoreTokens.FAINT.argb());
        String state =
                needsOther ? r.needs() : isOn ? Lang.get("drtcompanion.menu.on") : Lang.get("drtcompanion.menu.off");
        value(
                g,
                state,
                px,
                pw,
                y,
                !enabled ? CoreTokens.FAINT.argb() : isOn ? CoreTokens.ON.argb() : CoreTokens.RED_SOFT.argb());
    }

    private static void checkbox(GuiGraphicsExtractor g, int x, int y, boolean on, boolean enabled) {
        int frame = enabled ? CoreTokens.MUTED.argb() : CoreTokens.OFF.argb();
        g.fill(x, y, x + 9, y + 9, frame);
        g.fill(x + 1, y + 1, x + 8, y + 8, CoreTokens.FIELD.argb());
        if (on) g.fill(x + 2, y + 2, x + 7, y + 7, enabled ? CoreTokens.ON.argb() : CoreTokens.OFF.argb());
    }
}
