package com.drtheory.companion.app;

import com.drtheory.companion.core.io.Failures;
import com.drtheory.companion.feature.debug.DebugPrune;
import com.drtheory.companion.feature.run.RunTracker;
import com.drtheory.companion.feature.run.TelemetryHud;
import com.drtheory.companion.platform.session.Session;
import java.nio.file.Path;
import net.minecraft.client.Minecraft;

/** The session's switches that reach into features: capture on / off, the HUD switch, the disk-full stop, startup. */
public final class SessionControl {

    /** Startup: the host, the session's writers, then the run tracker's folder. */
    static void init() {
        Session.init();
        RunTracker.init(Session.baseDir());
        DebugPrune.pruneOnLaunch(Session.baseDir());
    }

    /** The disk is full ({@link Failures#onDiskFull}, once): capture stops and the player is told, as a toast and in chat (toasts can be switched off). */
    public static void pauseForDiskFull(Path file) {
        Session.setCapturing(false);
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) return;
        mc.execute(() -> {
            TelemetryHud.toast("§c§lDisk full: capture paused", null, 0xFFEF4444);
            Session.chat("§cThe disk is full (" + file.getFileName()
                    + "): capture is paused. Free some space, then switch capture on.");
        });
    }

    public static void toggleCapture() {
        Session.setCapturing(!Session.capturing());
        if (Session.capturing()) Failures.resume();
        Session.chat("Capture: " + (Session.capturing() ? "§aON" : "§cOFF"));
        if (!Session.capturing()) Session.flushAll();
    }

    public static void toggleHud() {
        Session.setHudEnabled(!Session.hudEnabled());
    }

    private SessionControl() {}
}
