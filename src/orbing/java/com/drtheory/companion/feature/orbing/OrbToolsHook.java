package com.drtheory.companion.feature.orbing;

import com.drtheory.companion.api.v0.ui.UiNode;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * The orbing panel's extension point for the maintainer orb tools (the {@code orbtools} module, which requires this one). The
 * module installs a {@link Tools} once at registration; until then, and in a jar without the module, there is no Sample page and
 * nothing here is reached. Orbing reads the tools only through this class and never names the module.
 */
public final class OrbToolsHook {

    /**
     * One bonus or roll line of an item: the type ({@code accuracy}), the shown value and the range of the lore's
     * {@code (lo-hi)}; NaN where the lore shows none. {@code part} is 0 or 1 for the low and high roll of a min-max line, -1 for a
     * single roll.
     */
    public record Entry(String type, double value, double lo, double hi, int part) {}

    /** The marked item's facts: the planner kind ({@code SWORD}), tier, rarity, level, mythic, the enchant level. */
    public record Item(String kind, int tier, String rarity, int level, boolean mythic, int enchant) {}

    /**
     * One orb used in a sample run: {@code orb} ({@code ALTERATION}, {@code REFORGE}, {@code DIVINITY}), the item, the Enchanter
     * minimum in force (percent; 0 for none and for Alteration), the run's id, the index {@code n} in the run (from 1) and the
     * lines before and after.
     */
    public record Sample(
            long t, String orb, Item item, int minPct, long session, int n, List<Entry> before, List<Entry> after) {}

    /** One item of the mark queue: the duplicate key and the shown name. */
    public record QueueItem(String dupe, String name) {}

    /** The sampler's state and controls that the Sample page reads and presses (orbs are addressed by index into {@link #orbs()}). */
    public interface Sampler {
        /** The labels of the orbs a sample can use, in order. */
        List<String> orbs();

        /** The enum name of orb {@code i} ({@code ALTERATION}), the key of the sample file's rows. */
        String orbName(int i);

        /** The chosen orb's index. */
        int orb();

        void setOrb(int i);

        boolean running();

        int held();

        List<QueueItem> queue();

        boolean queueOn();

        int queueIndex();

        int queueTotal();

        int done();

        int total();

        String countText();

        void setCountText(String t);

        String countTextFor(String dupe);

        void setCountFor(String dupe, String t);

        void start();

        void stop();

        /** The marked item, or null for none. */
        @Nullable
        Item markedItem();
    }

    /** The module's side. */
    public interface Tools {
        /** The Sample page's body (below the shared header): orb choice, count, start / stop, progress and the summary. */
        List<UiNode> page();

        /** A button of the page, by its key; false for a key the page does not have. */
        boolean press(String key);

        /** Records one result (called on the client thread; the module writes it off it). */
        void record(Sample sample);
    }

    private static volatile @Nullable Tools tools;

    private static final Sampler SAMPLER = new Sampler() {
        private final OrbSample.Orb[] orbs = OrbSample.Orb.values();

        @Override
        public List<String> orbs() {
            return java.util.Arrays.stream(orbs).map(o -> o.label).toList();
        }

        @Override
        public String orbName(int i) {
            return orbs[i].name();
        }

        @Override
        public int orb() {
            return OrbSample.orb().ordinal();
        }

        @Override
        public void setOrb(int i) {
            OrbSample.setOrb(orbs[i]);
        }

        @Override
        public boolean running() {
            return OrbSample.running();
        }

        @Override
        public int held() {
            return OrbSample.held();
        }

        @Override
        public List<QueueItem> queue() {
            return OrbSample.queue().stream()
                    .map(e -> new QueueItem(e.dupe(), e.name()))
                    .toList();
        }

        @Override
        public boolean queueOn() {
            return OrbSample.queueOn();
        }

        @Override
        public int queueIndex() {
            return OrbSample.queueIndex();
        }

        @Override
        public int queueTotal() {
            return OrbSample.queueTotal();
        }

        @Override
        public int done() {
            return OrbSample.done();
        }

        @Override
        public int total() {
            return OrbSample.total();
        }

        @Override
        public String countText() {
            return OrbSample.countText();
        }

        @Override
        public void setCountText(String t) {
            OrbSample.setCountText(t);
        }

        @Override
        public String countTextFor(String dupe) {
            return OrbSample.countTextFor(dupe);
        }

        @Override
        public void setCountFor(String dupe, String t) {
            OrbSample.setCountFor(dupe, t);
        }

        @Override
        public void start() {
            OrbSample.start();
        }

        @Override
        public void stop() {
            OrbSample.stop();
        }

        @Override
        public @Nullable Item markedItem() {
            return OrbSample.markedItem();
        }
    };

    private OrbToolsHook() {}

    /** The sampler the Sample page reads and presses. */
    public static Sampler sampler() {
        return SAMPLER;
    }

    /** Installs the tools (the {@code orbtools} module); {@code null} removes them (tests). */
    public static void install(@Nullable Tools t) {
        tools = t;
    }

    /** Whether the module is in the jar and registered. */
    public static boolean installed() {
        return tools != null;
    }

    static List<UiNode> page() {
        Tools t = tools;
        return t == null ? List.of() : t.page();
    }

    static boolean press(String key) {
        Tools t = tools;
        return t != null && t.press(key);
    }

    static void record(Sample s) {
        Tools t = tools;
        if (t != null) t.record(s);
    }
}
