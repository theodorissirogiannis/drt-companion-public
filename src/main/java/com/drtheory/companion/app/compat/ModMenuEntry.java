package com.drtheory.companion.app.compat;

import com.drtheory.companion.app.menu.GuiHudSettings;
import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;

/**
 * Mod Menu's config button opens the mod's Settings screen. Loaded only through the {@code modmenu} entrypoint, so the
 * mod runs unchanged when Mod Menu is not installed; no other class may reference the Mod Menu API.
 */
public final class ModMenuEntry implements ModMenuApi {
    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        return GuiHudSettings::new;
    }
}
