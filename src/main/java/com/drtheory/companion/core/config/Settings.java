package com.drtheory.companion.core.config;

import static com.drtheory.companion.core.config.Setting.bool;
import static com.drtheory.companion.core.config.Setting.decimal;
import static com.drtheory.companion.core.config.Setting.integer;
import static com.drtheory.companion.core.config.Setting.string;

import com.drtheory.companion.core.domain.ProcKind;
import com.drtheory.companion.core.domain.ProcPlace;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The settings table of config/drtcompanion.json: one {@link Setting} per typed key.
 */
public final class Settings {

    /** Modules (Settings tabs): switching one off acts as if all of its parts were off, without changing them (a gated setting answers false; {@link Setting#stored()} and CompanionConfig.raw() give the stored value). Telemetry = capture (Session.capturing()). */
    public static final Setting<Boolean> MODULE_HUD =
            bool("modules", "hud", true).resetOnMalformed();

    public static final Setting<Boolean> MODULE_CHATS =
            bool("modules", "chats", true).resetOnMalformed();
    public static final Setting<Boolean> MODULE_AUGMENT =
            bool("modules", "augment", true).resetOnMalformed();
    public static final Setting<Boolean> MODULE_ORBING =
            bool("modules", "orbing", true).resetOnMalformed();
    public static final Setting<Boolean> MODULE_SHOPPING =
            bool("modules", "shopping", true).resetOnMalformed();
    /** shopping.floatingFrames: the item frames floating over shops that hold flagged items (off hides them all and keeps them). */
    public static final Setting<Boolean> SHOP_FRAMES =
            bool("shopping", "floatingFrames", true).gatedBy(MODULE_SHOPPING);
    /** shopping.priceHelp: the lowest / median / highest price of similar items beside DR's "Price" dialog when stocking an item. */
    public static final Setting<Boolean> SHOP_PRICE_HELP =
            bool("shopping", "priceHelp", true).gatedBy(MODULE_SHOPPING);
    /** shopping.trackTrades: record the items you buy in player shops and the ones you sell, with the price and the other side. */
    public static final Setting<Boolean> SHOP_TRADES =
            bool("shopping", "trackTrades", true).gatedBy(MODULE_SHOPPING);
    /** shopping.flagPrices: the price drawn on each flagged item inside a shop. */
    public static final Setting<Boolean> SHOP_FLAG_PRICES =
            bool("shopping", "flagPrices", true).gatedBy(MODULE_SHOPPING);

    public static final Setting<Boolean> MODULE_PROTECTION =
            bool("modules", "protection", true).resetOnMalformed();
    /** protection.itemLock: nothing may change or destroy any item (orbs, scrolls, augments, imprints, scrapping) until it is turned off. */
    public static final Setting<Boolean> ITEM_LOCK =
            bool("protection", "itemLock", false).gatedBy(MODULE_PROTECTION);

    public static final Setting<Boolean> MODULE_WIKI =
            bool("modules", "wiki", true).resetOnMalformed();
    /**
     * modules.debug: the Debug module, off by default. Off, no capture stream writes (DebugStreams); the streams' own switches keep
     * their values. A file from 3.1.2 or older that had {@code capture.debugLogging} on starts with the module on ({@link #migrateDebugModule}).
     */
    public static final Setting<Boolean> MODULE_DEBUG =
            bool("modules", "debug", false).resetOnMalformed();
    /** debug.entities: entities.jsonl, every entity within {@link #DEBUG_RADIUS} (seen / changed / gone). */
    public static final Setting<Boolean> DEBUG_ENTITIES = bool("debug", "entities", true);
    /** debug.containers: containers.jsonl, every container screen with all slots. */
    public static final Setting<Boolean> DEBUG_CONTAINERS = bool("debug", "containers", true);
    /** debug.hud: hud.jsonl, the sidebar scoreboard, the tab list header / footer and the boss bars. */
    public static final Setting<Boolean> DEBUG_HUD = bool("debug", "hud", true);
    /** debug.actionBar: actionbar.jsonl, the action-bar lines. */
    public static final Setting<Boolean> DEBUG_ACTION_BAR = bool("debug", "actionBar", true);
    /** debug.dialogs: dialogs.jsonl, the server dialogs (smiths, Enchanter) with their widgets and clicks. */
    public static final Setting<Boolean> DEBUG_DIALOGS = bool("debug", "dialogs", true);
    /** debug.particles: the particle rows of particles.jsonl. */
    public static final Setting<Boolean> DEBUG_PARTICLES = bool("debug", "particles", true);
    /** debug.sounds: the sound rows of particles.jsonl. */
    public static final Setting<Boolean> DEBUG_SOUNDS = bool("debug", "sounds", true);
    /** debug.probes: the vault particle, chest probe, chest state and unknown fish variant rows of particles.jsonl. */
    public static final Setting<Boolean> DEBUG_PROBES = bool("debug", "probes", true);
    /** debug.channels: channels.jsonl, the plugin channels the server sends. */
    public static final Setting<Boolean> DEBUG_CHANNELS = bool("debug", "channels", true);
    /** debug.perf: perf.jsonl, the map's per-subsystem timings (and the timing line on the map screen). */
    public static final Setting<Boolean> DEBUG_PERF = bool("debug", "perf", true);
    /** debug.events: the notes other features add to hud.jsonl (off-hand state, hot zones, map clicks, unknown ores, spawn checks). */
    public static final Setting<Boolean> DEBUG_EVENTS = bool("debug", "events", true);

