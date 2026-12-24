package com.drtheory.companion.app.menu;

import com.drtheory.companion.api.DrtApi;
import com.drtheory.companion.api.v0.Issue;
import com.drtheory.companion.app.SafetyControl;
import com.drtheory.companion.app.host.ModuleInfo;
import com.drtheory.companion.app.host.ModuleStates;
import com.drtheory.companion.core.chat.ChatHistory;
import com.drtheory.companion.core.config.ModInfo;
import com.drtheory.companion.core.config.Rebrand;
import com.drtheory.companion.core.diag.BugReport;
import com.drtheory.companion.core.diag.Diag;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.core.io.DataDirs;
import com.drtheory.companion.core.io.DataLayout;
import com.drtheory.companion.core.io.Lang;
import com.drtheory.companion.platform.ModVersion;
import com.drtheory.companion.platform.session.Session;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.metadata.CustomValue;
import net.minecraft.client.Minecraft;
import org.jspecify.annotations.Nullable;

/**
 * The bug-report bundle of this game: gathers what the core cannot know (versions, the jar's shape, module states, open issues, the
 * config, the server address, recent chat) and hands it to {@link BugReport}. Everything stays on this machine: the player
 * saves the zip or copies the summary and sends it themselves.
 */
public final class BugReports {

    private static final int TAIL_LINES = 100, CHAT_LINES = 50;

    private BugReports() {}

    /** The launch's diagnostics, or null when they are off this launch. */
    static @Nullable Diag diag() {
        return Diag.installed();
    }

    /** The bundle with or without chat; null when diagnostics are off. */
    public static BugReport.@Nullable Bundle build(boolean includeChat) {
        Diag d = diag();
        return d == null ? null : BugReport.build(d, input(), includeChat);
    }

    /** The clipboard text (at most {@link BugReport#SUMMARY_MAX} characters), or a one-line note when diagnostics are off. */
    public static String summary() {
        BugReport.Bundle b = build(false);
        return b == null ? Lang.get("drtcompanion.diag.off") : b.summary();
    }

    /** Copies the summary and says so in a local chat line. */
    public static void copySummary() {
        Minecraft.getInstance().keyboardHandler.setClipboard(summary());
        Session.chat(Lang.get("drtcompanion.diag.copied"));
    }

    /** The folder of the saved reports. */
    static @Nullable Path reportsDir() {
        File core = DataDirs.core();
        return core == null ? null : core.toPath().resolve("diag").resolve("reports");
    }

    /** Saves {@code b}; returns the zip, or null when the folder is unknown or cannot be written. */
    static @Nullable Path save(BugReport.Bundle b) {
        Path dir = reportsDir();
        if (dir == null) return null;
        try {
            return BugReport.write(b, dir, System.currentTimeMillis());
        } catch (IOException e) {
            ModInfo.LOGGER.warn("[DRT/core] The bug report cannot be saved: {}", e.toString());
            return null;
        }
    }

    private static BugReport.Input input() {
        FabricLoader loader = FabricLoader.getInstance();
        Map<String, String> facts = new LinkedHashMap<>();
        facts.put("mod", ModVersion.VERSION);
        facts.put("api", DrtApi.version());
        facts.put("jar shape", shape(loader));
        for (String[] m :
                new String[][] {{"minecraft", "minecraft"}, {"loader", "fabricloader"}, {"fabric api", "fabric-api"}})
            loader.getModContainer(m[1])
                    .ifPresent(c -> facts.put(m[0], c.getMetadata().getVersion().getFriendlyString()));
        facts.put("java", System.getProperty("java.version", "?"));
        String os = System.getProperty("os.name", "?").toLowerCase(Locale.ROOT);
        facts.put("os", os.contains("win") ? "windows" : os.contains("mac") ? "mac" : "linux");
        if (SafetyControl.safe()) facts.put("safe mode", "on (all modules off this launch)");
        if (SafetyControl.bisecting()) facts.put("module search", "under way (some modules are held off)");
        List<String> verbose = SafetyControl.verboseModules();
        if (!verbose.isEmpty()) facts.put("verbose logging", String.join(", ", verbose));
        List<String> modules = new ArrayList<>();
        for (ModuleInfo m : ModuleStates.infos()) {
            if (m.id() == null) continue;
            modules.add(m.id() + ": " + m.state().name().toLowerCase(Locale.ROOT)
                    + (m.reason().isEmpty() ? "" : " (" + m.reason() + ")"));
        }
        List<String> issues = new ArrayList<>();
        for (Issue i : ModuleStates.health().open())
            issues.add(i.severity() + " " + Lang.get(i.titleKey(), i.titleArgs().toArray()));
        return new BugReport.Input(
                facts, modules, issues, config(loader), BugReports::debugTail, BugReports::recentChat, hosts());
    }

    private static String shape(FabricLoader loader) {
        return loader.getModContainer(ModInfo.MODID)
                .map(c -> c.getMetadata().getCustomValue("drtcompanion:build"))
                .map(v -> v.getType() == CustomValue.CvType.OBJECT
                        ? v.getAsObject().get("modules")
                        : null)
                .map(v -> v.getType() == CustomValue.CvType.ARRAY ? v : null)
                .map(v -> {
                    List<String> ids = new ArrayList<>();
                    v.getAsArray().forEach(x -> ids.add(x.getAsString()));
                    return ids.isEmpty() ? "core only" : "core + " + String.join(", ", ids);
                })
                .orElse("unknown");
    }

    private static @Nullable String config(FabricLoader loader) {
        try {
            File f = Rebrand.configFile(loader.getConfigDir().toFile());
            return f.isFile() ? Files.readString(f.toPath(), StandardCharsets.UTF_8) : null;
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    private static List<String> hosts() {
        String s = Session.server();
        return s.equals("offline") || s.equals("singleplayer") || s.equals("unknown") ? List.of() : List.of(s);
    }

    /** The tail of the files of the newest debug session; empty when the Debug module is not in this jar or has no session. */
    private static List<String> debugTail() {
        File debug = DataDirs.of("debug");
        if (debug == null || !ModuleStates.runs(Id.of("debug"))) return List.of();
        File[] sessions = debug.listFiles(File::isDirectory);
        if (sessions == null || sessions.length == 0) return List.of();
        File last =
                Arrays.stream(sessions).max(Comparator.comparing(File::getName)).orElseThrow();
        List<String> out = new ArrayList<>();
        File[] files = last.listFiles((d, n) -> n.endsWith(".jsonl"));
        if (files == null) return out;
        Arrays.sort(files);
        for (File f : files) {
            try {
                List<String> all = Files.readAllLines(f.toPath(), StandardCharsets.UTF_8);
                out.add("# " + f.getName());
                out.addAll(all.subList(Math.max(0, all.size() - TAIL_LINES), all.size()));
            } catch (IOException | RuntimeException e) {
                out.add("# " + f.getName() + " unreadable");
            }
        }
        return out;
    }

    private static List<String> recentChat() {
        File base = DataDirs.of(DataLayout.CHAT);
        if (base == null) return List.of();
        return ChatHistory.load(base, ChatHistory.MAIN, CHAT_LINES).stream()
                .map(ChatHistory.Entry::raw)
                .toList();
    }
}
