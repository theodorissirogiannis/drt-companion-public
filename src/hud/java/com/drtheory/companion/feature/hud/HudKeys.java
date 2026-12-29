package com.drtheory.companion.feature.hud;

import java.util.Locale;
import net.minecraft.client.KeyMapping;

/** Compact versions of the current bindings for limited HUD space. */
public final class HudKeys {
    private HudKeys() {}

    public static String label(KeyMapping mapping) {
        if (mapping.isUnbound()) return "—";
        String key = mapping.saveString();
        return switch (key) {
            case "key.mouse.left" -> "M1";
            case "key.mouse.right" -> "M2";
            case "key.mouse.middle" -> "M3";
            case "key.keyboard.grave.accent" -> "`";
            default ->
                key.startsWith("key.mouse.")
                        ? "M" + key.substring("key.mouse.".length())
                        : mapping.getTranslatedKeyMessage().getString().toUpperCase(Locale.ROOT);
        };
    }
}
