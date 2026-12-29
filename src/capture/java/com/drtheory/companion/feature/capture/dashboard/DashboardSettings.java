package com.drtheory.companion.feature.capture.dashboard;

import com.drtheory.companion.api.v0.SettingsEntry;
import com.drtheory.companion.core.config.CompanionConfig;
import com.drtheory.companion.core.config.FreshDefaults;
import com.drtheory.companion.core.config.Setting;
import com.drtheory.companion.core.config.Settings;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Which sections and cells of the run dashboard show (everything is always tracked), and which layout preset is active. Each
 * section and cell is a {@link Setting} in {@code config/drtcompanion.json} under {@code hud_layout} ("SECTION" and
 * "SECTION.cell" booleans); a cell is gated by its section, so a hidden section hides its cells. The active preset is
 * {@code ui.hudPreset}; your own switches (the "Custom" preset) are kept under {@code hud_layout_custom}, same shape. The fixed
 * presets are {@link DashboardPresets}.
 *
 * <p>Side effects ({@link Setting#onChange}): a switch the player changes saves the Custom preset and makes it active; a
 * preset the player picks writes its switches (Custom restores yours). A re-read of the file and the writes of a preset
 * apply cause neither.
 */
public final class DashboardSettings {

    private static final String CAT = "hud_layout";
    private static final String CUSTOM_CAT = "hud_layout_custom";

    /** The active preset ({@code ui.hudPreset}); a fresh config starts on {@link DashboardPresets#DEFAULT}. */
    public static final Setting<String> PRESET =
            Setting.string("ui", "hudPreset", DashboardPresets.CUSTOM).onChange(DashboardSettings::presetChanged);

    /** Set while a preset's switches are written: those writes are not manual switches. */
    private static boolean applying;

    /** The preset before the last change, to save the switches when Custom is left. */
    private static String previous = DashboardPresets.CUSTOM;

    /** "SECTION" / "SECTION.cell" to its switch, sections first then their cells, in the page's order. */
    private static final Map<String, Setting<Boolean>> SWITCHES = build();

    private static Map<String, Setting<Boolean>> build() {
        Map<String, Setting<Boolean>> out = new LinkedHashMap<>();
        // Only ids are read here: the icons are null while the registries are not bound (register time).
        for (StatPanel.Section s : StatPanel.sections(StatPanel.zeroSource(), 0, true)) {
            Setting<Boolean> section = switchOf(s.id);
            out.put(s.id, section);
            for (StatPanel.Cell c : s.cells)
                out.put(s.id + "." + c.id, switchOf(s.id + "." + c.id).gatedBy(section));
        }
        return out;
    }

    /** On unless the file says otherwise, as a missing switch has always read (a fresh config is written with {@link FreshDefaults#layout()}). */
    private static Setting<Boolean> switchOf(String key) {
        return Setting.bool(CAT, key, true).onChange(on -> switchChanged());
    }

    /** Whether a section shows. */
    public static boolean sectionOn(String section) {
        Setting<Boolean> s = SWITCHES.get(section);
        return s == null || s.get();
    }

    /** Whether a cell shows: its switch and its section's. */
    public static boolean itemOn(String section, String item) {
        Setting<Boolean> s = SWITCHES.get(section + "." + item);
        return s == null ? sectionOn(section) : s.get();
    }

    /** The cell's own switch, whatever its section does. */
    public static boolean itemSwitch(String section, String item) {
        Setting<Boolean> s = SWITCHES.get(section + "." + item);
        return s == null || s.stored();
    }

    /** The active preset's name. */
    public static String activePreset() {
        return PRESET.stored();
    }

    /** The settings, for the host to register. */
    public static Setting<?>[] all() {
        List<Setting<?>> out = new ArrayList<>(SWITCHES.values());
        out.add(PRESET);
        return out.toArray(new Setting<?>[0]);
    }

    /** Registers the switches and the preset with the settings host (again does nothing). */
    static void register() {
        for (Setting<?> s : all()) Settings.register(s);
    }

    /** The page's rows: the preset, then each section with its cells (the row keys the lang file names). */
    static List<SettingsEntry> entries() {
        List<SettingsEntry> out = new ArrayList<>();
        List<String> names = DashboardPresets.presetNames();
        names.add(DashboardPresets.CUSTOM);
        out.add(new SettingsEntry.Choice("layoutPreset", PRESET, names));
        for (StatPanel.Section s : StatPanel.sections(StatPanel.zeroSource(), 0, true)) {
            out.add(new SettingsEntry.Toggle("section." + s.id, SWITCHES.get(s.id)));
            for (StatPanel.Cell c : s.cells)
                out.add(new SettingsEntry.Toggle("cell." + s.id + "." + c.id, SWITCHES.get(s.id + "." + c.id)));
        }
        return out;
    }

    // ------------------------------------------------------------------ side effects

    private static boolean manual() {
        return !applying && !Setting.syncing();
    }

    /** A switch the player changed: the layout is now your Custom one. */
    private static void switchChanged() {
        if (!manual()) return;
        saveCustom();
        setPreset(DashboardPresets.CUSTOM);
    }

    private static void presetChanged(String name) {
        String left = previous;
        previous = name;
        if (!manual()) return;
        // Leaving Custom for a fixed preset: keep your current switches so "Custom" brings them back.
        if (!DashboardPresets.CUSTOM.equals(name) && DashboardPresets.CUSTOM.equals(left)) saveCustom();
        apply(name);
    }

    private static void setPreset(String name) {
        applying = true;
        try {
            PRESET.set(name);
            previous = name;
        } finally {
            applying = false;
        }
    }

    private static void saveCustom() {
        JsonObject custom = CompanionConfig.cat(CUSTOM_CAT);
        SWITCHES.forEach((key, s) -> custom.addProperty(key, s.stored()));
    }

    /** Writes the preset's switches ("Custom": the saved ones); the caller saves the file. */
    private static void apply(String name) {
        Map<String, Boolean> values = new LinkedHashMap<>();
        if (DashboardPresets.CUSTOM.equals(name)) {
            SWITCHES.forEach((key, s) -> values.put(key, CompanionConfig.getBool(CUSTOM_CAT, key, s.stored())));
        } else {
            Map<String, Set<String>> p = DashboardPresets.preset(name);
            if (p == null) return;
            for (StatPanel.Section s : StatPanel.sections(StatPanel.zeroSource(), 0, true)) {
                boolean on = p.containsKey(s.id);
                values.put(s.id, on);
                Set<String> cells = p.get(s.id);
                for (StatPanel.Cell c : s.cells)
                    values.put(s.id + "." + c.id, on && (cells == null || cells.contains(c.id)));
            }
        }
        applying = true;
        try {
            values.forEach((key, on) -> {
                Setting<Boolean> s = SWITCHES.get(key);
                if (s != null) s.set(on);
            });
        } finally {
            applying = false;
        }
    }

    private DashboardSettings() {}
}
