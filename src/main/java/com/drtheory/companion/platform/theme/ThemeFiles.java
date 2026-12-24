package com.drtheory.companion.platform.theme;

import com.drtheory.companion.core.config.ModInfo;
import com.drtheory.companion.core.io.BundledJson;
import com.drtheory.companion.core.io.LogTag;
import com.drtheory.companion.core.theme.ThemeEngine;
import com.drtheory.companion.core.theme.ThemeSource;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * Where the theme files are read from: the ones bundled in the jar ({@code assets/drtcompanion/themes/<id>.json}) and a
 * player's own ({@code config/drtcompanion-themes/*.json}, read only: the mod never writes there).
 */
public final class ThemeFiles {

    /** The player's theme folder, under the game's config folder. */
    public static final String FOLDER = "drtcompanion-themes";

    /** The bundled themes, DRT Classic first (it is the base the others fall back to). */
    private static final List<String> BUNDLED = List.of(
            ThemeEngine.CLASSIC_ID,
            "catppuccin_mocha",
            "tokyo_night",
            "dracula",
            "nord",
            "gruvbox_dark",
            "sakura",
            "emerald",
            "drt_classic_light",
            "catppuccin_latte",
            "tokyo_night_day",
            "gruvbox_light",
            "rose_pine_dawn",
            "solarized_light");

    private ThemeFiles() {}

    /** The bundled themes' files; a missing one is left out. */
    public static List<ThemeSource> bundled() {
        List<ThemeSource> out = new ArrayList<>();
        for (String id : BUNDLED) {
            String path = "/assets/drtcompanion/themes/" + id + ".json";
            String text = BundledJson.text(path, null);
            if (text != null) out.add(new ThemeSource(path, text));
        }
        return out;
    }

    /** The player's theme files in {@code configDir/drtcompanion-themes}, by file name; an unreadable one is logged and left out. */
    public static List<ThemeSource> player(Path configDir) {
        Path dir = configDir.resolve(FOLDER);
        List<ThemeSource> out = new ArrayList<>();
        if (!Files.isDirectory(dir)) return out;
        try (Stream<Path> files = Files.list(dir)) {
            for (Path f : (Iterable<Path>)
                    files.filter(p -> p.getFileName().toString().endsWith(".json"))
                            .sorted()::iterator) {
                try {
                    out.add(new ThemeSource(
                            FOLDER + "/" + f.getFileName(), Files.readString(f, StandardCharsets.UTF_8)));
                } catch (IOException e) {
                    ModInfo.LOGGER.warn(
                            LogTag.THEME + "Theme file {} could not be read: {}", f.getFileName(), e.toString());
                }
            }
        } catch (IOException e) {
            ModInfo.LOGGER.warn(LogTag.THEME + "The theme folder could not be read: {}", e.toString());
        }
        return out;
    }

    /** The bundled themes, then the player's. */
    public static List<ThemeSource> all(Path configDir) {
        List<ThemeSource> out = bundled();
        out.addAll(player(configDir));
        return out;
    }
}
