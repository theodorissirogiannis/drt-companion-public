package com.drtheory.companion.core.config;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * What a brand-new config (no config/drtcompanion.json yet) starts with: a tested layout (where every HUD
 * element sits, its scale and visibility mode (hud_offsets), the run stats panel's sections and cells (hud_layout; also the stats-panel
 * preset "default", see DashboardLayout)), the minimap's display settings, Pause world sampling on, Upgrade preview on, and the pending-chest markers and the region paint tool off. {@link CompanionConfig#load} writes
 * these into a config that does not exist yet, once; a config that exists is never touched, so a player keeps theirs. Only layout and display
 * values are here: nothing account-, server- or player-specific, no paths, no debug switches, no map marker filter state.
 */
public final class FreshDefaults {

    /** The active stats-panel preset of a fresh config. */
    public static final String PRESET = "default";

    /** hud_offsets: "ELEMENT.x" / ".y" (GUI px from where the element sits by itself), ".scale" (percent), ".chatOnly" (0 always, 1 only chat, 2 preview). */
    private static final Object[] HUD_OFFSETS = {
        "stats.x", -738,
        "stats.y", -1,
        "stats.scale", 60,
        "stats.chatOnly", 0,
        "player.x", -130,
        "player.y", -129,
        "player.scale", 140,
        "player.chatOnly", 0,
        "buffs.x", -130,
        "buffs.y", -111,
        "buffs.scale", 140,
        "buffs.chatOnly", 0,
        "profession.x", -130,
        "profession.y", -103,
        "profession.scale", 140,
        "profession.chatOnly", 0,
        "elites.x", 148,
        "elites.y", -130,
        "elites.scale", 100,
        "elites.chatOnly", 0,
        "target.x", 148,
        "target.y", -109,
        "target.scale", 100,
        "target.chatOnly", 0,
        "party.x", 840,
        "party.y", 44,
        "party.scale", 100,
        "party.chatOnly", 0,
        "objectives.x", 714,
        "objectives.y", -187,
        "objectives.scale", 100,
        "objectives.chatOnly", 0,
        "dps.x", -194,
        "dps.y", -6,
        "dps.scale", 100,
        "dps.chatOnly", 0,
        "crossbow.x", -3,
        "crossbow.y", -3,
        "crossbow.scale", 100,
        "crossbow.chatOnly", 0,
        "armor.x", 159,
        "armor.y", 2,
        "armor.scale", 100,
        "armor.chatOnly", 0,
        "slots67.x", 0,
        "slots67.y", 0,
        "slots67.scale", 100,
        "slots67.chatOnly", 0,
        "slots89.x", -77,
        "slots89.y", -150,
        "slots89.scale", 100,
        "slots89.chatOnly", 0,
        "trinkets.x", 14,
        "trinkets.y", 3,
        "trinkets.scale", 100,
        "trinkets.chatOnly", 0,
        "quests.x", -712,
        "quests.y", 66,
        "quests.scale", 100,
        "quests.chatOnly", 0,
        "potions.x", -3,
        "potions.y", -1,
        "potions.scale", 100,
        "potions.chatOnly", 0,
        "mount.x", -130,
        "mount.y", -127,
        "mount.scale", 100,
        "mount.chatOnly", 0,
        "durability.x", 5,
        "durability.y", 96,
        "durability.scale", 100,
        "durability.chatOnly", 0,
        "weapon.x", -2,
        "weapon.y", 1,
        "weapon.scale", 100,
        "weapon.chatOnly", 0,
        "pouch.x", 0,
        "pouch.y", 0,
        "pouch.scale", 100,
        "pouch.chatOnly", 0,
        "abilities.x", -17,
        "abilities.y", 57,
        "abilities.scale", 160,
        "abilities.chatOnly", 0,
        "food.x", 7,
        "food.y", 16,
        "food.scale", 100,
        "food.chatOnly", 0,
        "chat.x", 0,
        "chat.y", 0,
        "chat.scale", 100,
        "chat.chatOnly", 0,
        "drtChat.x", 0,
        "drtChat.y", 0,
        "drtChat.scale", 100,
        "drtChat.chatOnly", 0,
        "expChat.x", 352,
        "expChat.y", -125,
        "expChat.scale", 100,
        "expChat.chatOnly", 1,
        "dmgChat.x", 4,
        "dmgChat.y", 0,
        "dmgChat.scale", 100,
        "dmgChat.chatOnly", 1,
        "guildChat.x", -2,
        "guildChat.y", 5,
        "guildChat.scale", 100,
        "guildChat.chatOnly", 0,
        "minimap.x", -2,
        "minimap.y", 5,
        "minimap.scale", 100,
        "minimap.chatOnly", 0,
        "ready.x", 1,
        "ready.y", -21,
        "ready.scale", 100,
        "ready.chatOnly", 0
    };