    /** Capture is passive and on by default: the whole point is to catch real drops. */
    public static final Setting<Boolean> CAPTURE_ON_START = bool("capture", "captureOnStart", true);
    /** After joining / respawning / changing world, items that appear within this many ticks are the server re-sending the existing inventory, not drops. They are logged as "baseline". */
    public static final Setting<Integer> BASELINE_GRACE_TICKS = integer("capture", "baselineGraceTicks", 60);
    /** A pickup packet is matched to an inventory change at most this many ticks later. */
    public static final Setting<Integer> PICKUP_MATCH_TICKS = integer("capture", "pickupMatchTicks", 60);
    /** Log count increases of items with no dupe id (gems, orbs, scrolls, food...). */
    public static final Setting<Boolean> LOG_STACKABLES = bool("capture", "logStackables", true);
    /** Log a light "removed" row when a dupe-tracked item leaves the inventory. */
    public static final Setting<Boolean> LOG_REMOVALS = bool("capture", "logRemovals", true);
    /** Track entities you hit, and log their death to kills.jsonl (drop-rate denominator). */
    public static final Setting<Boolean> TRACK_KILLS = bool("capture", "trackKills", true);
    /** Seconds after your last hit during which an entity's death still counts as your kill. */
    public static final Setting<Integer> KILL_TRACK_SECONDS = integer("capture", "killTrackSeconds", 20);
    /** Chat lines received in the last N seconds are attached to each acquisition as context. */
    public static final Setting<Integer> CHAT_CONTEXT_SECONDS = integer("capture", "chatContextSeconds", 5);

    public static final Setting<Integer> CHAT_CONTEXT_MAX_LINES = integer("capture", "chatContextMaxLines", 6);
    public static final Setting<Integer> AUTOSAVE_SECONDS = integer("capture", "autosaveSeconds", 15);
    /** Write every SYSTEM / CHAT line (not the action bar) to chat.jsonl, for discovering new message patterns. */
    public static final Setting<Boolean> LOG_CHAT = bool("capture", "logChat", true);
    /** The 3.1.2 single switch, kept in the file for a rollback and no longer read: the Debug module ({@link #MODULE_DEBUG}) mirrors it. */
    public static final Setting<Boolean> DEBUG_LOGGING = bool("capture", "debugLogging", false);
    /** Radius (blocks) for debug entity logging. */
    public static final Setting<Integer> DEBUG_RADIUS = integer("capture", "debugRadius", 48, 8, 256);
    /** Debug sessions older than {@link #DEBUG_KEEP_DAYS} days are deleted when the game starts (the open session never). */
    public static final Setting<Boolean> DEBUG_PRUNE_AUTO = bool("capture", "debugPruneAuto", true);
    /** The age in days from which a debug session is old: used by the launch clean-up and the "delete older than N days" button in Settings. */
    public static final Setting<Integer> DEBUG_KEEP_DAYS = integer("capture", "debugKeepDays", 7, 1, 365);
    /** The most the debug sessions may take together, in MB: when they pass it the oldest closed sessions are deleted (never the open one); 0 = no cap. */
    public static final Setting<Integer> DEBUG_MAX_MB = integer("capture", "debugMaxMb", 2048, 0, 1_000_000);
    /** Closed day and debug logs older than two days are compressed to {@code .jsonl.gz} when the game starts (every reader opens either form). */
    public static final Setting<Boolean> COMPRESS_LOGS = bool("capture", "compressLogs", true);
    /** Print a one-line chat confirmation for every captured acquisition (handy while testing). */
    public static final Setting<Boolean> CHAT_ON_ACQUIRE = bool("ui", "chatOnAcquire", true);

