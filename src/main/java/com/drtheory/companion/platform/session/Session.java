package com.drtheory.companion.platform.session;

import com.drtheory.companion.core.config.ModInfo;
import com.drtheory.companion.core.config.Rebrand;
import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.core.domain.Shard;
import com.drtheory.companion.core.io.DataDirs;
import com.drtheory.companion.core.io.DataLayout;
import com.drtheory.companion.core.io.Failures;
import com.drtheory.companion.core.io.FolderVersions;
import com.drtheory.companion.core.io.Json;
import com.drtheory.companion.core.io.JsonlWriter;
import com.drtheory.companion.core.io.RoutedWriter;
import com.drtheory.companion.core.text.Stamp;
import com.drtheory.companion.core.wipe.WipeMove;
import com.drtheory.companion.platform.ModVersion;
import java.io.File;
import java.time.ZoneId;
import java.util.Map;
import java.util.TimeZone;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** Global mutable state + output writers shared by the capture subsystems. */
public final class Session {

    /**
     * What the session needs from the features above it (the active run's id, the DRT chat section, the run resuming
     * when a world is joined). The composition root installs it; until then there is no run, no chat section and nothing
     * to resume.
     */
    public interface Host {
        /** The id of the active run, or null. */
        String runId();

        /** A new world was joined: the run that was pending resumes. */
        void sessionStarted();

        /** Whether DRT lines go to the DRT chat section. */
        boolean drtChatEnabled();

        /** Autosave, after the session's own writers: the features' logs and the key census are written out. */
        void flushFeatures();

        /** Counts {@code n} under {@code category} / {@code key} in the active run's counters (none: dropped). */
        void count(String category, String key, long n);

        /** Adds a line to the DRT chat section ({@code hover} and {@code dropKey} may be null). */
        void drtChat(String msg, ItemStack hover, String dropKey);
    }

    private static final Host NO_HOST = new Host() {
        @Override
        public String runId() {
            return null;
        }

        @Override
        public void sessionStarted() {}

        @Override
        public boolean drtChatEnabled() {
            return false;
        }

        @Override
        public void flushFeatures() {}

        @Override
        public void count(String category, String key, long n) {}

        @Override
        public void drtChat(String msg, ItemStack hover, String dropKey) {}
    };

    private static Host host = NO_HOST;

    private static boolean capturing = true;
    private static boolean hudEnabled = Settings.HUD_ENABLED.get();

    /** Random id per world join, so rows from one play session group together downstream. */
    private static String sessionId = "";

    private static long seq = 0;

    private static RoutedWriter itemsWriter =
            RoutedWriter.discarding(); // acquired / reacquired / modified / stack_gain / removed
    private static RoutedWriter snapshotsWriter =
            RoutedWriter.discarding(); // baseline + manual dumps (full NBT, not acquisitions)
    private static RoutedWriter killsWriter = RoutedWriter.discarding(); // deaths of entities you hit
    private static JsonlWriter sessionWriter; // session_start rows (null until init)
    private static RoutedWriter eventsWriter =
            RoutedWriter.discarding(); // chat-derived events (gems, shards, elites...) + player deaths
    private static RoutedWriter chatWriter =
            RoutedWriter.discarding(); // raw SYSTEM/CHAT lines with hover payloads (debug)
    private static RoutedWriter dungeonsWriter = RoutedWriter.discarding(); // one row per completed dungeon
    private static RoutedWriter dropsWriter =
            RoutedWriter.discarding(); // one row per gear drop with decoded stats (run history ITEMS)
    private static File keyCensusFile; // nbt_keys.json, rewritten on autosave

    /** Whether capture is tracking (live facts, runs in memory): always, unless a disk failure stopped it. */
    public static boolean capturing() {
        return capturing;
    }

    /** Whether runs and rows are written to disk: capture is tracking and "Save runs to disk" is on. */
    public static boolean saving() {
        return capturing && Settings.SAVE_TO_DISK.get();
    }

    public static void setCapturing(boolean on) {
        capturing = on;
    }

    /** Whether the HUD is shown. */
    public static boolean hudEnabled() {
        return hudEnabled;
    }

    public static void setHudEnabled(boolean on) {
        hudEnabled = on;
    }

    /** The data folder (null before {@link #init} / {@link #openWriters}). */
    public static File baseDir() {
        return DataDirs.root();
    }

    public static void setBaseDir(File dir) {
        DataDirs.setRoot(dir);
    }

