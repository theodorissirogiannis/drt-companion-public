package com.drtheory.companion.core.stats;

import java.util.Map;
import java.util.TreeMap;

/** One character's own counts per table row ({@link StatsKey} name), and whether the recorded history was read into them ({@code seeded}). */
public final class StatsModel {

    /** The counts of one row: tries, hits, and hits on a kill with an Item Find line (tables T1, T2, T5, T9 only). */
    public static final class Counts {
        private long trials;
        private long hits;
        private long ifHits;
        private double weight;

        public long trials() {
            return trials;
        }

        public long hits() {
            return hits;
        }

        public long ifHits() {
            return ifHits;
        }

        /**
         * The sum of the weights of the trials: 1 for a plain trial, 1 + Find/100 for a trial a Find rerolls (the Find in effect when it was
         * counted), doubled for an elite. 0 on a row that has no weights yet (read {@link #expectedTrials()}).
         */
        public double weight() {
            return weight;
        }

        /** The trials the expectation uses: the weight, or the plain trials when no weight was kept. */
        public double expectedTrials() {
            return weight > 0 ? weight : trials;
        }

        void weight(double v) {
            weight = Math.max(0, v);
        }

        void addWeight(double dv) {
            weight(weight + dv);
        }

        /** Takes the trials and their weight of the row this one shares them with. */
        void shareTrialsOf(Counts parent) {
            trials(parent == null ? 0 : parent.trials);
            weight(parent == null ? 0 : parent.weight);
        }

        void trials(long v) {
            trials = Math.max(0, v);
        }

        void hits(long v) {
            hits = Math.max(0, v);
        }

        void ifHits(long v) {
            ifHits = Math.max(0, v);
        }

        void add(long dTrials, long dHits, long dIfHits) {
            trials(trials + dTrials);
            hits(hits + dHits);
            ifHits(ifHits + dIfHits);
        }

        public boolean isEmpty() {
            return trials == 0 && hits == 0 && ifHits == 0;
        }
    }

    private final Map<String, Counts> rows = new TreeMap<>();
    private boolean seeded;
    private boolean repairedLoot;

    /** The rows by name; live, so the tally changes them. */
    public Map<String, Counts> rows() {
        return rows;
    }

    /** The counts of a row, made when missing. */
    public Counts counts(String key) {
        return rows.computeIfAbsent(key, k -> new Counts());
    }

    /** The counts of a row, or null when it was never counted. */
    public Counts find(String key) {
        return rows.get(key);
    }

    public boolean seeded() {
        return seeded;
    }

    public void seeded(boolean v) {
        seeded = v;
    }

    public boolean repairedLoot() {
        return repairedLoot;
    }

    public void repairedLoot(boolean value) {
        repairedLoot = value;
    }

    /** Backfill affected rows from recorded activity without adding overlapping live counts twice. */
    public void repairLootFrom(StatsModel replay) {
        for (var entry : replay.rows().entrySet()) {
            String key = entry.getKey();
            Map<String, String> fields = StatsKey.fields(key);
            String kind = fields.get("kind");
            boolean repair = switch (StatsKey.table(key)) {
                case "T7" -> "gem_pile".equals(kind);
                case "T11" -> "transcendence".equals(kind) || "boss_mythic".equals(kind);
                case "T4" -> "spawn".equals(kind) || "outcome".equals(kind);
                case "T6", "T8", "T9", "T12", "T13", "T14" -> true;
                default -> false;
            };
            if (!repair) continue;
            Counts previous = counts(key);
            Counts recorded = entry.getValue();
            boolean covered = recorded.trials() > 0 && recorded.trials() >= previous.trials();
            if (covered) {
                if (recorded.trials() > previous.trials()) previous.shareTrialsOf(recorded);
                previous.hits(recorded.hits());
                previous.ifHits(recorded.ifHits());
            } else {
                previous.hits(Math.max(previous.hits(), recorded.hits()));
                previous.ifHits(Math.max(previous.ifHits(), recorded.ifHits()));
            }
        }
        repairOutcomeGroup(replay, "T4", "rift");
        repairOutcomeGroup(replay, "T16", "merchant");
        repairedLoot = true;
    }

    /** Use one complete outcome set, since combining independently estimated rows can inflate the total. */
    private void repairOutcomeGroup(StatsModel replay, String table, String kind) {
        String parent = StatsKey.of(table, "kind", kind);
        Counts recorded = replay.find(parent);
        Counts previous = find(parent);
        if (recorded == null || previous != null && previous.trials() > recorded.trials()) return;
        rows.keySet()
                .removeIf(key -> StatsKey.table(key).equals(table)
                        && kind.equals(StatsKey.fields(key).get("kind")));
        replay.rows().forEach((key, value) -> {
            if (StatsKey.table(key).equals(table)
                    && kind.equals(StatsKey.fields(key).get("kind")))
                put(key, value.trials(), value.hits(), value.ifHits(), value.weight());
        });
    }

    /** Forgets every count and marks the model as not counted from the history yet (the next recount fills it again). */
    public void clear() {
        rows.clear();
        seeded = false;
        repairedLoot = false;
    }

    /** Removes legacy Find weights from the pre-transition wipe, preserving trials, hits and the elite multiplier. */
    public void removeFindWeights() {
        for (Map.Entry<String, Counts> entry : rows.entrySet()) {
            String key = entry.getKey();
            String table = StatsKey.table(key);
            Counts counts = entry.getValue();
            Map<String, String> fields = StatsKey.fields(key);
            double weight = counts.trials();
            if ((table.equals("T1") || table.equals("T9")) && "true".equals(fields.get("elite"))) weight *= 2;
            if (table.equals("T3") && "rolls_per_slime".equals(fields.get("kind"))) weight = counts.hits();
            counts.weight(weight);
        }
    }

    /** Sets a row's counts (loading). */
    void put(String key, long trials, long hits, long ifHits) {
        put(key, trials, hits, ifHits, 0);
    }

    void put(String key, long trials, long hits, long ifHits, double weight) {
        Counts c = counts(key);
        c.weight(weight);
        c.trials(trials);
        c.hits(hits);
        c.ifHits(ifHits);
    }
}
