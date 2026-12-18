package com.drtheory.companion.app;

import com.drtheory.companion.core.config.CompanionConfig;
import com.drtheory.companion.feature.run.TelemetryHud;
import com.drtheory.companion.platform.session.Session;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;

/**
 * The settings file was written by a newer DRT Companion, so it is read-only for the session ({@code AtomicFiles.freeze}): the player is
 * told once, as a toast and a chat line, the first time a world is joined with a player to tell.
 */
final class NewerConfigNotice {

    static final String CHAT = "Settings were written by a newer DRT Companion; changes this session won't be saved.";
    static final String TOAST = "§e§lSettings are read-only: written by a newer version";

    /** On a world join: tells the player when the notice is due (the client has a player by then). */
    static void show() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null) return; // not yet: the next join asks again
        showOnce(m -> TelemetryHud.toast(m, null, 0xFFF59E0B), Session::chat);
    }

    /** The decision, apart from Minecraft: the notice goes to {@code toast} and {@code chat} once per session. */
    static boolean showOnce(Consumer<String> toast, Consumer<String> chat) {
        if (!CompanionConfig.takeNewerFileNotice()) return false;
        toast.accept(TOAST);
        chat.accept(CHAT);
        return true;
    }

    private NewerConfigNotice() {}
}
