package com.drtheory.companion.app;

import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.core.theme.ThemeEngine;
import com.drtheory.companion.platform.theme.ThemeFiles;
import java.nio.file.Path;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

/** Installs the colour themes at startup and follows the {@code ui.theme} setting. */
final class ThemeWiring {

    private ThemeWiring() {}

    /** Reads the bundled and the player's theme files (once, at startup) and activates the chosen theme. */
    static void install(Path configDir) {
        ThemeEngine.install(ThemeFiles.all(configDir), Settings.THEME.get());
        ThemeEngine.setAccent(Settings.THEME_ACCENT.get());
        ThemeEngine.setChroma(Settings.THEME_CHROMA.get());
        Settings.THEME.onChange(ThemeEngine::activate);
        Settings.THEME_ACCENT.onChange(ThemeEngine::setAccent);
        Settings.THEME_CHROMA.onChange(ThemeEngine::setChroma);
        ClientTickEvents.END_CLIENT_TICK.register(c -> ThemeEngine.tickChroma(System.nanoTime()));
    }
}
