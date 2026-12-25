package com.drtheory.companion.feature.qol.death;

import org.jspecify.annotations.Nullable;

/**
 * What is known about a death (or a kill) when a message is chosen: where it happened, who killed whom, what the player carried and how
 * many deaths and kills there were. Pure; the Minecraft side builds it in {@link DeathWatch}.
 *
 * @param deaths this character's deaths so far, the one being announced included
 * @param region the region the player stood in, or null
 * @param sub the sub-region, or null
 * @param dungeon the player was in a dungeon instance
 * @param rift the player was in a rift
 * @param outpost the sub-region is an outpost
 * @param killer who killed the player (a player's name or a mob's name), or null when no kill line was seen
 * @param killerIsPlayer whether the killer is a player
 * @param weaponNamed the killer's weapon has a name of its own or lore
 * @param killerTier the tier of a mob killer (0 = unknown)
 * @param epicDrops epic or better gear that is neither worn nor the weapon in hand was in the inventory
 * @param spear a fishing spear was in the inventory
 * @param pickaxe a pickaxe was in the inventory
 * @param scythe the weapon in hotbar slot 1 is a scythe
 * @param kills the player's kills in the current run, the one being announced included (kill messages)
 * @param victim the player who was killed (kill messages), or null
 * @param mythicDrop the gear just gathered is mythic (drop messages)
 * @param level the level just reached (level messages), 0 otherwise
 */
public record DeathContext(
        int deaths,
        @Nullable String region,
        @Nullable String sub,
        boolean dungeon,
        boolean rift,
        boolean outpost,
        @Nullable String killer,
        boolean killerIsPlayer,
        boolean weaponNamed,
        int killerTier,
        boolean epicDrops,
        boolean spear,
        boolean pickaxe,
        boolean scythe,
        int kills,
        @Nullable String victim,
        boolean mythicDrop,
        int level) {

    /** A context where nothing is known and nothing was carried. */
    public static DeathContext empty() {
        return new DeathContext(
                0, null, null, false, false, false, null, false, false, 0, false, false, false, false, 0, null, false,
                0);
    }

    public DeathContext withDeaths(int n) {
        return new DeathContext(
                n,
                region,
                sub,
                dungeon,
                rift,
                outpost,
                killer,
                killerIsPlayer,
                weaponNamed,
                killerTier,
                epicDrops,
                spear,
                pickaxe,
                scythe,
                kills,
                victim,
                mythicDrop,
                level);
    }

    public DeathContext withPlace(
            @Nullable String newRegion, @Nullable String newSub, boolean isDungeon, boolean isRift, boolean isOutpost) {
        return new DeathContext(
                deaths,
                newRegion,
                newSub,
                isDungeon,
                isRift,
                isOutpost,
                killer,
                killerIsPlayer,
                weaponNamed,
                killerTier,
                epicDrops,
                spear,
                pickaxe,
                scythe,
                kills,
                victim,
                mythicDrop,
                level);
    }

    public DeathContext withKiller(@Nullable String name, boolean player, boolean named, int tier) {
        return new DeathContext(
                deaths,
                region,
                sub,
                dungeon,
                rift,
                outpost,
                name,
                player,
                named,
                tier,
                epicDrops,
                spear,
                pickaxe,
                scythe,
                kills,
                victim,
                mythicDrop,
                level);
    }

    public DeathContext withLoadout(Loadout l) {
        return new DeathContext(
                deaths,
                region,
                sub,
                dungeon,
                rift,
                outpost,
                killer,
                killerIsPlayer,
                weaponNamed,
                killerTier,
                l.epicDrops(),
                l.spear(),
                l.pickaxe(),
                l.scythe(),
                kills,
                victim,
                mythicDrop,
                level);
    }

    public DeathContext withKill(int runKills, @Nullable String killedPlayer) {
        return new DeathContext(
                deaths,
                region,
                sub,
                dungeon,
                rift,
                outpost,
                killer,
                killerIsPlayer,
                weaponNamed,
                killerTier,
                epicDrops,
                spear,
                pickaxe,
                scythe,
                runKills,
                killedPlayer,
                mythicDrop,
                level);
    }

    /** A drop: whether the gear just gathered is mythic. */
    public DeathContext withDrop(boolean mythic) {
        return new DeathContext(
                deaths,
                region,
                sub,
                dungeon,
                rift,
                outpost,
                killer,
                killerIsPlayer,
                weaponNamed,
                killerTier,
                epicDrops,
                spear,
                pickaxe,
                scythe,
                kills,
                victim,
                mythic,
                level);
    }

    /** A level-up: the level reached. */
    public DeathContext withLevel(int reached) {
        return new DeathContext(
                deaths,
                region,
                sub,
                dungeon,
                rift,
                outpost,
                killer,
                killerIsPlayer,
                weaponNamed,
                killerTier,
                epicDrops,
                spear,
                pickaxe,
                scythe,
                kills,
                victim,
                mythicDrop,
                reached);
    }
}
