package com.drtheory.companion.app.menu;

import com.drtheory.companion.api.v0.SettingRef;
import com.drtheory.companion.api.v0.SettingsEntry;
import com.drtheory.companion.app.SessionControl;
import com.drtheory.companion.app.menu.SettingsTable.Row;
import com.drtheory.companion.core.config.CompanionConfig;
import com.drtheory.companion.core.config.Setting;
import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.core.io.Lang;
import com.drtheory.companion.hud.HostLayout;
import com.drtheory.companion.platform.session.Session;

/** What the Settings screen's rows read and change: the stored switch of a row, a click on a toggle or a stepper. */
final class SettingsActions {

    private SettingsActions() {}

    /** The stored switch (a module being off doesn't change it). */
    static boolean on(Row r) {
        if (r.setting() != null) return r.setting().stored();
        String key = r.key();
        throw new IllegalArgumentException(key);
    }

    static void toggle(Row r) {
        if (r.setting() != null) {
            boolean v = !r.setting().stored();
            CompanionConfig.update(r.setting(), v);
            if (r.setting() == Settings.MODULE_RUN) SessionControl.captureSwitched(v);
            if (r.setting() == Settings.MODULE_DEBUG) {
                CompanionConfig.update(Settings.DEBUG_LOGGING, v); // the 3.1.2 key, kept equal for a rollback
                Session.chat(Lang.get(v ? "drtcompanion.menu.debugOn" : "drtcompanion.menu.debugOff"));
            }
            return;
        }
        String key = r.key();
        throw new IllegalArgumentException(key);
    }

    static void stepElement(String key, boolean right) {
        HostLayout.stepMode(key, !right);
    }

    // ---- the entry kinds of a module's page (stepper, choice, action, text, colour, custom) ----

    private static Row editing;
    private static StringBuilder editBuffer;

    /** The text at the right of a page row: a stepper's number and unit, a choice's option, a text or a colour, a custom row's value. */
    @SuppressWarnings("unchecked")
    static String entryValue(Row r) {
        return switch (r.entry()) {
            case SettingsEntry.Stepper st -> {
                Object v = ((Setting<Integer>) st.setting()).stored();
                yield v + (st.unit().isEmpty() ? "" : " " + st.unit());
            }
            case SettingsEntry.Choice c -> {
                String o = String.valueOf(((Setting<String>) c.setting()).stored());
                String t = Lang.find("drtcompanion.settings." + r.section() + "." + r.key() + ".opt." + o);
                yield t != null ? t : o;
            }
            case SettingsEntry.Text t -> editing(r) ? editBuffer.toString() : ((Setting<String>) t.setting()).stored();
            case SettingsEntry.Colour c ->
                editing(r) ? editBuffer.toString() : ((Setting<String>) c.setting()).stored();
            case SettingsEntry.Custom c -> c.cell().value();
            default -> "";
        };
    }

    /** The RGB of a colour row (0 when the stored text is not {@code #RRGGBB}). */
    @SuppressWarnings("unchecked")
    static int colourOf(Row r) {
        String v = ((Setting<String>) ((SettingsEntry.Colour) r.entry()).setting()).stored();
        return validColour(v) ? Integer.parseInt(v.substring(1), 16) : 0;
    }

    static boolean validColour(String v) {
        return v != null && v.matches("#[0-9a-fA-F]{6}");
    }

    /** A click on a stepper, choice, action or custom row: {@code up} is the right half or the right button. */
    @SuppressWarnings("unchecked")
    static void clickEntry(Row r, boolean up, boolean shift) {
        switch (r.entry()) {
            case SettingsEntry.Stepper st -> {
                Setting<Integer> s = (Setting<Integer>) st.setting();
                int step = st.step() * (shift ? 5 : 1);
                CompanionConfig.update(s, nextStep(s.stored(), up, step, st.min(), st.max()));
            }
            case SettingsEntry.Choice c -> {
                Setting<String> s = (Setting<String>) c.setting();
                int n = c.options().size();
                int at = Math.max(0, c.options().indexOf(s.stored()));
                CompanionConfig.update(s, c.options().get(Math.floorMod(at + (up ? 1 : -1), n)));
            }
            case SettingsEntry.Action a -> a.action().run();
            case SettingsEntry.Custom c -> c.cell().click(up, shift);
            default -> {}
        }
    }

    /** A stepper's value after a click: {@code step} up (or down), wrapping round between {@code min} and {@code max}. */
    static int nextStep(int current, boolean up, int step, int min, int max) {
        int v = current + (up ? step : -step);
        return v > max ? min : v < min ? max : v;
    }

    /** Starts editing a text or colour row in place. */
    @SuppressWarnings("unchecked")
    static void startEdit(Row r) {
        commitEdit();
        editing = r;
        editBuffer = new StringBuilder(((Setting<String>) settingOf(r)).stored());
    }

    private static SettingRef settingOf(Row r) {
        return r.entry() instanceof SettingsEntry.Colour c ? c.setting() : ((SettingsEntry.Text) r.entry()).setting();
    }

    static boolean editing(Row r) {
        return editing == r;
    }

    static boolean editing() {
        return editing != null;
    }

    /** A typed character while a row is edited; false when none is. */
    static boolean typed(int codepoint) {
        if (editing == null) return false;
        int max = editing.entry() instanceof SettingsEntry.Text t ? t.maxLength() : 7;
        if (codepoint >= 32 && codepoint != 127 && editBuffer.length() < max) editBuffer.appendCodePoint(codepoint);
        return true;
    }

    /** A key while a row is edited (Enter keeps, Escape drops, Backspace erases); false when none is. */
    static boolean editKey(int key) {
        if (editing == null) return false;
        if (key == com.mojang.blaze3d.platform.InputConstants.KEY_RETURN
                || key == com.mojang.blaze3d.platform.InputConstants.KEY_NUMPADENTER) commitEdit();
        else if (key == com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE) cancelEdit();
        else if (key == com.mojang.blaze3d.platform.InputConstants.KEY_BACKSPACE && editBuffer.length() > 0)
            editBuffer.setLength(editBuffer.length() - 1);
        return true;
    }

    /** Keeps the edited text (a colour only when it is {@code #RRGGBB}). */
    @SuppressWarnings("unchecked")
    static void commitEdit() {
        if (editing == null) return;
        String v = editBuffer.toString();
        if (!(editing.entry() instanceof SettingsEntry.Colour) || validColour(v))
            CompanionConfig.update((Setting<String>) settingOf(editing), v);
        cancelEdit();
    }

    static void cancelEdit() {
        editing = null;
        editBuffer = null;
    }
}