    public static final Setting<Boolean> HUD_ENABLED = bool("ui", "hudEnabled", true);
    /** HUD corner: TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT. */
    public static final Setting<String> HUD_CORNER = string("ui", "hudCorner", "TOP_RIGHT");
    /** Gap (scaled px) between the HUD and the screen edges. */
    public static final Setting<Integer> HUD_MARGIN = integer("ui", "hudMargin", 8);
    /** HUD scale (0.5 - 2.0) relative to the GUI scale. */
    public static final Setting<Float> HUD_SCALE = decimal("ui", "hudScale", 1.0F);
    /** Show pop-up toasts for new drops and mythic procs. */
    public static final Setting<Boolean> HUD_TOASTS =
            bool("ui", "hudToasts", true).gatedBy(MODULE_HUD);
    /** Container slots: tier-coloured fill + rarity-coloured outline. */
    public static final Setting<Boolean> SLOT_OVERLAY =
            bool("ui", "slotOverlay", true).gatedBy(MODULE_HUD);
    /** Armour / shield durability % right of the hotbar. */
    public static final Setting<Boolean> GEAR_HUD = bool("ui", "gearHud", true).gatedBy(MODULE_HUD);
    /** Gem pouch "held/capacity" right of the hotbar. */
    public static final Setting<Boolean> POUCH_HUD =
            bool("ui", "pouchHud", true).gatedBy(MODULE_HUD);
    /** Ore counter (every ore item in the inventory) right of the hotbar, beside the gem pouch. */
    public static final Setting<Boolean> ORE_HUD = bool("ui", "oreHud", true).gatedBy(MODULE_HUD);
    /** Drop counter (weapons and armour in the inventory, not worn, not in hotbar slot 1) right of the hotbar. */
    public static final Setting<Boolean> DROP_HUD = bool("ui", "dropHud", true).gatedBy(MODULE_HUD);
    /** Energy crescents around the crosshair. */
    public static final Setting<Boolean> ENERGY_HUD =
            bool("ui", "energyHud", true).gatedBy(MODULE_HUD);
    /** DR boss bars (quest, player Lv/HP/XP, named elite, rift, gateway) restyled as vertical bars. */
    public static final Setting<Boolean> RESTYLE_BOSS_BARS =
            bool("ui", "restyleBossBars", true).gatedBy(MODULE_HUD);
    /** Hotbar + off-hand as a WoW-style action bar under the crescents (replaces the vanilla hotbar). */
    public static final Setting<Boolean> RESTYLE_HOTBAR =
            bool("ui", "restyleHotbar", true).gatedBy(MODULE_HUD);
    /** Hide vanilla hearts, hunger, XP bar and level (DR doesn't use them; HP / XP / hunger are in the DRT frame). */
    public static final Setting<Boolean> HIDE_VANILLA_STATUS =
            bool("ui", "hideVanillaStatus", true).gatedBy(MODULE_HUD);
    /** "Dash [6s]" / "PvM Combat: [1s]" action-bar timers as bars under the crosshair. */
    public static final Setting<Boolean> ABILITY_BARS =
            bool("ui", "abilityBars", true).gatedBy(MODULE_HUD);
    /** Big "EAT" indicator above the crosshair at 10 food or below. */
    public static final Setting<Boolean> FOOD_WARNING =
            bool("ui", "foodWarning", true).gatedBy(MODULE_HUD);
    /** Held weapon / tool card (top left) and the hearthstone tracker. */
    public static final Setting<Boolean> WEAPON_HUD =
            bool("ui", "weaponHud", true).gatedBy(MODULE_HUD);

