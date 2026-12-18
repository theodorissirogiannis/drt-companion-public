package com.drtheory.companion.platform.text;

import com.drtheory.companion.core.io.Lang;
import net.minecraft.locale.Language;

/** Lets {@link Lang} answer from the game's selected language (which falls back to en_us by itself). */
public final class LangBridge {

    /** Installs the lookup; the language is read at each call, so a language change shows at the next use. */
    public static void install() {
        Lang.useResolver(key -> {
            Language l = Language.getInstance();
            return l.has(key) ? l.getOrDefault(key) : null;
        });
    }

    private LangBridge() {}
}
