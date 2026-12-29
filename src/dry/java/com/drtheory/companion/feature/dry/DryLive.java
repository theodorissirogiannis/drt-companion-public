package com.drtheory.companion.feature.dry;

import com.drtheory.companion.api.v0.ServiceRef;
import com.drtheory.companion.core.domain.Shard;
import com.drtheory.companion.core.domain.stats.LootFacts;
import com.drtheory.companion.core.dry.DryFacts;
import com.drtheory.companion.core.dry.DryModel;
import com.drtheory.companion.core.dry.DryStore;
import com.drtheory.companion.core.dry.DryTally;
import com.drtheory.companion.core.io.DataDirs;
import com.drtheory.companion.core.io.DataLayout;
import com.drtheory.companion.platform.run.PastActivity;
import com.drtheory.companion.platform.session.PlayerState;
import com.drtheory.companion.platform.session.SharedDry;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

/**
 * The Dry tab's live counters: kills, drops, named-elite kills and completed dungeon runs, fed from the same events the run tracker uses
 * (capture announces them as {@link DryFacts}) and written to
 * {@code dry.json} per character ({@link DryStore}). The rules are {@link DryTally}'s; the history is read once into a new character's
 * counters ({@link DrySeed}) on a background thread while the live events wait in a queue, and replayed on top when it is done.
 *
 * <p>Events and the tick run on the client thread; the menu reads and the clean-up window resets from other threads, so every access to the
 * model goes through this class's lock.
 */
public final class DryLive {

    private static final long SAVE_EVERY_MS = 10_000L;

    private static final Object LOCK = new Object();
    private static Map<String, DryModel> all;
    private static String character;
    private static DryTally tally;
    private static boolean dirty;
    private static long savedAt;
    /** The history is being read for this character. */
    private static boolean seeding;

    private static final java.util.Set<String> BIN_PENDING = new java.util.HashSet<>();

    private static final Map<String, List<Consumer<DryTally>>> SEEDS = new TreeMap<>();
    private static volatile ServiceRef<PastActivity> past;

    // ------------------------------------------------------------------ live events (client thread)

    private static final DryEvents EVENTS = new DryEvents();

    /** A kill of yours was announced. */
    static void onKill(DryFacts.Kill k) {
        boolean event = EVENTS.event(k.name(), k.x(), k.z(), k.t());
        apply(t -> t.kill(k.dim(), k.tier(), event));
    }

    /** A named elite was killed (once per kill; capture has deduplicated the lines that tell it). */
    static void onEliteKill(DryFacts.EliteKill k) {
        apply(t -> t.killElite(k.elite()));
    }

    /** A gear item reached your inventory (a drop, if its origin says a mob made it for you). */
    static void onGear(DryFacts.GearDrop g) {
        Consumer<DryTally> effects = DrySeed.dropEffects(g, g.t());
        if (effects != null) apply(effects);
    }

    /** A dungeon run was completed; {@code mythic} when a mythic gear piece is among its rewards. */
    static void onDungeon(DryFacts.DungeonDone d) {
        apply(t -> t.dungeonCompleted(d.dungeon(), d.mythic(), d.t()));
    }

    static void onLoot(LootFacts fact) {
        apply(t -> t.loot(fact));
    }

    static void binChanged() {
        if (!DrySettings.DRY_TRACKER.get()) return;
        synchronized (LOCK) {
            if (resolve()) BIN_PENDING.add(character);
        }
    }

    /** Where the history comes from (capture's service); set when the module registers. */
    static void past(ServiceRef<PastActivity> ref) {
        past = ref;
    }

    private static void apply(Consumer<DryTally> change) {
        if (!DrySettings.DRY_TRACKER.get()) return;
        synchronized (LOCK) {
            if (!resolve()) return;
            if (seeding) {
                SEEDS.get(character).add(change);
                return;
            }
            change.accept(tally);
            dirty = true;
        }
    }

    // ------------------------------------------------------------------ the character and the history