    public static final Setting<Boolean> HEARTH_HUD =
            bool("ui", "hearthHud", true).gatedBy(MODULE_HUD);
    /** Fish glow white while holding a fishing spear / rod. */
    public static final Setting<Boolean> FISH_GLOW =
            bool("ui", "fishGlow", true).gatedBy(MODULE_HUD);
    /** Yellowish screen edges below 30 % HP, reddish below 10 %. */
    public static final Setting<Boolean> LOW_HP_TINT =
            bool("ui", "lowHpTint", true).gatedBy(MODULE_HUD);
    /** Objectives: DR's separate bars (the first three) go back to DR's own display when off; the others hide that part of DRT's panel only. */
    /** Named elite spawn progress bar: off = DR's own bar. */
    public static final Setting<Boolean> OBJ_SPAWN_PROGRESS =
            bool("ui", "objSpawnProgress", true).gatedBy(MODULE_HUD);
    /** Elite enemy cards (the boss health frame): off = DR's own card. */
    public static final Setting<Boolean> OBJ_ELITE_CARDS =
            bool("ui", "objEliteCards", true).gatedBy(MODULE_HUD);
    /** Quest cards: off = DR's own quest bar. */
    public static final Setting<Boolean> OBJ_QUEST_CARDS =
            bool("ui", "objQuestCards", true).gatedBy(MODULE_HUD);
    /** Headhunter in DRT's objectives panel: off hides only that part. */
    public static final Setting<Boolean> OBJ_HEADHUNTER =
            bool("ui", "objHeadhunter", true).gatedBy(MODULE_HUD);
    /** Hot Zone in DRT's objectives panel. */
    public static final Setting<Boolean> OBJ_HOT_ZONE =
            bool("ui", "objHotZone", true).gatedBy(MODULE_HUD);
    /** The mod's own Tierlock entry in the objectives panel: next tier, its unlock countdown, dungeon and level. */
    public static final Setting<Boolean> OBJ_TIERLOCK =
            bool("ui", "objTierlock", true).gatedBy(MODULE_HUD);
    /** Dungeon in DRT's objectives panel. */
    public static final Setting<Boolean> OBJ_DUNGEON =
            bool("ui", "objDungeon", true).gatedBy(MODULE_HUD);
    /** Conquest in DRT's objectives panel. */
    public static final Setting<Boolean> OBJ_CONQUEST =
            bool("ui", "objConquest", true).gatedBy(MODULE_HUD);
    /** Rift in DRT's objectives panel. */
    public static final Setting<Boolean> OBJ_RIFT = bool("ui", "objRift", true).gatedBy(MODULE_HUD);
    /** Infernal Gateway in DRT's objectives panel. */
    public static final Setting<Boolean> OBJ_GATEWAY =
            bool("ui", "objGateway", true).gatedBy(MODULE_HUD);
    /** Named elites in DRT's objectives panel. */
    public static final Setting<Boolean> OBJ_NAMED_ELITE =
            bool("ui", "objNamedElite", true).gatedBy(MODULE_HUD);
    /** map.deathWaypoint: a waypoint with a skeleton skull where the player died (not in dungeons). */
    public static final Setting<Boolean> DEATH_WAYPOINT = bool("map", "deathWaypoint", true);
    /** map.riftWaypoints: a waypoint at each rift tear DR announces (the place's hover holds the coordinates). */
    public static final Setting<Boolean> RIFT_WAYPOINTS = bool("map", "riftWaypoints", true);
    /** map.gatewayWaypoints: the same for infernal gateways. */
    public static final Setting<Boolean> GATEWAY_WAYPOINTS = bool("map", "gatewayWaypoints", true);
    /** map.eventMinTier: rifts and gateways below this tier get no waypoint (size Lesser 1, Greater 2, Grand 3, Exceptional 4, Exquisite 5). */
    public static final Setting<Integer> EVENT_MIN_TIER = integer("map", "eventMinTier", 1, 1, 5);
    /** map.compassLetters: N, E, S, W on the minimap frame and the full map's edges. */
    public static final Setting<Boolean> MAP_COMPASS = bool("map", "compassLetters", true);
    /** map.packWarning: a chat line on the first join of a launch, and a banner on the map screen, while the map pack is missing. */
    public static final Setting<Boolean> MAP_PACK_WARNING = bool("map", "packWarning", true);
    /** map.moveWithMap: the movement keys work while the full map is open; it fades to 25 % while you move and its clicks go to the world. */
    public static final Setting<Boolean> MAP_MOVE = bool("map", "moveWithMap", true);
    /** map.routesOnMinimap: the saved routes (the full map's Routes tool) are drawn on the minimap too. */
    public static final Setting<Boolean> MAP_ROUTES_MINI = bool("map", "routesOnMinimap", true);
    /** map.eliteDrops: a named-elite marker's tooltip lists the elite's drops (stats while Shift is held). */
    public static final Setting<Boolean> MAP_ELITE_DROPS = bool("map", "eliteDrops", true);
    /** Steady green screen edges below 30 % energy, deeper as energy falls (HP's tint wins when both are low). */
    public static final Setting<Boolean> LOW_ENERGY_TINT =
            bool("ui", "lowEnergyTint", true).gatedBy(MODULE_HUD);
    /** "Ready" icons (ability, double jump) with their keys, under the crosshair crescents. */
    public static final Setting<Boolean> READY_HUD =
            bool("ui", "readyHud", true).gatedBy(MODULE_HUD);
    /** Mob health frame next to the HP frame; hides DR's health line under mob nameplates. */
    public static final Setting<Boolean> MOB_HEALTH_HUD =
            bool("ui", "mobHealthHud", true).gatedBy(MODULE_HUD);
    /** Party members' names purple and guild members' cyan (lawful names; DR's plate and the cards). */
    public static final Setting<Boolean> PARTY_NAME_COLOURS =
            bool("ui", "partyNameColours", true).gatedBy(MODULE_HUD);
    /** In PvP combat party and guild members get no card and no DR plate, only their coloured name. */
    public static final Setting<Boolean> LIGHT_PVP_NAMES =
            bool("ui", "lightPvpNames", true).gatedBy(MODULE_HUD);
    /** Headhunter coins (yours and the guild's) in the Headhunter objective. */
    public static final Setting<Boolean> HEADHUNTER_COINS =
            bool("ui", "headhunterCoins", true).gatedBy(MODULE_HUD);
    /** Death messages: one line of banter in the middle of your own screen when you die (never sent to chat). */
    public static final Setting<Boolean> DEATH_MESSAGES = bool("ui", "deathMessages", true);
    /** The Dry tab (beside Combat): kills since your last gear drop per tier, tier and rarity, named elite and dungeon mythic roll. Off: it counts nothing and the tab is hidden. */
    public static final Setting<Boolean> DRY_TRACKER = bool("ui", "dryTracker", true);
    /** The refinery timers (orbs, ore): the HUD element that shows the player's divinity / reforge refinement and the stored ore. */
    public static final Setting<Boolean> REFINERY_HUD =
            bool("ui", "refineryHud", true).gatedBy(MODULE_HUD);
    /** The stored ore of the Village Refinery (and the smelting time, once measured) in the refinery element. */
    public static final Setting<Boolean> REFINERY_ORES =
            bool("ui", "refineryOres", true).gatedBy(MODULE_HUD);
    /** A note in the DRT chat when an orb refinement of yours is ready. */
    public static final Setting<Boolean> REFINERY_CHAT = bool("ui", "refineryChat", true);
    /** Roll quality (% of each stat's range) on item tooltips. */
    public static final Setting<Boolean> QUALITY_ROLL = bool("ui", "qualityRoll", true);
    /** The item's custom data (NBT) under its tooltip while Alt is held. */
    public static final Setting<Boolean> NBT_TOOLTIP = bool("ui", "nbtTooltip", false);
    /** The gear item one level higher, at +1 and at +3 enchant, beside its tooltip while Shift is held. */
    public static final Setting<Boolean> UPGRADE_PREVIEW = bool("ui", "upgradePreview", false);
    /** Size of the health cards over mobs / players, in % (75–200). */
    public static final Setting<Integer> PLATE_SCALE = integer("ui", "plateScale", 100, 75, 200);
    /** DR's party frames / objectives panel restyled; DPS meters; crossbow bolts next to slot 9. */
    public static final Setting<Boolean> PARTY_HUD =
            bool("ui", "partyHud", true).gatedBy(MODULE_HUD);

