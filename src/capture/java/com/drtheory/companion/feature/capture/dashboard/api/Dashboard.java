package com.drtheory.companion.feature.capture.dashboard.api;

import com.drtheory.companion.api.v0.SettingsEntry;
import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.api.v0.ui.UiContribution;
import com.drtheory.companion.core.config.Setting;
import com.drtheory.companion.feature.capture.dashboard.DashboardSettings;
import com.drtheory.companion.feature.capture.dashboard.RunHudView;
import com.drtheory.companion.feature.capture.dashboard.StatPanel;
import com.drtheory.companion.feature.capture.dashboard.StatsPanelRows;
import com.drtheory.companion.feature.capture.dashboard.TelemetryHud;
import com.drtheory.companion.platform.hudtext.RunHud;
import java.util.List;
import java.util.Set;

/** The run dashboard as the rest of capture sees it: its HUD, its settings and a finished run's panel. */
public final class Dashboard {

    private Dashboard() {}

    /** The stats panel's HUD contribution. */
    public static UiContribution contribution() {
        return TelemetryHud.contribution();
    }

    /** The {@link RunHud} service over the run state. */
    public static RunHud runHud() {
        return new RunHudView();
    }

    /** The dashboard's section, cell and preset settings. */
    public static Setting<?>[] settings() {
        return DashboardSettings.all();
    }

    /** The dashboard's rows on the run settings page. */
    public static List<SettingsEntry> pageRows() {
        return StatsPanelRows.entries();
    }

    /** Draws a run's panel at {@code x}, {@code y} in width {@code w}; returns the height used. */
    public static int drawRun(Painter p, PanelSource source, long durationMs, int x, int y, int w) {
        return StatPanel.draw(p, StatPanel.sections(source, durationMs), x, y, w, true, false);
    }

    /** The language keys the panel's sections and cells use. */
    public static Set<String> langKeys() {
        return StatPanel.langKeys();
    }
}
