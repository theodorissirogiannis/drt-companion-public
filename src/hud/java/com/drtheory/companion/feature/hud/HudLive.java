package com.drtheory.companion.feature.hud;

import com.drtheory.companion.feature.hud.objectives.api.Headhunter;
import com.drtheory.companion.feature.hud.tierlock.api.TierLockHud;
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
            TierLockHud.tick(mc.player.getUUID(), DrBarsState.tabLevel());
        }
        Headhunter.tick(mc);
    }

    /** On disconnect. */
    public static void reset() {
        TierLockHud.reset();
        Headhunter.reset();
    }

    /** One chat line (colour codes removed). */
    public static void onChat(String clean) {
        TierLockHud.onChat(clean);
        Headhunter.onChat(clean);
    }

    private HudLive() {}
}
