package com.drtheory.companion.platform;

import com.drtheory.companion.platform.mixin.BossHealthOverlayAccessor;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.LerpingBossEvent;

/** The boss bars the client currently shows (DR uses them for "Spawn Progress", boss HP and its glyph HUD). */
public final class BossEvents {

    private BossEvents() {}

    /** The live map, by bar id; not a copy. */
    public static Map<UUID, LerpingBossEvent> of(Minecraft mc) {
        return ((BossHealthOverlayAccessor) mc.gui.hud.getBossOverlay()).drt$events();
    }
}
