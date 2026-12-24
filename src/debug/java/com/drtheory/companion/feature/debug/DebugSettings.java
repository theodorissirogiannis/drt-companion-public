package com.drtheory.companion.feature.debug;

import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.api.v0.SettingsEntry;
import com.drtheory.companion.api.v0.SettingsPage;
import com.drtheory.companion.core.config.CompanionConfig;
import com.drtheory.companion.core.config.Setting;
import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.core.diag.debug.DebugPrune;
import com.drtheory.companion.core.io.Lang;
import com.drtheory.companion.platform.debug.DebugDisk;
import com.drtheory.companion.platform.debug.DebugStreams;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The debug module's settings: section {@code debug} of drtcompanion.json (the upgrade step {@code drtcompanion:core/settings-modules} copies the 3.1.x values). */
public final class DebugSettings {

    /** Radius (blocks) for debug entity logging. */
    public static final Setting<Integer> DEBUG_RADIUS = Setting.integer("debug", "debugRadius", 48, 8, 256);

    /** The module's settings, for the host to register. */
    public static Setting<?>[] all() {
        return new Setting<?>[] {DEBUG_RADIUS};
    }

    /** The Debug tab: its switch, the capture streams with the entity radius, and how long the sessions are kept. */
    static SettingsPage page() {
        List<SettingsEntry> e = new ArrayList<>();
        e.add(new SettingsEntry.Header("streams"));
        for (DebugStreams.Stream st : DebugStreams.Stream.values())
            e.add(new SettingsEntry.Toggle("stream." + st.name().toLowerCase(Locale.ROOT), st.setting()));
        e.add(new SettingsEntry.Stepper("debugRadius", DEBUG_RADIUS, 8, 256, 8, " blocks"));
        e.add(new SettingsEntry.Header("retention"));
        e.add(new SettingsEntry.Toggle("debugPruneAuto", Settings.DEBUG_PRUNE_AUTO));
        e.add(new SettingsEntry.Custom("debugKeepDays", new KeepDays()));
        e.add(new SettingsEntry.Custom("debugMaxMb", new SizeCap()));
        e.add(new SettingsEntry.Toggle("compressLogs", Settings.COMPRESS_LOGS));
        e.add(new SettingsEntry.Custom("debugPruneNow", new PruneNow()));
        return SettingsPage.tab(DebugDrtModule.ID, DebugDrtModule.ID, Settings.MODULE_DEBUG, "modules", 40, e);
    }

    /** The session age: click +1 day (right half; Shift 7), the other half -1. */
    private static final class KeepDays implements SettingsEntry.Custom.Cell {
        @Override
        public String value() {
            return Settings.DEBUG_KEEP_DAYS.get() + " days";
        }

        @Override
        public void click(boolean up, boolean shift) {
            int step = shift ? 7 : 1;
            CompanionConfig.update(Settings.DEBUG_KEEP_DAYS, Settings.DEBUG_KEEP_DAYS.get() + (up ? step : -step));
            DebugDisk.measure();
        }
    }

    /** The size cap: click +256 MB (Shift 1 GB), the other half -256 MB; 0 = no cap. */
    private static final class SizeCap implements SettingsEntry.Custom.Cell {
        @Override
        public String value() {
            int mb = Settings.DEBUG_MAX_MB.get();
            return mb == 0 ? Lang.get("drtcompanion.menu.noCap") : DebugPrune.human(mb * (1L << 20));
        }

        @Override
        public void click(boolean up, boolean shift) {
            int step = shift ? 1024 : 256;
            CompanionConfig.update(Settings.DEBUG_MAX_MB, Settings.DEBUG_MAX_MB.get() + (up ? step : -step));
        }
    }

    /** The "delete the sessions older than N days" button: the first click arms it, the second within 4 s deletes. */
    private static final class PruneNow implements SettingsEntry.Custom.Cell {
        @Override
        public String value() {
            if (DebugDisk.pruning()) return Lang.get("drtcompanion.menu.deleting");
            if (DebugDisk.pruneArmed(System.currentTimeMillis())) return Lang.get("drtcompanion.menu.confirm");
            return Lang.get("drtcompanion.menu.delete") + DebugDisk.pruneWhat();
        }

        @Override
        public void click(boolean up, boolean shift) {
            if (DebugDisk.pruneClick(System.currentTimeMillis())) DebugDisk.pruneNow();
        }
    }

    /** Registers the settings and the page with the host. */
    public static void register(ModuleContext ctx) {
        ctx.settings().register(all());
        ctx.settings().page(page());
    }

    private DebugSettings() {}
}
