package com.drtheory.companion.feature.capture;

import com.drtheory.companion.api.v0.SettingsEntry;
import com.drtheory.companion.core.config.CompanionConfig;
import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.core.io.Lang;
import com.drtheory.companion.platform.session.Session;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/**
 * The stats panel's rows on the Capture page (modular C4a): its switch, the layout preset and a switch for each section and
 * cell, over the same keys as before ({@code ui.hudEnabled}, the {@code hud_layout*} categories).
 */
final class StatsPanelRows {

    private static final StatPanel.Source ZERO = StatPanel.zeroSource();

    static List<SettingsEntry> entries() {
        List<SettingsEntry> out = new ArrayList<>();
        out.add(new SettingsEntry.Header("statsPanel"));
        out.add(new SettingsEntry.Custom(
                "hud", new Cell(() -> onOff(Session.hudEnabled()), up -> toggleSwitch(), null, null)));
        out.add(new SettingsEntry.Custom(
                "layoutPreset", new Cell(HudLayout::activePreset, StatsPanelRows::stepPreset, null, null)));
        // Only ids and labels are read here: the icons are null while the registries are not bound (register time).
        for (StatPanel.Section s : StatPanel.sections(ZERO, 0, true)) {
            out.add(new SettingsEntry.Custom(
                    "section." + s.id,
                    new Cell(
                            () -> onOff(HudLayout.sectionOn(s.id)),
                            up -> toggleSection(s.id),
                            () -> "§l" + s.title,
                            () -> "")));
            for (StatPanel.Cell c : s.cells)
                out.add(new SettingsEntry.Custom(
                        "cell." + s.id + "." + c.id,
                        new Cell(
                                () -> onOff(HudLayout.itemSwitch(s.id, c.id)),
                                up -> toggleCell(s.id, c.id),
                                () -> "   " + c.label,
                                () -> "")));
        }
        return out;
    }

    private static String onOff(boolean on) {
        return Lang.get(on ? "drtcompanion.menu.on" : "drtcompanion.menu.off");
    }

    private static void toggleSwitch() {
        Session.setHudEnabled(!Session.hudEnabled());
        CompanionConfig.update(Settings.HUD_ENABLED, Session.hudEnabled());
    }

    static void toggleSection(String id) {
        HudLayout.setSection(id, !HudLayout.sectionOn(id));
        HudLayout.saveCustom(StatPanel.sections(ZERO, 0, true));
    }

    static void toggleCell(String section, String id) {
        if (!HudLayout.sectionOn(section)) return;
        HudLayout.setItem(section, id, !HudLayout.itemSwitch(section, id));
        HudLayout.saveCustom(StatPanel.sections(ZERO, 0, true));
    }

    /** A click on the preset row: the next preset (the previous on the right half), "Custom" last. */
    static void stepPreset(boolean up) {
        List<String> names = HudLayout.presetNames();
        names.add(HudLayout.CUSTOM);
        int i = names.indexOf(HudLayout.activePreset());
        String next = names.get(Math.floorMod(i + (up ? -1 : 1), names.size()));
        HudLayout.applyPreset(next, StatPanel.sections(ZERO, 0, true));
    }

    private static final class Cell implements SettingsEntry.Custom.Cell {
        private final Supplier<String> value;
        private final Consumer<Boolean> click;
        private final @Nullable Supplier<String> label;
        private final @Nullable Supplier<String> desc;

        Cell(
                Supplier<String> value,
                Consumer<Boolean> click,
                @Nullable Supplier<String> label,
                @Nullable Supplier<String> desc) {
            this.value = value;
            this.click = click;
            this.label = label;
            this.desc = desc;
        }

        @Override
        public String value() {
            return value.get();
        }

        @Override
        public void click(boolean up, boolean shift) {
            click.accept(up);
        }

        @Override
        public @Nullable String label() {
            return label == null ? null : label.get();
        }

        @Override
        public @Nullable String desc() {
            return desc == null ? null : desc.get();
        }
    }

    private StatsPanelRows() {}
}
