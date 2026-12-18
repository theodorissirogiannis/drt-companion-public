package com.drtheory.companion.feature.map.obs;

import java.util.Locale;

/**
 * How Dungeon Realms loot chests (vault blocks, formerly dispensers) are typed and opened, as pure rules. The type comes from the particle over the vault and from nothing else: a vault no particle has typed stays "unknown" (the unlock message's colour is no type source). Pure (no
 * Minecraft types).
 * <ul>
 * <li><b>Type by particle</b> ({@link #typeForParticle}): the effect over a chest names it: {@code happy_villager} = food,
 *     {@code end_rod} = normal, {@code dragon_breath} = elite (all three confirmed in a 26.3 debug log; 1.12 camel-case names too): the debug log lists every particle id seen over a vault so a test shows
 *     the real names ({@link #isAboveVault} says which particles count).</li>
 * <li><b>Opening</b> ({@link #opensOn}): a vault is opened when its block state turns to {@code unlocking} (it stays in
 *     the world, it does not disappear).</li>
 * </ul>
 */
public final class VaultRules {

    /** Particles within this many blocks (horizontally from the vault's block, vertically above its bottom) are "over" it. */
    public static final double REACH_XZ = 1.5, REACH_UP = 4.0;

    /** "food", "normal", "elite" or "misc" for the particle id path; null for any other particle. */
    public static String typeForParticle(String particle) {
        if (particle == null) return null;
        switch (particle) {
            case "happy_villager":
            case "happyVillager":
                return "food";
            case "end_rod":
            case "endRod":
                return "normal";
            case "dragon_breath":
            case "dragonbreath":
                return "elite";
            case "enchant":
                return ChestSet.MISC; // over a spawner only at the Writable Book chests (26.3 logs)
            default:
                return null;
        }
    }

    /** The item that only Miscellaneous chests give (26.3 logs: the Writable Book chests at -343 42 -722 and -988 50 569; no other vault reward in 13 logged unlocks is one). */
    public static final String MISC_REWARD_ITEM = "minecraft:writable_book";
    /** How long after an opening, and how far from the vault block's centre, its reward is looked for (logged: the book lands 1.7 to 3 s after the unlock, 0.6 to 1.4 blocks away; the other rewards land 2 to 7 s after). */
    public static final long REWARD_WINDOW_MS = 5000L;

    public static final double REWARD_REACH = 3.0;

    /** Whether an item entity ({@code itemId} at ix, iy, iz) is the Miscellaneous reward of the vault block (vx, vy, vz) opened {@code sinceOpenMs} ago. */
    public static boolean isMiscReward(
            String itemId, double ix, double iy, double iz, int vx, int vy, int vz, long sinceOpenMs) {
        if (!MISC_REWARD_ITEM.equals(itemId) || sinceOpenMs < 0 || sinceOpenMs > REWARD_WINDOW_MS) return false;
        double dx = ix - (vx + 0.5), dy = iy - (vy + 0.5), dz = iz - (vz + 0.5);
        return dx * dx + dy * dy + dz * dz <= REWARD_REACH * REWARD_REACH;
    }

    /** Whether a particle at (px, py, pz) is over the vault block at (vx, vy, vz): within {@value #REACH_XZ} blocks sideways of the block's edges and from its bottom up to {@value #REACH_UP}. */
    public static boolean isAboveVault(int vx, int vy, int vz, double px, double py, double pz) {
        return px >= vx - REACH_XZ
                && px <= vx + 1 + REACH_XZ
                && pz >= vz - REACH_XZ
                && pz <= vz + 1 + REACH_XZ
                && py >= vy
                && py <= vy + 1 + REACH_UP;
    }

    /** Whether the block state change {@code oldState} to {@code newState} (vault or trial spawner state names) is an opening: into {@code unlocking} / {@code ejecting} (vault) or {@code waiting_for_reward_ejection} / {@code ejecting_reward} (trial spawner) from something else. Which of these DR's chest really goes through is logged as {@code chest_state} rows. */
    public static boolean opensOn(String oldState, String newState) {
        if (newState == null || !isOpening(newState)) return false;
        return oldState == null || !isOpening(oldState);
    }

    private static boolean isOpening(String s) {
        String t = s.toLowerCase(Locale.ROOT);
        return t.equals("unlocking")
                || t.equals("ejecting")
                || t.equals("ejecting_reward")
                || t.equals("waiting_for_reward_ejection");
    }

    private VaultRules() {}
}