    public static final Setting<Boolean> OBJECTIVES_HUD =
            bool("ui", "objectivesHud", true).gatedBy(MODULE_HUD);
    public static final Setting<Boolean> DPS_HUD = bool("ui", "dpsHud", true).gatedBy(MODULE_HUD);
    /**
     * Beta: how much the combat HUD says. {@code basic} (default): each DPS meter shows its DPS and median hit; {@code full}: the meter's
     * total and the estimate, proc, weapon-split and PvP lines under it. Replaces the 3.1.1 switch {@code combatLines} (on is {@code full});
     * a file that has only the old key is read as that (see {@link #migrateCombatDetail}).
     */
    public static final Setting<String> COMBAT_DETAIL = string("ui", "combatDetail", "basic");
    /** Beta: count a proc from its sound when DR's combat message for it is off in /toggles (the accuracy sound always counts). */
    public static final Setting<Boolean> COMBAT_SOUNDS = bool("ui", "combatSounds", false);
    /** Beta: combat records are kept until the player clears them; off = records that ended over 7 days ago are deleted. */
    public static final Setting<Boolean> COMBAT_KEEP = bool("ui", "combatKeep", false);

    public static final Setting<Boolean> CROSSBOW_HUD =
            bool("ui", "crossbowHud", true).gatedBy(MODULE_HUD);
    /** Hide vanilla's off-hand slot beside hotbar slot 1 while the off hand holds a crossbow (DR keeps it there; the crossbow HUD shows it instead). */
    public static final Setting<Boolean> HIDE_OFFHAND_CROSSBOW =
            bool("ui", "hideOffhandCrossbow", true).gatedBy(MODULE_HUD);
    /** XP + food bars under the HP bar in the frame (the centred low-food bar has its own switch). */
    public static final Setting<Boolean> FRAME_XP = bool("ui", "frameXp", true);

    public static final Setting<Boolean> FRAME_FOOD = bool("ui", "frameFood", true);
    /** Potion charges next to slot 8; mount HP / jump bars while riding. */
    public static final Setting<Boolean> POTION_HUD =
            bool("ui", "potionHud", true).gatedBy(MODULE_HUD);

    public static final Setting<Boolean> MOUNT_HUD =
            bool("ui", "mountHud", true).gatedBy(MODULE_HUD);
    /** Alignment / coordinates line, trinket HUDs, parchment mini quests, durability pop. */
    public static final Setting<Boolean> SHOW_COORDS = bool("ui", "showCoords", true);

    public static final Setting<Boolean> TRINKET_HUD =
            bool("ui", "trinketHud", true).gatedBy(MODULE_HUD);
    public static final Setting<Boolean> MINI_QUESTS =
            bool("ui", "miniQuests", true).gatedBy(MODULE_HUD);
    public static final Setting<Boolean> DURABILITY_POP =
            bool("ui", "durabilityPop", true).gatedBy(MODULE_HUD);
    /** Dedicated chat sections: the mod's own lines / DR's EXP lines leave the main chat. */
    public static final Setting<Boolean> CHAT_SECTION_DRT =
            bool("ui", "chatSectionDrt", true).gatedBy(MODULE_CHATS);

    public static final Setting<Boolean> CHAT_SECTION_EXP =
            bool("ui", "chatSectionExp", true).gatedBy(MODULE_CHATS);
    /** DR's damage lines ("611 DMG -> X", "-5 HP (X)") and combat notices ("* CRIT *") in their own DMG section. */
    public static final Setting<Boolean> CHAT_SECTION_DMG =
            bool("ui", "chatSectionDmg", true).gatedBy(MODULE_CHATS);
    /** Guild chat ("<TAG> …", any guild) in its own window above the classic chat. */
    public static final Setting<Boolean> CHAT_SECTION_GUILD =
            bool("ui", "chatSectionGuild", true).gatedBy(MODULE_CHATS);
    /** Keep the main chat and the guild section until the player clears them; off = days older than 7 are deleted. */
    public static final Setting<Boolean> CHAT_KEEP_HISTORY = bool("ui", "chatKeepHistory", false);
    /** A timestamp ("[14:05]", grey) in front of every chat line: the main chat and the DRT, DMG, EXP and guild sections. */
    public static final Setting<Boolean> CHAT_TIMESTAMPS =
            bool("ui", "chatTimestamps", true).gatedBy(MODULE_CHATS);
    /** The timestamps show seconds too ("[14:05:09]"). */
    public static final Setting<Boolean> CHAT_TIMESTAMP_SECONDS = bool("ui", "chatTimestampSeconds", false);
    /** A coloured tag ("<l>", "<gl>", "<g>", "<p>") in front of the typed text in the chat input: the channel a message goes to. */
    public static final Setting<Boolean> CHAT_CHANNEL_TAG =
            bool("ui", "chatChannelTag", true).gatedBy(MODULE_CHATS);
    /** effects.soundItemFind: a sound when DR prints an Item Find proc. */
    public static final Setting<Boolean> PROC_SOUND_ITEM_FIND = bool("effects", "soundItemFind", true);
    /** effects.soundGemFind: off by default, Gem Find procs are by far the most frequent. */
    public static final Setting<Boolean> PROC_SOUND_GEM_FIND = bool("effects", "soundGemFind", false);
    /** effects.soundKeyFind: a sound on a Key Find proc (vault key or key fragment). */
    public static final Setting<Boolean> PROC_SOUND_KEY_FIND = bool("effects", "soundKeyFind", true);
    /** effects.soundLootBuff: a sound when a player's Loot Buff gives you a drop. */
    public static final Setting<Boolean> PROC_SOUND_LOOT_BUFF = bool("effects", "soundLootBuff", true);
    /** effects.soundFile<Kind>: a file of config/drtcompanion/sounds/ (.ogg or .wav) that replaces the bundled sound; empty = the bundled sound. */
    public static final Setting<String> PROC_SOUND_FILE_ITEM_FIND = string("effects", "soundFileItemFind", "");

