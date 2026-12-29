package com.drtheory.companion.app;

import com.drtheory.companion.app.host.ModuleStates;
import com.drtheory.companion.core.diag.debug.DebugPrune;
import com.drtheory.companion.core.io.DataDirs;
import com.drtheory.companion.core.io.DataLayout;
import com.drtheory.companion.core.io.Failures;
import com.drtheory.companion.platform.session.RunRecorder;
import com.drtheory.companion.platform.session.Session;
import java.nio.file.Path;

/** The session's switches that reach into features: capture on / off, the HUD switch, the disk-full stop, startup. */
public final class SessionControl {

    /** Startup: the host and the session's writers (the run recorder opens its folder once the modules are registered, {@link #initRun}). */
    static void init() {
        Session.init();
        DebugPrune.pruneOnLaunch(Session.baseDir());
    }

    /** Once the modules are registered: the run recorder (the run module, when it is there) opens the run folder. */
    static void initRun() {
        RunRecorder.init(DataDirs.of(DataLayout.CAPTURE));
    }

    /**
     * The disk is full ({@link Failures#onDiskFull}, once): capture stops and an error issue says so, with a button that resumes it
     * (a toast announces it once; toasts can be switched off).
     */
    public static void pauseForDiskFull(Path file) {
        Session.setCapturing(false);
        ModuleStates.health().raise(CoreIssues.diskFull(file, SessionControl::resumeCapture));
    }

    /** The player resumes capture after a full disk: the writers try again, and the issue closes. */
    static void resumeCapture() {
        Session.setCapturing(true);
        Failures.resume();
        ModuleStates.health().clear(CoreIssues.DISK_FULL);
    }

    /** The run module (Capture) was switched: a capture the disk had stopped starts again; switched off, what is open is flushed. */
    public static void saveSwitched(boolean on) {
        Session.setCapturing(true);
        if (on) Failures.resume();
        Session.chat("Save runs to disk: " + (on ? "§aON" : "§cOFF"));
        if (!on) Session.flushAll();
    }

    public static void toggleHud() {
        Session.setHudEnabled(!Session.hudEnabled());
    }

    private SessionControl() {}
}
