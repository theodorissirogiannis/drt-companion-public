package com.drtheory.companion.core.io.migrate;

import java.util.List;

/**
 * The ordered registry of the 3.2.0 steps. Later batches add theirs here (the modules map, the data layout, the setting
 * keys, row versions). From 3.2.1 the list and the framework are removed.
 */
public final class Migrations {

    private Migrations() {}

    private static final List<MigrationStep> STEPS = List.of(
            new ModulesMapStep(),
            new DataLayoutStep(),
            new ChatFolderStep(),
            new SettingsSectionStep(),
            SettingsSectionStep.hud(),
            SettingsSectionStep.modules(),
            new NotificationsStep(),
            new HudFoldStep(),
            new CaptureRenameStep(),
            new QolFoldStep(),
            new SlotGlowStep(),
            new CaptureRequiredStep());

    /** The steps in the order they run. */
    public static List<MigrationStep> all() {
        return STEPS;
    }
}