    public static final Setting<String> PROC_SOUND_FILE_GEM_FIND = string("effects", "soundFileGemFind", "");
    public static final Setting<String> PROC_SOUND_FILE_KEY_FIND = string("effects", "soundFileKeyFind", "");
    public static final Setting<String> PROC_SOUND_FILE_LOOT_BUFF = string("effects", "soundFileLootBuff", "");
    /** effects.itemFindTitle: "Item Find!" in the middle of the screen for about 1.5 s, in the drop's rarity colour. */
    public static final Setting<Boolean> PROC_ITEM_FIND_TITLE =
            bool("effects", "itemFindTitle", true).gatedBy(MODULE_HUD);
    /** effects.lineItemFind: where DR's Item Find line goes: "main", "drt" or "hidden". */
    public static final Setting<String> PROC_LINE_ITEM_FIND = string("effects", "lineItemFind", "main");

    public static final Setting<String> PROC_LINE_GEM_FIND = string("effects", "lineGemFind", "main");
    public static final Setting<String> PROC_LINE_KEY_FIND = string("effects", "lineKeyFind", "main");
    public static final Setting<String> PROC_LINE_LOOT_BUFF = string("effects", "lineLootBuff", "main");
    /** Party / alignment bonus and relic modifier lines. */
    public static final Setting<String> PROC_LINE_OTHER = string("effects", "lineOther", "main");

    /** The sound switch of a proc kind (null for a kind without a sound). */
    public static Setting<Boolean> procSound(ProcKind k) {
        return switch (k) {
            case ITEM_FIND -> PROC_SOUND_ITEM_FIND;
            case GEM_FIND -> PROC_SOUND_GEM_FIND;
            case KEY_FIND -> PROC_SOUND_KEY_FIND;
            case LOOT_BUFF -> PROC_SOUND_LOOT_BUFF;
            case OTHER -> null;
        };
    }

    /** The custom sound file setting of a proc kind (null for a kind without a sound). */
    public static Setting<String> procSoundFile(ProcKind k) {
        return switch (k) {
            case ITEM_FIND -> PROC_SOUND_FILE_ITEM_FIND;
            case GEM_FIND -> PROC_SOUND_FILE_GEM_FIND;
            case KEY_FIND -> PROC_SOUND_FILE_KEY_FIND;
            case LOOT_BUFF -> PROC_SOUND_FILE_LOOT_BUFF;
            case OTHER -> null;
        };
    }

    /** The "where does DR's line go" setting of a proc kind. */
    public static Setting<String> procLine(ProcKind k) {
        return switch (k) {
            case ITEM_FIND -> PROC_LINE_ITEM_FIND;
            case GEM_FIND -> PROC_LINE_GEM_FIND;
            case KEY_FIND -> PROC_LINE_KEY_FIND;
            case LOOT_BUFF -> PROC_LINE_LOOT_BUFF;
            case OTHER -> PROC_LINE_OTHER;
        };
    }

    /** Where DR's line of this proc kind goes now: the main chat when the Chats module is off. */
    public static ProcPlace procPlace(ProcKind k) {
        return MODULE_CHATS.get() ? ProcPlace.parse(procLine(k).get()) : ProcPlace.MAIN;
    }

