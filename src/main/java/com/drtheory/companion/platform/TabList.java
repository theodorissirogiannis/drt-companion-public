package com.drtheory.companion.platform;

import com.drtheory.companion.platform.mixin.PlayerTabOverlayAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/** The tab list's header and footer text (the server's shard, balance and event lines); null when it has none. */
public final class TabList {

    private TabList() {}

    public static Component header(Minecraft mc) {
        return ((PlayerTabOverlayAccessor) mc.gui.hud.getTabList()).drt$header();
    }

    public static Component footer(Minecraft mc) {
        return ((PlayerTabOverlayAccessor) mc.gui.hud.getTabList()).drt$footer();
    }
}
