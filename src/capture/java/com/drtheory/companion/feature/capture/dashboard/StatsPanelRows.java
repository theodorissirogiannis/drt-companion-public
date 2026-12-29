package com.drtheory.companion.feature.capture.dashboard;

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
 * The stats panel's rows on the Capture page (modular C4a): its switch ({@code ui.hudEnabled}), then the layout preset and a
 * switch for each section and cell ({@link DashboardSettings}).
 */
public final class StatsPanelRows {

    public static List<SettingsEntry> entries() {
        List<SettingsEntry> out = new ArrayList<>();
        out.add(new SettingsEntry.Header("statsPanel"));
        out.add(new SettingsEntry.Custom(
                "hud", new Cell(() -> onOff(Session.hudEnabled()), up -> toggleSwitch(), null, null)));
        out.addAll(DashboardSettings.entries());
        return out;
    }

    private static String onOff(boolean on) {
        return Lang.get(on ? "drtcompanion.menu.on" : "drtcompanion.menu.off");
    }

    private static void toggleSwitch() {
        Session.setHudEnabled(!Session.hudEnabled());
        CompanionConfig.update(Settings.HUD_ENABLED, Session.hudEnabled());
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