    /** Finds the current character's counters (loading the file and starting the history read the first time); false when there is none. */
    private static boolean resolve() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc == null ? null : mc.player;
        File dir = DataDirs.of(DataLayout.DRY);
        if (p == null || dir == null) return false;
        String key = PlayerState.characterKey(p.getUUID());
        if (key.equals(character) && tally != null) {
            if (!seeding && BIN_PENDING.remove(key)) {
                tally.model().dungeonBinSeeded(false);
                startSeed(p.getName().getString(), PlayerState.shardKind() == Shard.Kind.TEST, tally.model());
            }
            return true;
        }
        flushLocked();
        if (all == null) all = new TreeMap<>(DryStore.read(dir));
        character = key;
        DryModel m = all.computeIfAbsent(character, k -> new DryModel());
        tally = new DryTally(m);
        seeding = SEEDS.containsKey(key);
        if (!seeding && BIN_PENDING.remove(key)) m.dungeonBinSeeded(false);
        if (!seeding
                && (m.seededAt() == 0
                        || m.rules() < DryModel.RULES
                        || m.lootSeededAt() == 0
                        || !m.professionSeeded()
                        || !m.dungeonBinSeeded())) {
            if (m.seededAt() != 0) backUp(dir);
            startSeed(p.getName().getString(), PlayerState.shardKind() == Shard.Kind.TEST, m);
        }
        return true;
    }

    /** Keeps the file the older rules wrote as {@code dry.json.bak} (the first copy stays) before the history is read again. */
    private static void backUp(File dir) {
        File from = new File(dir, DryStore.FILE), to = new File(dir, DryStore.FILE + ".bak");
        if (!from.isFile() || to.exists()) return;
        try {
            java.nio.file.Files.copy(from.toPath(), to.toPath());
        } catch (java.io.IOException e) {
            // no backup: the file is rewritten anyway, its counters were the wrong ones
        }
    }

    private static void startSeed(String player, boolean testShard, DryModel current) {
        seeding = true;
        String key = character;
        List<Consumer<DryTally>> queue = new ArrayList<>();
        SEEDS.put(key, queue);
        DryModel existing = current.seededAt() == 0 || current.rules() < DryModel.RULES ? null : DrySeed.copy(current);
        long cutoff = System.currentTimeMillis();
        Thread t = new Thread(
                () -> {
                    DryTally result;
                    try {
                        ServiceRef<PastActivity> ref = past;
                        PastActivity source = ref == null ? null : ref.find();
                        if (source == null) source = (p, c) -> List.of();
                        result = DrySeed.seedTally(source, player, cutoff, testShard, existing);
                    } catch (RuntimeException e) {
                        DryModel fallback = existing == null ? emptySeed(cutoff) : existing;
                        fallback.lootSeededAt(cutoff);
                        fallback.professionSeeded(true);
                        fallback.dungeonBinSeeded(true);
                        result = new DryTally(fallback);
                    }
                    synchronized (LOCK) {
                        for (Consumer<DryTally> change : queue) change.accept(result);
                        SEEDS.remove(key);
                        all.put(key, result.model());
                        if (key.equals(character) && tally != null) {
                            tally = result;
                            seeding = false;
                        }
                        dirty = true;
                        flushLocked();
                    }
                },
                "drt-dry-seed");
        t.setDaemon(true);
        t.start();
    }

    /** No history: never retried, the live counters start from now. */
    private static DryModel emptySeed(long cutoff) {
        DryModel empty = new DryModel();
        empty.seededAt(cutoff);
        empty.rules(DryModel.RULES);
        return empty;
    }

    /** Every client tick: finds the character and saves now and then. */
    public static void tick() {
        if (!DrySettings.DRY_TRACKER.get()) {
            SharedDry.clear();
            return;
        }
        synchronized (LOCK) {
            if (!resolve()) return;
            publishElites();
            if (dirty && System.currentTimeMillis() - savedAt >= SAVE_EVERY_MS) flushLocked();
        }
    }

    /** Hands the named elites' and the tiers' dry counts to {@link SharedDry} (the objectives card shows them); none while the history is read. */
    private static void publishElites() {
        if (seeding || tally == null) {
            SharedDry.clear();
            return;
        }
        DryModel m = tally.model();
        Map<String, Long> out = new java.util.HashMap<>();
        for (String counter : m.counters().keySet()) {
            if (!counter.startsWith(DryModel.eliteKey(""))) continue;
            out.put(counter.substring(DryModel.eliteKey("").length()), m.dry(counter));
        }
        SharedDry.setElites(out);
        Map<Integer, Long> tiers = new java.util.HashMap<>();
        for (int t = 1; t <= 5; t++) tiers.put(t, m.dry(DryModel.tierKey(t)));
        SharedDry.setTiers(tiers);
    }

    // ------------------------------------------------------------------ saving and forgetting

    /** Writes the counters when they changed (game exit, leaving a server). */
    public static void flush() {
        synchronized (LOCK) {
            flushLocked();
        }
    }

    private static void flushLocked() {
        File dir = DataDirs.of(DataLayout.DRY);
        if (!dirty || all == null || dir == null) return;
        DryStore.write(dir, all);
        dirty = false;
        savedAt = System.currentTimeMillis();
    }

    /** Leaving a server: saves, and the character is found again at the next tick (the counters are the character's, not the server's). */
    public static void reset() {
        synchronized (LOCK) {
            flushLocked();
            tally = null;
            seeding = false;
            SharedDry.clear();
        }
    }

    // ------------------------------------------------------------------ what the menu reads and does

    /** Whether the history is still being read (the menu says so). */
    public static boolean seeding() {
        synchronized (LOCK) {
            return seeding;
        }
    }

    /** Reads the current character's counters under the lock; null when there is no character yet (or {@code none} when it has no model). */
    public static <T> T read(Function<DryModel, T> reader, T none) {
        synchronized (LOCK) {
            if (!resolve() || tally == null) return none;
            return reader.apply(tally.model());
        }
    }

    /** Changes the current character's counters (a reset) and saves them; false when there is no character. */
    public static boolean change(Consumer<DryTally> change) {
        synchronized (LOCK) {
            if (!resolve() || tally == null || seeding) return false;
            change.accept(tally);
            dirty = true;
            flushLocked();
            return true;
        }
    }

    /** The size of {@code dry.json}. */
    public static long sizeOnDisk() {
        File dir = DataDirs.of(DataLayout.DRY);
        return dir == null ? 0 : DryStore.sizeOnDisk(dir);
    }

    private DryLive() {}
}
