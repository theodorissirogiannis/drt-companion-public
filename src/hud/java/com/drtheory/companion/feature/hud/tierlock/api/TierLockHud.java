package com.drtheory.companion.feature.hud.tierlock.api;

import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.feature.hud.tierlock.OreDropHud;
import com.drtheory.companion.feature.hud.tierlock.TierLock;
import com.drtheory.companion.feature.hud.tierlock.TierLockLive;
import com.drtheory.companion.platform.hudtext.parse.DrPanels;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;

/** The tier lock (the Tierlock objective entry) and the ore and drop counters as the rest of the HUD module sees them. */
public final class TierLockHud {

    private TierLockHud() {}

    /** One tick of the tier lock for the signed-in character. */
    public static void tick(UUID id, int tabLevel) {
        TierLockLive.tick(id);
        TierLockLive.onLevel(tabLevel);
    }

    /** A chat line; tier unlock messages update the lock. */
    public static void onChat(String clean) {
        TierLockLive.onChat(clean);
    }

    /** Forgets the character on disconnect. */
    public static void reset() {
        TierLockLive.reset();
    }

    /** Forgets the counters' scan on disconnect. */
    public static void resetCounters() {
        OreDropHud.reset();
    }

    /** The Tierlock entry for the objectives stack, or null while no character is known. */
    public static DrPanels.@Nullable Objective bar(long now) {
        return TierLockLive.bar(now);
    }

    /** What Move HUD and Preview show. */
    public static DrPanels.Objective preview(long now) {
        return TierLock.preview(now);
    }

    /** Draws the ore and drop counters of the gear row; returns the x after them. */
    public static int renderCounters(Painter g, Minecraft mc, Player p, int x, int y) {
        return OreDropHud.render(g, mc, p, x, y);
    }
}
