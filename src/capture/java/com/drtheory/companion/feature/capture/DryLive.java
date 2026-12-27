package com.drtheory.companion.feature.capture;

import com.drtheory.companion.core.dry.DryModel;
import com.drtheory.companion.core.dry.DryStore;
import com.drtheory.companion.core.dry.DryTally;
import com.drtheory.companion.core.io.DataDirs;
import com.drtheory.companion.core.io.DataLayout;
import com.drtheory.companion.platform.item.DrHints;
import com.drtheory.companion.platform.item.DrTags;
import com.drtheory.companion.platform.item.ItemRecord;
import com.drtheory.companion.platform.session.Identity;
import com.drtheory.companion.platform.session.SharedDry;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

/**
 * The Dry tab's live counters: kills, drops, named-elite kills and completed dungeon runs, fed from the same events the run tracker uses
 * ({@code KillTracker}, {@code RunTracker.gathered}, {@code DropEffects.eliteKill}, {@code DungeonTracker}) and written to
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
    private static UUID characterId;
    private static DryTally tally;
    private static boolean dirty;
    private static long savedAt;
    /** The history is being read for this character; live events wait in {@link #queue}. */
    private static boolean seeding;

    private static volatile DryModel seedResult;
    private static String seedFor;
    private static final List<Consumer<DryTally>> QUEUE = new ArrayList<>();

    // ------------------------------------------------------------------ live events (client thread)

    private static final DryEvents EVENTS = new DryEvents();

    /** A kill of yours of tier {@code tier} of the mob {@code name} at ({@code x}, {@code z}) in dimension {@code dim}. */
    public static void onKill(String dim, int tier, String name, double x, double z) {
        boolean event = EVENTS.event(name, x, z, System.currentTimeMillis());
        apply(t -> t.kill(dim, tier, event));
    }

    /** A named elite was killed (once per kill; {@code DropEffects.eliteKill} has deduplicated the lines that tell it). */
    public static void onEliteKill(String elite) {
        apply(t -> t.killElite(elite));
    }

    /** A gear item reached your inventory (a drop, if its origin says a mob made it for you). */
    public static void onGear(ItemRecord r) {
        String[] origin = DrHints.originCategoryAndPlayer(r.str(DrTags.ORIGIN));
        Minecraft mc = Minecraft.getInstance();
        String me = mc != null && mc.player != null ? mc.player.getName().getString() : null;
        boolean mine = me != null && me.equals(origin[1]);
        String elite = DryElites.of(r.str(DrTags.CUSTOM_SET), r.cleanName());
        Consumer<DryTally> effects =
                DrySeed.dropEffects(mine, origin[0], r.tier, r.effectiveRarity(), elite, System.currentTimeMillis());
        if (effects != null) apply(effects);
    }

    /** A dungeon run was completed; {@code mythic} when a mythic gear piece is among its rewards. */
    public static void onDungeon(String dungeon, boolean mythic) {
        long now = System.currentTimeMillis();
        apply(t -> t.dungeonCompleted(dungeon, mythic, now));
    }

    private static void apply(Consumer<DryTally> change) {
        if (!RunSettings.DRY_TRACKER.get()) return;
        synchronized (LOCK) {
            if (!resolve()) return;
            if (seeding) {
                QUEUE.add(change);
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
        if (p.getUUID().equals(characterId) && tally != null) return true;
        flushLocked();
        if (all == null) all = new TreeMap<>(DryStore.read(dir));
        character = Identity.accountHash(p.getUUID());
        characterId = p.getUUID();
        DryModel m = all.computeIfAbsent(character, k -> new DryModel());
        tally = new DryTally(m);
        QUEUE.clear();
        seeding = false;
        if (m.seededAt() == 0 || m.rules() < DryModel.RULES) {
            if (m.seededAt() != 0) backUp(dir);
            startSeed(dir, p.getName().getString());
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

    private static void startSeed(File dir, String player) {
        seeding = true;
        seedFor = character;
        long cutoff = System.currentTimeMillis();
        Thread t = new Thread(
                () -> {
                    try {
                        seedResult = DrySeed.seed(dir, player, cutoff);
                    } catch (RuntimeException e) {
                        DryModel empty = new DryModel();
                        empty.seededAt(cutoff); // never retried: the live counters start from now
                        empty.rules(DryModel.RULES);
                        seedResult = empty;
                    }
                },
                "drt-dry-seed");
        t.setDaemon(true);
        t.start();
    }

    /** Every client tick: takes in a finished history read, finds the character, saves now and then. */
    public static void tick() {
        if (!RunSettings.DRY_TRACKER.get()) {
            SharedDry.clear();
            return;
        }
        synchronized (LOCK) {
            if (!resolve()) return;
            publishElites();
            DryModel done = seedResult;
            if (done != null && seeding) {
                seedResult = null;
                if (character.equals(seedFor)) {
                    all.put(character, done);
                    tally = new DryTally(done);
                    seeding = false;
                    for (Consumer<DryTally> c : QUEUE) c.accept(tally);
                    QUEUE.clear();
                    dirty = true;
                    flushLocked();
                }
            }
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
            characterId = null;
            QUEUE.clear();
            seeding = false;
            seedResult = null;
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
