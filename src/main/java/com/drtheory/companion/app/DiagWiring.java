package com.drtheory.companion.app;

import com.drtheory.companion.core.config.ModInfo;
import com.drtheory.companion.core.diag.CrashSection;
import com.drtheory.companion.core.diag.CrashStreak;
import com.drtheory.companion.core.diag.Diag;
import com.drtheory.companion.core.diag.Ids;
import com.drtheory.companion.core.diag.ModLog;
import com.drtheory.companion.core.diag.Redactor;
import com.drtheory.companion.core.diag.RunningLock;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.core.io.Guard;
import com.drtheory.companion.core.io.Lang;
import com.drtheory.companion.core.io.PlayerNotices;
import com.drtheory.companion.core.io.PlayerNotices.Level;
import com.drtheory.companion.core.io.Workers;
import com.drtheory.companion.platform.ModVersion;
import java.io.File;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;

/**
 * Creates the launch's {@link Diag} (file {@code drt-companion/core/diag/<launch>.jsonl}), prunes old launch files, and
 * marks the launch, session and stop as lifecycle events. Runs after the upgrade gate, before the features start.
 */
final class DiagWiring {

    private static final ModLog LOG = ModLog.of(Id.of("core"));
    private static final DateTimeFormatter SESSION = DateTimeFormatter.ofPattern("yyyyMMdd-HHmm");

    private static volatile String self;
    private static volatile Ids ids;
    private static volatile int crashStreak;

    private DiagWiring() {}

    /** The folder of the diagnostics files ({@code core/diag}) under the data folder. */
    static Path dir(File dataDir) {
        return dataDir.toPath().resolve("core").resolve("diag");
    }

    /** How many launches in a row, this one's predecessors included, ended in a crash (0 when diagnostics are off). */
    static int crashStreak() {
        return crashStreak;
    }

    /** The first listener of {@code SessionLeft}: marks the session's end and forgets its id. */
    static void onDisconnect() {
        LOG.info("session.end", "World left");
        Ids i = ids;
        if (i != null) i.session(null);
    }

    /** The names in the tab list now, for the redactor (empty offline). Never throws. */
    private static List<String> others() {
        try {
            var conn = Minecraft.getInstance().getConnection();
            if (conn == null) return List.of();
            return conn.getOnlinePlayers().stream()
                    .map(p -> p.getProfile().name())
                    .toList();
        } catch (RuntimeException e) {
            return List.of();
        }
    }

    /** Creates, installs and wires the diagnostics; a failure here leaves the mod running without them. */
    static void install(File dataDir) {
        try {
            ExecutorService io = Workers.register("drt-diag-io", "core", Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "drt-diag-io");
                t.setDaemon(true);
                return t;
            }));
            Path dir = dir(dataDir);
            Redactor redactor = new Redactor(() -> self, DiagWiring::others, System.getProperty("user.home"), false);
            Diag diag = new Diag(dir, io, System::currentTimeMillis, new Ids(), redactor, resource());
            io.execute(diag::prune);
            Diag.install(diag);
            crashSection(diag);
            RunningLock lock = new RunningLock(dir);
            Optional<String> crashed =
                    lock.acquire(diag.ids().launch(), ProcessHandle.current().pid());
            crashStreak = new CrashStreak(dir).record(crashed.isPresent());
            LOG.info("launch.start", "Launch {} of {} {}", diag.ids().launch(), ModInfo.NAME, ModVersion.VERSION);
            crashed.ifPresent(prev -> {
                LOG.warn("launch.previous_crash", "Launch {} did not stop cleanly", prev);
                boolean[] shown = {false};
                ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
                    if (screen instanceof TitleScreen && !shown[0]) {
                        shown[0] = true;
                        PlayerNotices.shared()
                                .show("crash.previous", Level.WARN, Lang.get("drtcompanion.notice.previousCrash"));
                    }
                });
            });
            ClientPlayConnectionEvents.JOIN.register((handler, sender, mc) -> {
                if (mc.player != null) self = mc.player.getName().getString();
                diag.ids().session("s-" + LocalDateTime.now().format(SESSION));
                LOG.info("session.start", "World joined");
            });
            ids = diag.ids();
            ClientLifecycleEvents.CLIENT_STOPPING.register(c -> {
                LOG.info("launch.stop", "Game stopping");
                diag.close();
                lock.release();
                io.shutdown();
                try {
                    io.awaitTermination(2, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            });
        } catch (RuntimeException | LinkageError e) {
            ModInfo.LOGGER.warn("[DRT/core] Diagnostics are off this launch: {}", e.toString());
        }
    }

    /** The lines the crash report gets: all read from snapshots that need no service of the running game. */
    private static void crashSection(Diag diag) {
        CrashSection.add(
                "DRT Companion",
                () -> ModVersion.VERSION + ", launch " + diag.ids().launch());
        CrashSection.add("DRT Companion guards", () -> {
            List<String> states = Guard.shared().states();
            return states.isEmpty() ? "all on" : String.join("; ", states);
        });
        CrashSection.add("DRT Companion failures", () -> {
            String top = diag.fingerprintCounts().entrySet().stream()
                    .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                    .limit(5)
                    .map(e -> e.getKey() + " x" + e.getValue())
                    .collect(Collectors.joining("; "));
            return top.isEmpty() ? "none" : top;
        });
    }

    private static Map<String, String> resource() {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("mod", ModVersion.VERSION);
        FabricLoader loader = FabricLoader.getInstance();
        loader.getModContainer("minecraft")
                .ifPresent(c -> m.put("minecraft", c.getMetadata().getVersion().getFriendlyString()));
        loader.getModContainer("fabricloader")
                .ifPresent(c -> m.put("loader", c.getMetadata().getVersion().getFriendlyString()));
        loader.getModContainer("fabric-api")
                .ifPresent(c -> m.put("fabric_api", c.getMetadata().getVersion().getFriendlyString()));
        m.put("java", System.getProperty("java.version", "?"));
        String os = System.getProperty("os.name", "?").toLowerCase(java.util.Locale.ROOT);
        m.put("os", os.contains("win") ? "windows" : os.contains("mac") ? "mac" : "linux");
        return m;
    }
}
