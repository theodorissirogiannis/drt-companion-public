package com.drtheory.companion.platform.session;

import java.io.File;
import org.jspecify.annotations.Nullable;

/**
 * The run recorder as the session sees it: the active run's id, resuming the run that was open when the game died, saving
 * the open run and counting into it. The run module installs it while it registers; it stays installed whether the module
 * is switched on or off. With no recorder (a build without the run module) there is no active run, a count goes nowhere and
 * nothing is saved.
 */
public final class RunRecorder {

    /** What the run module provides. */
    public interface Recorder {
        /** Opens the run folder's files and finds the run left open by an unclean exit. */
        void init(File baseDir);

        /** The id of the active run, or null. */
        @Nullable
        String id();

        /** The run that was pending after a restart resumes (a new world was joined). */
        void resumePending();

        /** Writes the open run's summary ({@code run_current.json}). */
        void saveCurrent();

        /** Adds {@code n} to the open run's counter. */
        void count(String category, String key, long n);
    }

    private static final Recorder NONE = new Recorder() {
        @Override
        public void init(File baseDir) {}

        @Override
        public @Nullable String id() {
            return null;
        }

        @Override
        public void resumePending() {}

        @Override
        public void saveCurrent() {}

        @Override
        public void count(String category, String key, long n) {}
    };

    private static volatile Recorder recorder = NONE;

    private RunRecorder() {}

    /** Installs the recorder (the run module's registration). */
    public static void install(Recorder r) {
        recorder = r;
    }

    /** Forgets the recorder (tests). */
    public static void clear() {
        recorder = NONE;
    }

    /** See {@link Recorder#init}. */
    public static void init(File baseDir) {
        recorder.init(baseDir);
    }

    /** See {@link Recorder#id}. */
    public static @Nullable String id() {
        return recorder.id();
    }

    /** See {@link Recorder#resumePending}. */
    public static void resumePending() {
        recorder.resumePending();
    }

    /** See {@link Recorder#saveCurrent}. */
    public static void saveCurrent() {
        recorder.saveCurrent();
    }

    /** See {@link Recorder#count}. */
    public static void count(String category, String key, long n) {
        recorder.count(category, key, n);
    }
}
