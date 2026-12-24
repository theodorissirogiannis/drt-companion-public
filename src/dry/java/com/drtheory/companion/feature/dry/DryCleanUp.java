package com.drtheory.companion.feature.dry;

import com.drtheory.companion.core.dry.DryModel;
import com.drtheory.companion.feature.capture.DryLive;
import com.drtheory.companion.ui.CleanUpTarget;

/**
 * The Dry tab's clean-up ({@link com.drtheory.companion.ui.CleanUpScreen}): the size of {@code dry.json} and the counters, "reset the rows
 * whose last drop is older than N days" and "reset everything". A reset starts the counts again from now (the history is not read again).
 */
public final class DryCleanUp implements CleanUpTarget {

    private final Runnable after;

    /** {@code after} runs once rows were reset (the tab reads its rows again). */
    public DryCleanUp(Runnable after) {
        this.after = after;
    }

    @Override
    public String title() {
        return "Clean up Dry";
    }

    @Override
    public String noun() {
        return "dry counters";
    }

    @Override
    public String keeps() {
        return "A reset starts the counts from now; the history is not read again. Other characters' counters are kept.";
    }

    @Override
    public Summary summary() {
        return DryLive.read(
                m -> new Summary(DryLive.sizeOnDisk(), m.markKeys().size(), m.oldest()), new Summary(0, 0, 0));
    }

    @Override
    public int deleteOlderThan(long cutoffMs) {
        int[] n = {0};
        DryLive.change(t -> n[0] = t.model().resetOlderThan(cutoffMs));
        after.run();
        return n[0];
    }

    @Override
    public int deleteAll() {
        int[] n = {0};
        DryLive.change(t -> {
            n[0] = t.model().markKeys().size();
            t.model().resetAll();
            t.forgetPending();
        });
        after.run();
        return n[0];
    }

    /** Resets one group of rows (the tab's "Reset" button). */
    static boolean reset(DryView.Section s) {
        return DryLive.change(t -> {
            DryModel m = t.model();
            m.reset(s.group(), DryView.keys(m, s));
            if (s == DryView.Section.DUNGEONS) t.forgetPending();
        });
    }
}
