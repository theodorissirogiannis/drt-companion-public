package com.drtheory.companion.core.io.migrate;

import com.drtheory.companion.core.io.AtomicFiles;
import com.drtheory.companion.core.io.DataLayout;
import com.drtheory.companion.core.io.Gsons;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * 3.2.0: the Refinery, Events and Channels modules became parts of the HUD module. Two changes, both idempotent:
 *
 * <ul>
 *   <li>Data: what the interim 3.2.0 layout kept in {@code refinery/}, {@code event/} and {@code channel/}
 *       ({@code state/refinery.json}, {@code state/joined-events.json}, {@code state/chat-channel.json}) moves to the same
 *       place under {@code hud/}. A file that is already there is kept: an identical copy is dropped, a different one
 *       stays beside it as {@code <name>.from-<module>}. The emptied folders go. A 3.1.x install has nothing to move: the data-layout
 *       step already puts those files in {@code hud/}.
 *   <li>Config: a module switch {@code modules."drtcompanion:refinery|event|channel"} that was off turns the features it gated off
 *       ({@code refinery.refineryHud/refineryOres/refineryChat}, {@code ui.objHotZone/objConquest}, {@code
 *       channel.chatChannelTag}); then the entry is removed (the modules no longer exist).
 * </ul>
 */
public final class HudFoldStep implements MigrationStep {

    /** The former module, the settings its switch gated: {@code section.key}. */
    private static final Map<String, List<String>> GATED = Map.of(
            "refinery", List.of("refinery.refineryHud", "refinery.refineryOres", "refinery.refineryChat"),
            "event", List.of("ui.objHotZone", "ui.objConquest"),
            "channel", List.of("channel.chatChannelTag"));

    private static final List<String> FOLDERS = List.of("refinery", "event", "channel");

    @Override
    public String id() {
        return "drtcompanion:core/hud-fold";
    }

    @Override
    public String description() {
        return "the refinery, events and channels modules became parts of the HUD";
    }

    @Override
    public void apply(Context ctx) throws Exception {
        for (String m : FOLDERS) moveData(ctx, m, DataLayout.HUD);
        convertConfig(ctx);
    }

    /** Moves the files of {@code <data>/<module>/} into {@code <data>/<target>/}, as the class comment says (shared with the QoL fold). */
    static void moveData(Context ctx, String module, String target) throws IOException {
        Path from = new File(ctx.dataDir(), module).toPath();
        if (!Files.isDirectory(from)) return;
        Path to = new File(ctx.dataDir(), target).toPath();
        List<Path> files;
        try (Stream<Path> walk = Files.walk(from)) {
            files = walk.filter(Files::isRegularFile).toList();
        }
        int n = 0;
        for (Path f : files) {
            if (f.getFileName().toString().equals(DataLayout.MOVED_MARKER)) {
                Files.delete(f);
                continue;
            }
            Path dst = to.resolve(from.relativize(f).toString());
            Files.createDirectories(dst.getParent());
            if (!Files.exists(dst)) {
                Files.move(f, dst, StandardCopyOption.ATOMIC_MOVE);
            } else if (Arrays.equals(Files.readAllBytes(f), Files.readAllBytes(dst))) {
                Files.delete(f);
            } else {
                Files.move(
                        f, dst.resolveSibling(dst.getFileName() + ".from-" + module), StandardCopyOption.ATOMIC_MOVE);
                ctx.log().info("fold: kept both {} and its {} copy", dst.getFileName(), module);
            }
            n++;
        }
        try (Stream<Path> walk = Files.walk(from)) {
            // deepest first: only emptied folders are deleted, a folder that still holds something stays
            for (Path d : walk.filter(Files::isDirectory)
                    .sorted(java.util.Comparator.reverseOrder())
                    .toList()) {
                String[] left = d.toFile().list();
                if (left != null && left.length == 0) Files.delete(d);
            }
        }
        ctx.log().info("fold: {} files moved from {}/ to {}/", n, module, target);
    }

    private static void convertConfig(Context ctx) throws IOException {
        File f = ctx.configFile();
        if (!f.isFile()) return;
        JsonObject root;
        try {
            JsonElement parsed = JsonParser.parseString(Files.readString(f.toPath(), StandardCharsets.UTF_8));
            if (!parsed.isJsonObject()) return;
            root = parsed.getAsJsonObject();
        } catch (RuntimeException unreadable) {
            return; // CompanionConfig quarantines a file it cannot read
        }
        if (!convert(root)) return;
        AtomicFiles.write(f, Gsons.PRETTY.toJson(root));
        ctx.log().info("hud-fold: the module switches of refinery, event and channel carried over");
    }

    /** Converts {@code root} in place; false when there was nothing to do. */
    static boolean convert(JsonObject root) {
        JsonElement modules = root.get("modules");
        if (modules == null || !modules.isJsonObject()) return false;
        JsonObject mods = modules.getAsJsonObject();
        boolean changed = false;
        for (Map.Entry<String, List<String>> e : GATED.entrySet()) {
            String key = "drtcompanion:" + e.getKey();
            JsonElement entry = mods.get(key);
            if (entry == null) continue;
            mods.remove(key);
            changed = true;
            if (!isOff(entry)) continue;
            for (String path : e.getValue()) {
                int dot = path.indexOf('.');
                String section = path.substring(0, dot);
                JsonElement sec = root.get(section);
                if (sec == null || !sec.isJsonObject()) {
                    sec = new JsonObject();
                    root.add(section, sec);
                }
                sec.getAsJsonObject().addProperty(path.substring(dot + 1), false);
            }
        }
        return changed;
    }

    private static boolean isOff(JsonElement entry) {
        if (!entry.isJsonObject()) return false;
        JsonElement en = entry.getAsJsonObject().get("enabled");
        return en != null && en.isJsonPrimitive() && en.getAsJsonPrimitive().isBoolean() && !en.getAsBoolean();
    }
}
