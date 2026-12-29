package com.drtheory.companion.feature.hud.objectives.api;

import com.drtheory.companion.feature.hud.objectives.HeadhunterCoins;
import net.minecraft.client.Minecraft;
import org.jspecify.annotations.Nullable;

/** The Headhunter coins line as the rest of the HUD module sees it. */
public final class Headhunter {

    /** The two balances. */
    public record Coins(long yours, long guild) {}

    private Headhunter() {}

    /** The balances kept for the current character, or null while unknown. */
    public static @Nullable Coins coins() {
        return HeadhunterCoins.coins();
    }

    /** The mod's own sample, for the Move HUD preview. */
    public static Coins sample() {
        return HeadhunterCoins.sample();
    }

    /** Reads the coins from the Headhunter HQ window while it is open and restores them on join. */
    public static void tick(Minecraft mc) {
        HeadhunterCoins.tick(mc);
    }

    /** Forgets the coins of the previous world. */
    public static void reset() {
        HeadhunterCoins.reset();
    }

    /** Applies a chat line that changes the balances. */
    public static void onChat(String clean) {
        HeadhunterCoins.onChat(clean);
    }
}
