package com.drtheory.companion.app.host;

import com.drtheory.companion.platform.input.KeyBindings;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

/** The Fabric side of {@link KeyRegistry}: the one place a key mapping is registered with the game. */
final class FabricKeys {

    static KeyRegistry.Source make(KeyRegistry.Decl d) {
        // No game (a unit test starting the modules): the key is declared, nothing can press it.
        if (Minecraft.getInstance() == null) return () -> false;
        KeyMapping m = KeyMappingHelper.registerKeyMapping(
                new KeyMapping(d.translationKey(), d.defaultKey(), KeyBindings.CATEGORY));
        KeyBindings.adopt(m);
        return m::consumeClick;
    }

    private FabricKeys() {}
}