    public static RoutedWriter itemsWriter() {
        return itemsWriter;
    }

    public static RoutedWriter snapshotsWriter() {
        return snapshotsWriter;
    }

    public static RoutedWriter killsWriter() {
        return killsWriter;
    }

    public static RoutedWriter eventsWriter() {
        return eventsWriter;
    }

    public static RoutedWriter chatWriter() {
        return chatWriter;
    }

    public static RoutedWriter dungeonsWriter() {
        return dungeonsWriter;
    }

    public static RoutedWriter dropsWriter() {
        return dropsWriter;
    }

    public static File keyCensusFile() {
        return keyCensusFile;
    }

    /** Installs what the features above supply (see {@link Host}). */
    public static void host(Host h) {
        host = h == null ? NO_HOST : h;
    }

    /** Whether a real host is installed (the wiring test). */
    public static boolean hasHost() {
        return host != NO_HOST;
    }

    private static RoutedWriter routed(String name) {
        return new RoutedWriter(name, Session::savingDir);
    }

    /** A per-run log whose rows hold full items: each file stores an item once and refers to it afterwards ({@link com.drtheory.companion.core.io.ItemRefs}). */
    private static RoutedWriter routedItems(String name) {
        return new RoutedWriter(name, Session::savingDir, true);
    }

    /** The files of the data folder that are a top-level array or an entry-keyed map, so cannot carry a version: {@code migrations.json} records theirs. */
    private static final Map<String, Integer> UNWRAPPED_FILES = Map.of(
            "waypoints.json", 2,
            "wiki-elites.json", 1,
            "deleted_runs.json", 1,
            "run_names.json", 1,
            "shops_seen.json", 1);

    /** The data-folder files that cannot carry a version themselves, with the version {@code migrations.json} records for each. */
    public static Map<String, Integer> unwrappedFiles() {
        return UNWRAPPED_FILES;
    }

    /** Records the versions of the unwrapped files in the migrations.json of the folder of the module that owns each. */
    private static void stampUnwrapped(File root) {
        Map<String, Map<String, Integer>> byOwner = new java.util.TreeMap<>();
        UNWRAPPED_FILES.forEach(
                (name, v) -> byOwner.computeIfAbsent(DataLayout.ownerOf(name), o -> new java.util.TreeMap<>())
                        .put(name, v));
        byOwner.forEach((owner, files) -> {
            File folder = DataLayout.dir(root, owner);
            FolderVersions.freezeNewer(folder, files);
            FolderVersions.stamp(folder, files);
        });
    }

    public static void init() {
        capturing = true;
        hudEnabled = Settings.HUD_ENABLED.get();
        // drt-companion; an old drt-telemetry / dr-telemetry folder is carried over once (or kept in use if it can't be
        // moved).
        File root = Rebrand.dataDir(Minecraft.getInstance().gameDirectory);
        DataDirs.setRoot(root);
        stampUnwrapped(root);
        finishInterruptedWipeMove(root);
        openWriters(root);
        sessionWriter = new JsonlWriter(new File(DataDirs.core(), "session.jsonl"));
        keyCensusFile = new File(DataDirs.core(), "nbt_keys.json");
    }

    /** An archive or restore that stopped (a crash, the game closed) is finished or rolled back before anything reads the logs. */
    private static void finishInterruptedWipeMove(File dir) {
        WipeMove.Outcome out = new WipeMove(dir, ZoneId.systemDefault()).recover();
        if (!out.message().isEmpty()) Failures.info(out.message());
    }

    /** Sets the data folder and creates every per-run writer under it (no Minecraft instance needed; the replay tests call it too). */
    public static void openWriters(File dir) {
        DataDirs.setRoot(dir);
        itemsWriter = routed(
                "items.jsonl"); // not by reference: its items are mostly unique (dupe ids), measured 0 to 20 % saved
        // and a larger gzip
        snapshotsWriter = routedItems("snapshots.jsonl");
        killsWriter = routed("kills.jsonl");
        eventsWriter = routed("events.jsonl");
        chatWriter = routed("chat.jsonl");
        dungeonsWriter = routed("dungeons.jsonl");
        dropsWriter = routed("drops.jsonl");
    }

