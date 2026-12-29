package com.drtheory.companion.feature.droprates;

import com.drtheory.companion.platform.session.Session;
import org.jspecify.annotations.Nullable;

/** The sampler's state in the game: the run, the page last read this tick and the line the panel shows under the button. */
final class DropratesModule {

    private static final RollLog LOG = RollLog.live(Session::chat);
    private static final Sampler SAMPLER = new Sampler(new GameEnv(), LOG);

    private static @Nullable Snapshot snapshot;
    private static @Nullable Page page;
    private static String status = "";

    private DropratesModule() {}

    /** One client tick: reads the page once, feeds the run. */
    static void tick() {
        snapshot = GameEnv.read();
        page = Page.detect(snapshot);
        SAMPLER.tick(snapshot);
        if (SAMPLER.running()) status = "";
    }

    /** A disconnect: ends a run that is still going. */
    static void reset() {
        SAMPLER.stop();
        snapshot = null;
        page = null;
        status = "";
    }

    /** Start or Stop. */
    static void toggle() {
        if (SAMPLER.running()) {
            SAMPLER.stop();
            status = "";
            return;
        }
        String problem = SAMPLER.start(snapshot, DropratesSettings.config());
        status = problem == null ? "" : problem;
    }

    /** What the panel shows, or null when the open screen is not a Beta Vendor category page. */
    static DropratesPanel.@Nullable View view() {
        Page p = page;
        if (p == null) return null;
        return new DropratesPanel.View(
                p, SAMPLER.running(), SAMPLER.stats(), SAMPLER.cap(), status, SAMPLER.stopReason());
    }
}
