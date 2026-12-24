package com.drtheory.companion.feature.hud;

import com.drtheory.companion.platform.hudtext.DrBarsState;
import net.minecraft.client.Minecraft;

/**
 * What used to ride on the conquest watch's tick, reset and chat line: the tier-lock tally and the headhunter coins.
 * They belong to the HUD, so they keep running when the {@code event} module is off.
 */
public final class HudLive {

    /** Client tick. */
    public static void tick(Minecraft mc) {
        if (mc.player != null) {
            TierLockLive.tick(mc.player.getUUID());
            TierLockLive.onLevel(DrBarsState.tabLevel());
        }
        HeadhunterCoins.tick(mc);
    }

    /** On disconnect. */
    public static void reset() {
        TierLockLive.reset();
        HeadhunterCoins.reset();
    }

    /** One chat line (colour codes removed). */
    public static void onChat(String clean) {
        TierLockLive.onChat(clean);
        HeadhunterCoins.onChat(clean);
    }

    private HudLive() {}
}