    /** Per-run logs: runs/<runId>/ while a run is active, else outside-runs/<yyyy-MM-dd>/ (see RoutedWriter). */
    public static File dataDir() {
        String run = host.runId();
        File runDir = DataDirs.of(DataLayout.CAPTURE);
        if (run != null) return new File(runDir, "runs/" + run);
        return new File(runDir, "outside-runs/" + Stamp.day(System.currentTimeMillis()));
    }

    /** The folder the per-run logs write to, or null (the rows are dropped) while nothing is saved to disk. */
    private static File savingDir() {
        return saving() ? dataDir() : null;
    }

    /** All per-run writers (so a folder can be released before deletion). */
    public static RoutedWriter[] routedWriters() {
        return new RoutedWriter[] {
            itemsWriter, snapshotsWriter, killsWriter, eventsWriter, chatWriter, dungeonsWriter, dropsWriter
        };
    }

    /** Flushes the session's writers, then what the features hold open ({@link Host#flushFeatures}). */
    public static void flushAll() {
        if (itemsWriter != null) itemsWriter.flush();
        if (snapshotsWriter != null) snapshotsWriter.flush();
        if (killsWriter != null) killsWriter.flush();
        if (sessionWriter != null) sessionWriter.flush();
        if (eventsWriter != null) eventsWriter.flush();
        if (chatWriter != null) chatWriter.flush();
        if (dungeonsWriter != null) dungeonsWriter.flush();
        if (dropsWriter != null) dropsWriter.flush();
        host.flushFeatures();
    }

    /** Counts {@code n} under {@code category} / {@code key} in the active run's counters. */
    public static void count(String category, String key, long n) {
        host.count(category, key, n);
    }

    /** Called when a new world/player is detected: new session id + a session_start row. */
    public static void startSession() {
        sessionId = UUID.randomUUID().toString();
        seq = 0;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        Json row = baseRow("session_start")
                .put("modVersion", ModVersion.VERSION)
                .put("mcVersion", "26.3")
                .put("tzOffsetMin", TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 60000L);
        if (p != null) row.put("playerUuid", p.getUUID().toString());
        if (sessionWriter != null) {
            sessionWriter.write(row.toString());
            sessionWriter.flush();
        }
        host.sessionStarted();
    }

    /** Common envelope for every row: schema, event, wall time, session, sequence, server, player, dim. */
    public static Json baseRow(String event) {
        return baseRow(event, System.currentTimeMillis());
    }

    /** Uses a captured timestamp for both the live fact and the persisted row. */
    public static Json baseRow(String event, long time) {
        Minecraft mc = Minecraft.getInstance();
        Json j = Json.obj()
                .put("schema", ModInfo.SCHEMA)
                .put("event", event)
                .put("t", time)
                .put("session", sessionId)
                .put("seq", ++seq)
                .put("server", server())
                .put("run", host.runId());
        if (mc != null && mc.player != null) j.put("player", mc.player.getName().getString());
        Shard shard = PlayerState.shard();
        if (shard != null) j.put("shard", shard.name());
        if (mc != null && mc.level != null)
            j.put("dim", mc.level.dimension().identifier().toString());
        return j;
    }

    public static String server() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) return "offline";
        if (mc.getSingleplayerServer() != null) return "singleplayer";
        return mc.getCurrentServer() != null ? mc.getCurrentServer().ip : "unknown";
    }

    /** A DRT line with an item preview on hover (DRT chat section); dropKey ties a drop announcement to its pickup. */
    public static void chat(String msg, ItemStack hover, String dropKey) {
        if (host.drtChatEnabled()) {
            host.drtChat(msg, hover, dropKey);
            return;
        }
        chat(msg);
    }

    /** Adds the player's position (px / py / pz, 2 decimals) to a row when a player exists; returns the row. */
    public static Json withPos(Json j) {
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.player != null) {
            j.put("px", Math.round(mc.player.getX() * 100) / 100.0)
                    .put("py", Math.round(mc.player.getY() * 100) / 100.0)
                    .put("pz", Math.round(mc.player.getZ() * 100) / 100.0);
        }
        return j;
    }

    public static void chat(String msg) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) {
            System.out.println("[CHAT] " + msg); // offline replay harness
            return;
        }
        // Own colour so DRT lines stand out from DR's chat: teal brackets, aqua name.
        if (host.drtChatEnabled()) {
            host.drtChat(msg, null, null);
            return;
        }
        if (mc.player != null) mc.player.sendSystemMessage(Component.literal("§3[§bDRT§3] §r" + msg));
    }

    private Session() {}
}