    /** The "old item -> new item" line DR prints when gear changes, and the stat lines under it, leave the main chat (still logged and parsed). */
    public static final Setting<Boolean> HIDE_EQUIP_LINES =
            bool("ui", "hideEquipLines", true).gatedBy(MODULE_CHATS);
    /** Vanilla's held-item name above the hotbar is not drawn. */
    public static final Setting<Boolean> HIDE_HELD_NAME =
            bool("ui", "hideHeldName", true).gatedBy(MODULE_HUD);
    /** Slots 6–7 as their own vertical pair (off: they stay in the action bar; 8–9 are always apart). */
    public static final Setting<Boolean> DETACH_67 = bool("ui", "detach67", false);
    /** Start / end runs from DR's zone banners (leave safe zone = start, enter safe zone = end). */
    public static final Setting<Boolean> AUTO_RUNS = bool("runs", "autoRuns", true);
    /** Start a run named after the dungeon when you enter one (and no run is active); it ends with the dungeon. */
    public static final Setting<Boolean> DUNGEON_RUNS = bool("runs", "dungeonRuns", true);
    /** Start a run named after the conquest when you enter its world (and no run of yours is active); it ends with the conquest. */
    public static final Setting<Boolean> CONQUEST_RUNS = bool("runs", "conquestRuns", true);
    /** Name a run the mod started by what it was mostly about when it ends ("Farming #3", "Mining & Farming #1"). */
    public static final Setting<Boolean> NAME_RUNS = bool("runs", "nameRuns", true);
    /** Region lines containing any of these words are SAFE places that show only a popup, not a chat banner (Trollsbane / Lazy Skeleton Tavern, capture 6). Comma-separated, case-insensitive. */
    public static final Setting<String> SAFE_REGION_KEYWORDS = string("runs", "safeRegionKeywords", "Tavern");
    /** An interrupted run (crash, force-close, relog, shard change) is resumed if you are back within this. */
    public static final Setting<Integer> RUN_RESUME_MINUTES = integer("runs", "runResumeMinutes", 10);
    /** Items picked up within this many blocks of a normal chest opened in the last 60 s count as chest loot. */
    public static final Setting<Integer> CHEST_LOOT_RADIUS = integer("runs", "chestLootRadius", 4);
    /** A dupe item whose origin timestamp is older than this is an old item picked back up, not a new drop. Real drops in capture 2 were 0.5-5 s old at pickup. */
    public static final Setting<Integer> FRESH_DROP_MAX_AGE_SECONDS = integer("runs", "freshDropMaxAgeSeconds", 300);
    /** Map: when the cave and height-band layers are scanned: "auto" (underground or in Avalon City), "always", "never". */
    public static final Setting<String> MAP_CAVES = string("map", "caves", "auto");
    /** map.scan.budgetMs: average milliseconds per client tick the map's chunk scanning may use (debt of a long chunk is paid back by skipping ticks). */
    public static final Setting<Integer> MAP_SCAN_BUDGET_MS = integer("map", "scan.budgetMs", 2, 1, 20);
    /** map.scan.captureBudgetMs: while a capture is active it gets this budget of its own (default 6), on top of the live one. */
    public static final Setting<Integer> MAP_SCAN_CAPTURE_BUDGET_MS = integer("map", "scan.captureBudgetMs", 6, 1, 30);
    /** map.scan.threads: background threads for saving the observation files (one writer per file, so order is kept). */
    public static final Setting<Integer> MAP_SCAN_THREADS = integer("map", "scan.threads", 1, 1, 4);

    /** map.mmNames: the minimap's player names, "off", "tab" (while the player-list key is held) or "always". */
    public static final Setting<String> MAP_NAMES = string("map", "mmNames", "tab");

    /** Every setting in the order the file has always been read (a fresh file gets its keys in this order). */
    private static final List<Setting<?>> SYNC_ORDER = List.of(
            CAPTURE_ON_START,
            BASELINE_GRACE_TICKS,
            PICKUP_MATCH_TICKS,
            LOG_STACKABLES,
            LOG_REMOVALS,
            TRACK_KILLS,
            KILL_TRACK_SECONDS,
            CHAT_CONTEXT_SECONDS,
            CHAT_CONTEXT_MAX_LINES,
            AUTOSAVE_SECONDS,
            LOG_CHAT,
            DEBUG_LOGGING,
            DEBUG_RADIUS,
            CHAT_ON_ACQUIRE,
            HUD_ENABLED,
            HUD_CORNER,
            HUD_MARGIN,
            HUD_SCALE,
            HUD_TOASTS,
            SLOT_OVERLAY,
            GEAR_HUD,
            POUCH_HUD,
            ORE_HUD,
            DROP_HUD,
            ENERGY_HUD,
            RESTYLE_BOSS_BARS,
            RESTYLE_HOTBAR,
            HIDE_VANILLA_STATUS,
            ABILITY_BARS,
            FOOD_WARNING,
            WEAPON_HUD,
            HEARTH_HUD,
            FISH_GLOW,
            LOW_HP_TINT,
            MOB_HEALTH_HUD,
            PARTY_NAME_COLOURS,
            LIGHT_PVP_NAMES,
            HEADHUNTER_COINS,
            QUALITY_ROLL,
            NBT_TOOLTIP,
            UPGRADE_PREVIEW,
            PLATE_SCALE,
            PARTY_HUD,
            OBJECTIVES_HUD,
            DPS_HUD,
            COMBAT_DETAIL,
            COMBAT_SOUNDS,
            COMBAT_KEEP,
            CROSSBOW_HUD,
            HIDE_OFFHAND_CROSSBOW,
            FRAME_XP,
            FRAME_FOOD,
            POTION_HUD,
            MOUNT_HUD,
            SHOW_COORDS,
            TRINKET_HUD,
            MINI_QUESTS,
            DURABILITY_POP,
            CHAT_SECTION_DRT,
            CHAT_SECTION_EXP,
            CHAT_SECTION_DMG,
            CHAT_SECTION_GUILD,
            HIDE_EQUIP_LINES,
            CHAT_KEEP_HISTORY,
            CHAT_TIMESTAMPS,
            CHAT_TIMESTAMP_SECONDS,
            CHAT_CHANNEL_TAG,
            PROC_SOUND_ITEM_FIND,
            PROC_SOUND_GEM_FIND,
            PROC_SOUND_KEY_FIND,
            PROC_SOUND_LOOT_BUFF,
            PROC_SOUND_FILE_ITEM_FIND,
            PROC_SOUND_FILE_GEM_FIND,
            PROC_SOUND_FILE_KEY_FIND,
            PROC_SOUND_FILE_LOOT_BUFF,
            PROC_ITEM_FIND_TITLE,
            PROC_LINE_ITEM_FIND,
            PROC_LINE_GEM_FIND,
            PROC_LINE_KEY_FIND,
            PROC_LINE_LOOT_BUFF,
            PROC_LINE_OTHER,
            HIDE_HELD_NAME,
            DETACH_67,
            AUTO_RUNS,
            DUNGEON_RUNS,
            CONQUEST_RUNS,
            NAME_RUNS,
            SAFE_REGION_KEYWORDS,
            RUN_RESUME_MINUTES,
            CHEST_LOOT_RADIUS,
            FRESH_DROP_MAX_AGE_SECONDS,
            MODULE_HUD,
            MODULE_CHATS,
            MODULE_AUGMENT,
            MODULE_ORBING,
            MODULE_SHOPPING,
            SHOP_FRAMES,
            SHOP_PRICE_HELP,
            SHOP_TRADES,
            SHOP_FLAG_PRICES,
            MODULE_PROTECTION,
            ITEM_LOCK,
            MODULE_WIKI,
            MODULE_DEBUG,
            MAP_CAVES,
            MAP_SCAN_BUDGET_MS,
            MAP_SCAN_CAPTURE_BUDGET_MS,
            MAP_SCAN_THREADS,
            DEBUG_PRUNE_AUTO,
            DEBUG_KEEP_DAYS,
            DEBUG_MAX_MB,
            COMPRESS_LOGS,
            MAP_NAMES,
            READY_HUD,
            LOW_ENERGY_TINT,
            DEATH_WAYPOINT,
            RIFT_WAYPOINTS,
            GATEWAY_WAYPOINTS,
            EVENT_MIN_TIER,
            MAP_COMPASS,
            MAP_PACK_WARNING,
            MAP_MOVE,
            MAP_ROUTES_MINI,
            MAP_ELITE_DROPS,
            OBJ_SPAWN_PROGRESS,
            OBJ_ELITE_CARDS,
            OBJ_QUEST_CARDS,
            OBJ_HEADHUNTER,
            OBJ_HOT_ZONE,
            OBJ_DUNGEON,
            OBJ_CONQUEST,
            OBJ_RIFT,
            OBJ_GATEWAY,
            OBJ_TIERLOCK,
            OBJ_NAMED_ELITE,
            DEATH_MESSAGES,
            DRY_TRACKER,
            REFINERY_HUD,
            REFINERY_ORES,
            REFINERY_CHAT,
            DEBUG_ENTITIES,
            DEBUG_CONTAINERS,
            DEBUG_HUD,
            DEBUG_ACTION_BAR,
            DEBUG_DIALOGS,
            DEBUG_PARTICLES,
            DEBUG_SOUNDS,
            DEBUG_PROBES,
            DEBUG_CHANNELS,
            DEBUG_PERF,
            DEBUG_EVENTS);

