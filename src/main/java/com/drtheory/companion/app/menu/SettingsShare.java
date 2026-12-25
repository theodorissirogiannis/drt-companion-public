package com.drtheory.companion.app.menu;

import com.drtheory.companion.api.v0.SettingsEntry;
import com.drtheory.companion.core.config.CompanionConfig;
import com.drtheory.companion.core.io.Lang;
import com.drtheory.companion.platform.FilePicker;
import com.mojang.blaze3d.Blaze3D;
import java.io.File;
import java.nio.file.Path;
import java.time.LocalDate;
import net.fabricmc.loader.api.FabricLoader;
import org.jspecify.annotations.Nullable;

/**
 * The Modules tab's "Share settings" rows. Export writes {@code config/drtcompanion-settings-<date>.json} and opens the folder;
 * Import asks for a file with the system's dialog (or, when there is none, reads {@code config/drtcompanion-settings-import.json}),
 * keeping the settings it replaces as {@code drtcompanion.json.before-import}; Restore previous puts that copy back. Each row shows
 * what its last click did.
 */
final class SettingsShare {

    /** The file Import reads when the system has no file dialog. */
    static final String DROP_IN = "drtcompanion-settings-import.json";

    private static String exported = "";
    private static String imported = "";
    private static String restored = "";

    private SettingsShare() {}

    private static Path dir() {
        return FabricLoader.getInstance().getConfigDir();
    }

    static SettingsEntry.Custom exportRow() {
        return new SettingsEntry.Custom("exportSettings", new SettingsEntry.Custom.Cell() {
            @Override
            public String value() {
                return exported.isEmpty() ? Lang.get("drtcompanion.settings.modules.exportSettings.go") : exported;
            }

            @Override
            public void click(boolean up, boolean shift) {
                File out = CompanionConfig.exportTo(dir().toFile(), LocalDate.now());
                exported = out == null ? Lang.get("drtcompanion.settings.modules.share.failed") : out.getName();
                Blaze3D.openPath(dir());
            }
        });
    }

    static SettingsEntry.Custom importRow() {
        return new SettingsEntry.Custom("importSettings", new SettingsEntry.Custom.Cell() {
            @Override
            public String value() {
                if (FilePicker.busy()) return Lang.get("drtcompanion.settings.modules.importSettings.picking");
                return imported.isEmpty() ? Lang.get("drtcompanion.settings.modules.importSettings.go") : imported;
            }

            @Override
            public void click(boolean up, boolean shift) {
                FilePicker.openJson(
                        dir(),
                        Lang.get("drtcompanion.settings.modules.importSettings.filter"),
                        SettingsShare::importFile,
                        SettingsShare::noDialog);
            }
        });
    }

    static SettingsEntry.Custom restoreRow() {
        return new SettingsEntry.Custom("restoreSettings", new SettingsEntry.Custom.Cell() {
            @Override
            public String value() {
                if (!restored.isEmpty()) return restored;
                return CompanionConfig.canRestore()
                        ? Lang.get("drtcompanion.settings.modules.restoreSettings.go")
                        : Lang.get("drtcompanion.settings.modules.restoreSettings.none");
            }

            @Override
            public void click(boolean up, boolean shift) {
                if (!CompanionConfig.canRestore()) return;
                restored =
                        said(CompanionConfig.restoreBeforeImport(), "drtcompanion.settings.modules.restoreSettings.ok");
                imported = "";
            }
        });
    }

    private static void importFile(@Nullable Path file) {
        if (file == null) return; // cancelled
        imported = said(CompanionConfig.importFrom(file.toFile()), "drtcompanion.settings.modules.importSettings.ok");
        restored = "";
    }

    /** No system dialog: read the drop-in file, or say where to put it. */
    private static void noDialog() {
        File dropIn = dir().resolve(DROP_IN).toFile();
        if (dropIn.isFile()) importFile(dropIn.toPath());
        else {
            imported = Lang.get("drtcompanion.settings.modules.importSettings.dropIn", DROP_IN);
            Blaze3D.openPath(dir());
        }
    }

    private static String said(CompanionConfig.Transfer r, String doneKey) {
        return switch (r) {
            case DONE -> Lang.get(doneKey);
            case NOT_SETTINGS -> Lang.get("drtcompanion.settings.modules.share.notSettings");
            case NEWER -> Lang.get("drtcompanion.settings.modules.share.newer");
            case MISSING -> Lang.get("drtcompanion.settings.modules.share.missing");
            case FAILED -> Lang.get("drtcompanion.settings.modules.share.failed");
        };
    }
}
