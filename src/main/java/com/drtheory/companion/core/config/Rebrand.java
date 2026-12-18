package com.drtheory.companion.core.config;

import com.drtheory.companion.core.io.Failures;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The mod was called DRT Telemetry (id {@code drtelemetry}, data in {@code .minecraft/drt-telemetry}, before that
 * {@code dr-telemetry}) and is now DRT Companion. Players keep their data, settings and keys: these helpers carry the
 * old names over once. All pure file helpers (tested); the callers pass the game / config folders.
 */
public final class Rebrand {
    private Rebrand() {}

    public static final String DATA_DIR = "drt-companion";
    /** Older data folders, newest first. */
    public static final List<String> LEGACY_DATA_DIRS = List.of("drt-telemetry", "dr-telemetry");

    public static final String CONFIG_FILE = ModInfo.MODID + ".json";
    public static final String LEGACY_CONFIG_FILE = "drtelemetry.json";
    public static final String LEGACY_KEY_PREFIX = "key.drtelemetry.";

    /**
     * The data folder under {@code gameDir}. When {@code drt-companion} does not exist yet, the newest old folder is
     * renamed to it; when that rename fails (e.g. a file is locked on Windows) the old folder keeps being used, so
     * nothing is lost or split. With no folder at all, {@code drt-companion} is created.
     */
    public static File dataDir(File gameDir) {
        File dir = new File(gameDir, DATA_DIR);
        if (dir.isDirectory()) return dir;
        for (String name : LEGACY_DATA_DIRS) {
            File old = new File(gameDir, name);
            if (!old.isDirectory()) continue;
            return old.renameTo(dir) ? dir : old;
        }
        dir.mkdirs();
        return dir;
    }

    /**
     * The config file under {@code configDir}: {@code drtcompanion.json}. An old {@code drtelemetry.json} is moved
     * (or, if it cannot be moved, copied) to it once, when the new one does not exist yet.
     */
    public static File configFile(File configDir) {
        Path cfg = configDir.toPath().resolve(CONFIG_FILE);
        Path old = configDir.toPath().resolve(LEGACY_CONFIG_FILE);
        if (!Files.exists(cfg) && Files.isRegularFile(old)) {
            try {
                Files.move(old, cfg);
            } catch (IOException moveFailed) {
                try {
                    Files.copy(old, cfg, StandardCopyOption.REPLACE_EXISTING);
                } catch (IOException copyFailed) {
                    Failures.io(cfg, copyFailed);
                    return old.toFile();
                }
            }
        }
        return cfg.toFile();
    }

    /**
     * Key bindings saved under the old ids in {@code options.txt}, as {@code new id → saved key} (e.g.
     * {@code key.drtcompanion.run → key.keyboard.keypad.7}), skipping any the file already has under the new id.
     * Read before Minecraft rewrites options.txt (it drops ids it doesn't know).
     */
    public static Map<String, String> legacyKeys(Path optionsTxt) {
        Map<String, String> out = new LinkedHashMap<>();
        List<String> lines;
        try {
            if (!Files.isRegularFile(optionsTxt)) return out;
            lines = Files.readAllLines(optionsTxt, StandardCharsets.UTF_8);
        } catch (IOException | RuntimeException e) {
            return out;
        }
        String oldPrefix = "key_" + LEGACY_KEY_PREFIX, newPrefix = "key_key." + ModInfo.MODID + ".";
        Set<String> present = new HashSet<>();
        for (String l : lines) {
            int c = l.indexOf(':');
            if (c > 0 && l.startsWith(newPrefix)) present.add(l.substring(4, c));
        }
        for (String l : lines) {
            int c = l.indexOf(':');
            if (c <= 0 || !l.startsWith(oldPrefix)) continue;
            String id = "key." + ModInfo.MODID + "." + l.substring(oldPrefix.length(), c);
            if (!present.contains(id)) out.put(id, l.substring(c + 1).trim());
        }
        return out;
    }
}