    /** (Re)reads every setting from the config's JSON; missing keys get the current value written back. */
    /** Every setting, in the order the file has always been read. */
    public static List<Setting<?>> all() {
        return SYNC_ORDER;
    }

    static void syncAll() {
        migrateCombatDetail();
        migrateDebugModule();
        for (Setting<?> s : SYNC_ORDER) s.sync();
    }

    /** A file with the 3.1.1 {@code ui.combatLines} and no {@code ui.combatDetail}: on is "full", off is "basic". The old key stays. */
    static void migrateCombatDetail() {
        com.google.gson.JsonObject ui = CompanionConfig.cat("ui");
        if (ui.has("combatDetail") || !ui.has("combatLines")) return;
        try {
            ui.addProperty("combatDetail", ui.get("combatLines").getAsBoolean() ? "full" : "basic");
        } catch (RuntimeException notABoolean) {
            // an old switch that is not a boolean never counted: the default stays
        }
    }

    /**
     * A file with {@code capture.debugLogging} on and no {@code modules.debug}: the Debug module starts on (every stream defaults on, so
     * capture is what it was). A file with it off, or none, leaves the module at its default (off). The old key stays, and
     * {@code SettingsActions} keeps it equal to the module switch, so an older jar reads what the player chose.
     */
    static void migrateDebugModule() {
        com.google.gson.JsonObject capture = CompanionConfig.cat("capture");
        if (!capture.has("debugLogging")) return;
        try {
            if (!capture.get("debugLogging").getAsBoolean()) return;
        } catch (RuntimeException notABoolean) {
            return; // an old switch that is not a boolean never counted: the module stays off
        }
        com.google.gson.JsonObject modules =
                CompanionConfig.cat("modules"); // only now: a fresh file keeps its category order
        if (!modules.has("debug")) modules.addProperty("debug", true);
    }

    /** Whether the combat HUD shows the full detail. */
    public static boolean combatFull() {
        return "full".equals(COMBAT_DETAIL.get());
    }

    /** The values as they are now, to put back with {@link #restore} (tests that load a config). */
    static Map<Setting<?>, Object> snapshot() {
        Map<Setting<?>, Object> out = new LinkedHashMap<>();
        for (Setting<?> s : SYNC_ORDER) out.put(s, s.stored());
        return out;
    }

    static void restore(Map<Setting<?>, Object> saved) {
        saved.forEach(Setting::restore);
    }

    private Settings() {}
}
