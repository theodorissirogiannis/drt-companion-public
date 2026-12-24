package com.drtheory.companion.app;

import com.drtheory.companion.api.v0.fact.NoticePosted.Tone;
import com.drtheory.companion.core.config.ModInfo;
import com.drtheory.companion.core.diag.CrashSection;
import com.drtheory.companion.core.io.migrate.MigrationGate;
import com.drtheory.companion.core.io.migrate.Migrations;
import java.io.File;
import java.time.LocalDateTime;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.gui.screens.TitleScreen;

/** Starts the one-time 3.2.0 upgrade before anything reads the data, and confirms it after a clean launch. */
final class UpgradeWiring {

    private UpgradeWiring() {}

    /** Runs the unseen steps now; the marker and the notice follow the title screen and the clean stop. */
    static void run(File dataDir, File configFile) {
        MigrationGate gate = new MigrationGate(
                dataDir, configFile, Migrations.all(), MigrationGate.diskProbe(), LocalDateTime::now, ModInfo.LOGGER);
        gate.start();
        String state = String.valueOf(gate.state());
        CrashSection.add("DRT Companion upgrade", () -> state);
        String notice = gate.notice();
        if (notice != null) ModInfo.LOGGER.warn(notice);
        boolean[] shown = {false};
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (!(screen instanceof TitleScreen)) return;
            gate.onTitleScreen();
            if (notice != null && !shown[0]) {
                shown[0] = true;
                try {
                    GuardNotice.post(notice, Tone.WARN);
                } catch (RuntimeException | LinkageError e) {
                    // the log line above remains
                }
            }
        });
        ClientLifecycleEvents.CLIENT_STOPPING.register(c -> gate.onCleanStop());
    }
}