    /** hud_layout: "SECTION" and "SECTION.cell" switches of the run stats panel. */
    private static final Object[] HUD_LAYOUT = {
        "LOOT", true,
        "LOOT.gems", true,
        "LOOT.gemsTaxed", false,
        "LOOT.gear", true,
        "LOOT.orbs", true,
        "LOOT.tablets", false,
        "LOOT.scrolls", false,
        "LOOT.potions", false,
        "LOOT.keyFrags", false,
        "LOOT.riftFrags", false,
        "COMBAT", true,
        "COMBAT.kills", true,
        "COMBAT.xp", true,
        "COMBAT.namedElites", true,
        "COMBAT.elites", true,
        "COMBAT.hotElites", true,
        "COMBAT.hotShards", true,
        "COMBAT.lootSlimes", true,
        "COMBAT.portalShards", false,
        "EVENTS", true,
        "EVENTS.dungeons", false,
        "EVENTS.rifts", false,
        "EVENTS.gateways", false,
        "EVENTS.altars", false,
        "EVENTS.vaultsFood", false,
        "EVENTS.vaults", true,
        "EVENTS.vaultsElite", true,
        "EVENTS.beacons", false,
        "PROCS", true,
        "PROCS.gemFind", true,
        "PROCS.itemFind", true,
        "PROCS.itemFindMythic", true,
        "PROCS.keyFind", true,
        "PROCS.lootBuff", true,
        "PROFESSIONS", false,
        "PROFESSIONS.ore", false,
        "PROFESSIONS.fish", false,
        "PROFESSIONS.miningXp", false,
        "PROFESSIONS.fishingXp", false,
        "RATES", true,
        "RATES.killsPerHour", true,
        "RATES.gemsPerHour", true,
        "RATES.dropsPerHour", true,
        "PROCS.alignment", true,
        "PROFESSIONS.successChance", false,
        "PROFESSIONS.doubleFind", false,
        "PROFESSIONS.tripleFind", false,
        "PROFESSIONS.miningGemFind", false,
        "PROFESSIONS.treasureFind", false,
        "PROFESSIONS.durability", false,
        "PROFESSIONS.fracturing", false,
        "COMBAT.pvpKills", false,
        "COMBAT.pvpDeaths", false,
        "PROFESSIONS.fishSaves", false,
        "PROFESSIONS.fishDouble", false,
        "PROFESSIONS.fishTriple", false,
        "PROFESSIONS.fishTreasure", false,
        "PROFESSIONS.junkFind", false,
        "LOOT.parchments", false,
        "PROFESSIONS.fishParchments", false,
        "EVENTS.riftTitans", false,
        "PROCS.relic.realmbinder", false,
        "PROCS.relic.weaponConvert", false,
        "PROCS.relic.armorConvert", false,
        "PROCS.relic.enchantedDrop", false,
        "PROCS.relic.namedElite", false,
        "PROCS.relic.portalShards", false,
        "PROCS.relic.lootSlime", false,
        "PROCS.relic.rarityUpgrade", false,
        "PROCS.relic.duplicate", false,
        "PROCS.relic.tabletExtra", false,
        "PROFESSIONS.resurgence", false,
        "PROFESSIONS.fishFortune", false,
        "PROFESSIONS.lure", false
    };

    /** map: the minimap's display settings (not the marker filters, region filters or scan settings). */
    private static final Object[] MINIMAP = {
        "minimap.on", true,
        "minimap.size", 1,
        "minimap.coords", true,
        "minimap.zoom", 0,
        "minimap.layer", "auto",
        "minimap.opacity", 100,
        "minimap.ponds", true,
        "minimap.ores", true,
        "minimap.mobs", true,
        "minimap.players", true,
        "minimap.npcs", true,
        "minimap.chests", true
    };

    /** category -> key -> value (Integer, Boolean or String), in file order. */
    public static Map<String, Map<String, Object>> table() {
        Map<String, Map<String, Object>> t = new LinkedHashMap<>();
        put(t, "ui", new Object[] {"hudPreset", PRESET, "upgradePreview", true});
        put(t, "hud_offsets", HUD_OFFSETS);
        put(t, "hud_layout", HUD_LAYOUT);
        put(t, "map", MINIMAP);
        // New players get the map already (bundled data and map pack): they do not need to sample the world. Run
        // tracking is unaffected.
        put(t, "map", new Object[] {"advanced.pause_sampling", true});
        // The pending-chest markers and the region paint tool are for map makers: off for a new player.
        put(t, "map", new Object[] {"markers.chests.pending", false, "advanced.paint_tool", false});
        return t;
    }

    /** The run stats panel's switches (hud_layout) in file order: true = shown. */
    public static Map<String, Boolean> layout() {
        Map<String, Boolean> m = new LinkedHashMap<>();
        for (int i = 0; i < HUD_LAYOUT.length; i += 2) m.put((String) HUD_LAYOUT[i], (Boolean) HUD_LAYOUT[i + 1]);
        return m;
    }

    private static void put(Map<String, Map<String, Object>> t, String cat, Object[] kv) {
        Map<String, Object> m = t.computeIfAbsent(cat, k -> new LinkedHashMap<>());
        for (int i = 0; i < kv.length; i += 2) m.put((String) kv[i], kv[i + 1]);
    }

    private FreshDefaults() {}
}
