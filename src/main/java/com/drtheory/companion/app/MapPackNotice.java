package com.drtheory.companion.app;

import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.feature.map.MapModule;
import com.drtheory.companion.platform.session.Session;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;

/**
 * The map pack ({@code config/drt-map-pack.zip}) is not installed, or lacks one of the folders a complete pack has
 * ({@link com.drtheory.companion.feature.map.PackCheck}): the player is told once per launch, with one DRT chat line naming the
 * pack's version, the first time a world is joined with a player to tell (the map screen shows a banner for as long as it lasts).
 */
final class MapPackNotice {

    private static boolean told;

    /** On a world join: tells the player when the notice is due (the client has a player by then). */
    static void show() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null) return; // not yet: the next join asks again
        showOnce(Settings.MAP_PACK_WARNING.get(), MapModule.packNotice(), Session::chat);
    }

    /** The decision, apart from Minecraft: the line {@code notice} goes to {@code chat} once per launch, when the setting is on and there is one. */
    static boolean showOnce(boolean enabled, String notice, Consumer<String> chat) {
        if (told || !enabled || notice == null) return false;
        told = true;
        chat.accept(notice);
        return true;
    }

    /** Forgets that the player was told (tests). */
    static void forget() {
        told = false;
    }

    private MapPackNotice() {}
}
