package com.drtheory.companion.app.menu;

import com.drtheory.companion.core.config.Setting;
import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.core.domain.ProcKind;
import com.drtheory.companion.core.io.Lang;
import com.drtheory.companion.core.sound.CustomSounds;
import com.drtheory.companion.feature.debug.DebugStreams;
import com.drtheory.companion.feature.hud.StatPanel;
import com.drtheory.companion.feature.map.AdvancedMapSettings;
import com.drtheory.companion.feature.map.view.MapLayerToggles;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The rows of the Settings screen: one tab per module, each with its master switch and its rows (data only). */
final class SettingsTable {

    private SettingsTable() {}

    /** kind 0 group header, 1 option (label + description), 2 stats section, 3 stats cell, 4 module master switch,
     *  5 percentage stepper (left click up, right click down; key = config "ui" int), 6 debug session (key = folder name,
     *  delete at the right, two clicks), 7 note line, 8 text choice (click: next, right-click: previous; key "mapCaves"), 9 minimap choice
     *  (same clicks; key mmSize / mmZoom / mmLayer / mmOpacity, see MiniMapConfig), 11 Orbing number choice (key reforgeMin / divinityMin cycle 0 / 15 / 30 %, defaultLimit steps; config section "orbing"), 10 HUD element visibility (same clicks; key = the HudPos
     *  element id: Always / Only chat / Preview), 21 debug entity radius stepper (click +8, right-click -8, Shift 4x; config capture.debugRadius),
     *  12 debug session age stepper (click +1, right-click -1, Shift 7; config capture.debugKeepDays),
     *  22 debug size cap stepper (click +256 MB, right-click -256, Shift 1 GB; config capture.debugMaxMb),
     *  13 "delete debug sessions older than N days" (two clicks), 14 action button (key resetTrinkets: forget the worn trinkets; clearChatHistory: delete the kept chat),
     *  15 a wipe (key = wipe id; Archive / Restore and Delete at the right). */
    record Row(int kind, String key, String label, String desc, String section, Setting<Boolean> setting) {
        Row(int kind, String key, String label, String desc, String section) {
            this(kind, key, label, desc, section, null);
        }
    }

    /** A settings tab: a module of the mod with its master switch (null = none) and its rows. */
    record Category(String id, String title, String master, List<Row> rows) {}

    private static final List<Category> CATEGORIES = new ArrayList<>();
    /** The folded groups, as {@code tab.group}; kept while the screen is closed. */
    private static final Set<String> FOLDED = new HashSet<>();

    /** The tabs, defined on first use. */
    static List<Category> categories() {
        define();
        return CATEGORIES;
    }

    /** Forgets the tabs: they are built again, with the texts of the language now selected, at the next use. */
    static synchronized void reset() {
        CATEGORIES.clear();
        KEYS.clear();
    }

    /** The tab with this id, the first one when there is none. */
    static Category category(String id) {
        for (Category c : categories()) if (c.id().equals(id)) return c;
        return categories().get(0);
    }

    static boolean folded(String tab, String group) {
        return FOLDED.contains(tab + "." + group);
    }

    /** Folds a group, or opens it when it is folded. */
    static void toggleFold(String tab, String group) {
        if (!FOLDED.remove(tab + "." + group)) FOLDED.add(tab + "." + group);
    }

    /** The tabs whose module switch governs the rows that moved to the Quality of Life tab (a row not listed has no module). */
    private static final Map<String, String> QOL_MODULE = Map.ofEntries(
            Map.entry("slotOverlay", "hud"),
            Map.entry("qualityRoll", "hud"),
            Map.entry("durabilityPop", "hud"),
            Map.entry("fishGlow", "hud"),
            Map.entry("lowHpTint", "hud"),
            Map.entry("lowEnergyTint", "hud"),
            Map.entry("foodWarning", "hud"),
            Map.entry("hideHeldName", "hud"),
            Map.entry("toasts", "hud"),
            Map.entry("hideEquipLines", "chats"),
            Map.entry("chatPickup", "telemetry"));

    /**
     * The tab whose master switch decides whether a row is on or greyed "module off": its own tab, except for a row on the Quality of
     * Life tab, which follows the module it came from (the HUD, Chats or Telemetry switch) and has none for the others.
     */
    static Category gateOf(Category tab, Row r) {
        if (!"qol".equals(tab.id())) return tab;
        String owner = QOL_MODULE.get(r.key());
        return owner == null ? tab : category(owner);
    }

    /** The tab whose rows {@link #define} is building: row texts are looked up by {@code drtcompanion.settings.<tab>.<key>}. */
    private static String tab;

    /** Every text key the rows asked for (the lang test checks each exists and the file has no other settings keys). */
    static final Set<String> KEYS = new java.util.TreeSet<>();

    private static String text(String key, String part) {
        String k = "drtcompanion.settings." + tab + "." + key + "." + part;
        KEYS.add(k);
        return Lang.get(k);
    }

    /** The name of the row {@code key} of the tab being built (lang key {@code ....<key>.name}). */
    private static String n(String key) {
        return text(key, "name");
    }

    /** The description of the row {@code key} of the tab being built (lang key {@code ....<key>.desc}). */
    private static String d(String key) {
        return text(key, "desc");
    }

    /** The title of the tab {@code id} (lang key {@code drtcompanion.settings.<id>.title}). */
    private static String title(String id) {
        String k = "drtcompanion.settings." + id + ".title";
        KEYS.add(k);
        return Lang.get(k);
    }

    private static Row head(String key) {
        return new Row(0, key, n(key), null, null);
    }

    private static Row opt(String key) {
        return new Row(1, key, n(key), d(key), null);
    }

    /** A plain on/off row: the {@link Setting} is the one place that knows where the switch lives in the config. */
    private static Row opt(String key, Setting<Boolean> setting) {
        return new Row(1, key, n(key), d(key), null, setting);
    }

    /** A row whose texts come from an enum (the debug streams, the map layers and the advanced map settings), not from the lang file. */
    private static Row opt(String key, String label, String desc) {
        return new Row(1, key, label, desc, null);
    }

    private static Row opt(String key, Setting<Boolean> setting, String label, String desc) {
        return new Row(1, key, label, desc, null, setting);
    }

    private static void define() {
        if (!CATEGORIES.isEmpty()) return;
        tab = "hud";
        List<Row> hud = new ArrayList<>();
        hud.add(new Row(4, "module.hud", n("module.hud"), d("module.hud"), null, Settings.MODULE_HUD));
        hud.add(head("frame"));
        hud.add(opt("hideVanillaStatus", Settings.HIDE_VANILLA_STATUS));
        hud.add(opt("frameXp", Settings.FRAME_XP));
        hud.add(opt("frameFood", Settings.FRAME_FOOD));
        hud.add(opt("mountHud", Settings.MOUNT_HUD));
        hud.add(opt("refineryHud", Settings.REFINERY_HUD));
        hud.add(opt("refineryOres", Settings.REFINERY_ORES));
        hud.add(head("combat"));
        hud.add(opt("energyHud", Settings.ENERGY_HUD));
        hud.add(opt("abilityBars", Settings.ABILITY_BARS));
        hud.add(opt("readyHud", Settings.READY_HUD));
        hud.add(opt("mobHealthHud", Settings.MOB_HEALTH_HUD));
        hud.add(opt("partyNameColours", Settings.PARTY_NAME_COLOURS));
        hud.add(opt("lightPvpNames", Settings.LIGHT_PVP_NAMES));
        hud.add(new Row(5, "plateScale", n("plateScale"), d("plateScale"), null));
        hud.add(opt("dpsHud", Settings.DPS_HUD));
        hud.add(new Row(18, "combatDetail", n("combatDetail"), d("combatDetail"), null));
        hud.add(opt("combatSounds", Settings.COMBAT_SOUNDS));
        hud.add(opt("combatKeep", Settings.COMBAT_KEEP));
        hud.add(head("items"));
        hud.add(opt("restyleHotbar", Settings.RESTYLE_HOTBAR));
        hud.add(opt("detach67", Settings.DETACH_67));
        hud.add(opt("potionHud", Settings.POTION_HUD));
        hud.add(opt("crossbowHud", Settings.CROSSBOW_HUD));
        hud.add(opt("hideOffhandCrossbow", Settings.HIDE_OFFHAND_CROSSBOW));
        hud.add(opt("gearHud", Settings.GEAR_HUD));
        hud.add(opt("pouchHud", Settings.POUCH_HUD));
        hud.add(opt("oreHud", Settings.ORE_HUD));
        hud.add(opt("dropHud", Settings.DROP_HUD));
        hud.add(opt("hearthHud", Settings.HEARTH_HUD));
        hud.add(opt("trinketHud", Settings.TRINKET_HUD));
        hud.add(new Row(14, "resetTrinkets", n("resetTrinkets"), d("resetTrinkets"), null));
        hud.add(opt("weaponHud", Settings.WEAPON_HUD));
        hud.add(head("dr"));
        hud.add(opt("restyleBossBars", Settings.RESTYLE_BOSS_BARS));
        hud.add(opt("partyHud", Settings.PARTY_HUD));
        hud.add(new Row(10, "party", n("party"), d("party"), null));
        hud.add(opt("objectivesHud", Settings.OBJECTIVES_HUD));
        hud.add(new Row(10, "objectives", n("objectives"), d("objectives"), null));
        hud.add(new Row(10, "elites", n("elites"), d("elites"), null));
        hud.add(opt("miniQuests", Settings.MINI_QUESTS));
        hud.add(head("objectivesGroup"));
        hud.add(opt("objSpawnProgress", Settings.OBJ_SPAWN_PROGRESS));
        hud.add(opt("objEliteCards", Settings.OBJ_ELITE_CARDS));
        hud.add(opt("objQuestCards", Settings.OBJ_QUEST_CARDS));
        hud.add(opt("objHeadhunter", Settings.OBJ_HEADHUNTER));
        hud.add(opt("headhunterCoins", Settings.HEADHUNTER_COINS));
        hud.add(opt("objHotZone", Settings.OBJ_HOT_ZONE));
        hud.add(opt("objDungeon", Settings.OBJ_DUNGEON));
        hud.add(opt("objConquest", Settings.OBJ_CONQUEST));
        hud.add(opt("objRift", Settings.OBJ_RIFT));
        hud.add(opt("objGateway", Settings.OBJ_GATEWAY));
        hud.add(opt("objNamedElite", Settings.OBJ_NAMED_ELITE));
        hud.add(opt("objTierlock", Settings.OBJ_TIERLOCK));
        hud.add(head("panel"));
        hud.add(opt("hud"));
        for (StatPanel.Section s : StatPanel.sections(zeroSource(), 0, true)) {
            hud.add(new Row(2, s.id, s.title, null, s.id));
            for (StatPanel.Cell c : s.cells) hud.add(new Row(3, c.id, c.label, null, s.id));
        }
        CATEGORIES.add(new Category("hud", title("hud"), "module.hud", hud));

        tab = "qol";
        List<Row> qol = new ArrayList<>();
        qol.add(head("qolInventory"));
        qol.add(opt("slotOverlay", Settings.SLOT_OVERLAY));
        qol.add(opt("qualityRoll", Settings.QUALITY_ROLL));
        qol.add(opt("nbtTooltip", Settings.NBT_TOOLTIP));
        qol.add(opt("upgradePreview", Settings.UPGRADE_PREVIEW));
        qol.add(opt("durabilityPop", Settings.DURABILITY_POP));
        qol.add(head("qolWorld"));
        qol.add(opt("fishGlow", Settings.FISH_GLOW));
        qol.add(opt("deathWaypoint", Settings.DEATH_WAYPOINT));
        qol.add(opt("riftWaypoints", Settings.RIFT_WAYPOINTS));
        qol.add(opt("gatewayWaypoints", Settings.GATEWAY_WAYPOINTS));
        qol.add(new Row(17, "eventMinTier", n("eventMinTier"), d("eventMinTier"), null));
        qol.add(head("qolScreen"));
        qol.add(opt("lowHpTint", Settings.LOW_HP_TINT));
        qol.add(opt("lowEnergyTint", Settings.LOW_ENERGY_TINT));
        qol.add(opt("foodWarning", Settings.FOOD_WARNING));
        qol.add(opt("hideHeldName", Settings.HIDE_HELD_NAME));
        qol.add(opt("toasts", Settings.HUD_TOASTS));
        qol.add(head("qolChat"));
        qol.add(opt("hideEquipLines", Settings.HIDE_EQUIP_LINES));
        qol.add(opt("chatPickup", Settings.CHAT_ON_ACQUIRE));
        qol.add(head("qolFun"));
        qol.add(head("qolTrack"));
        qol.add(opt("dryTracker", Settings.DRY_TRACKER));
        qol.add(opt("refineryChat", Settings.REFINERY_CHAT));
        CATEGORIES.add(new Category("qol", title("qol"), null, qol));

        tab = "telemetry";
        List<Row> tel = new ArrayList<>();
        tel.add(new Row(4, "capture", n("capture"), d("capture"), null));
        tel.add(head("runs"));
        tel.add(opt("autoRuns", Settings.AUTO_RUNS));
        tel.add(opt("dungeonRuns", Settings.DUNGEON_RUNS));
        tel.add(opt("conquestRuns", Settings.CONQUEST_RUNS));
        tel.add(opt("nameRuns", Settings.NAME_RUNS));
        CATEGORIES.add(new Category("telemetry", title("telemetry"), "capture", tel));

        tab = "chats";
        List<Row> chats = new ArrayList<>();
        chats.add(new Row(4, "module.chats", n("module.chats"), d("module.chats"), null, Settings.MODULE_CHATS));
        chats.add(head("sections"));
        chats.add(opt("chatSectionDrt", Settings.CHAT_SECTION_DRT));
        chats.add(opt("chatSectionDmg", Settings.CHAT_SECTION_DMG));
        chats.add(opt("chatSectionExp", Settings.CHAT_SECTION_EXP));
        chats.add(opt("chatSectionGuild", Settings.CHAT_SECTION_GUILD));
        chats.add(opt("chatKeepHistory", Settings.CHAT_KEEP_HISTORY));
        chats.add(head("timestamps"));
        chats.add(opt("chatTimestamps", Settings.CHAT_TIMESTAMPS));
        chats.add(opt("chatTimestampSeconds", Settings.CHAT_TIMESTAMP_SECONDS));
        chats.add(head("chatInput"));
        chats.add(opt("chatChannelTag", Settings.CHAT_CHANNEL_TAG));
        chats.add(new Row(14, "clearChatHistory", n("clearChatHistory"), d("clearChatHistory"), null));
        CATEGORIES.add(new Category("chats", title("chats"), "module.chats", chats));

        tab = "effects";
        List<Row> procs = new ArrayList<>();
        procs.add(head("procSounds"));
        for (ProcKind k : new ProcKind[] {ProcKind.ITEM_FIND, ProcKind.GEM_FIND, ProcKind.KEY_FIND, ProcKind.LOOT_BUFF})
            procs.add(new Row(
                    19,
                    k.id(),
                    Lang.get("drtcompanion.settings.effects.sound", k.label()),
                    Lang.get("drtcompanion.settings.effects.soundDesc", k.eventId()),
                    null,
                    Settings.procSound(k)));
        procs.add(head("procFiles"));
        for (ProcKind k : new ProcKind[] {ProcKind.ITEM_FIND, ProcKind.GEM_FIND, ProcKind.KEY_FIND, ProcKind.LOOT_BUFF})
            procs.add(new Row(
                    23,
                    k.id(),
                    Lang.get("drtcompanion.settings.effects.soundFile", k.label()),
                    Lang.get("drtcompanion.settings.effects.soundFileDesc", CustomSounds.FOLDER),
                    null));
        procs.add(head("procTitle"));
        procs.add(opt("itemFindTitle", Settings.PROC_ITEM_FIND_TITLE));
        procs.add(head("procLines"));
        for (ProcKind k : ProcKind.values())
            procs.add(new Row(
                    20,
                    k.id(),
                    Lang.get("drtcompanion.settings.effects.line", k.label()),
                    k == ProcKind.OTHER
                            ? Lang.get("drtcompanion.settings.effects.lineDescOther")
                            : Lang.get("drtcompanion.settings.effects.lineDesc", k.label()),
                    null));
        procs.add(head("deathHead"));
        procs.add(opt("deathMessages", Settings.DEATH_MESSAGES));
        CATEGORIES.add(new Category("effects", title("effects"), null, procs));

        tab = "augment";
        List<Row> aug = new ArrayList<>();
        aug.add(new Row(4, "module.augment", n("module.augment"), d("module.augment"), null, Settings.MODULE_AUGMENT));
        CATEGORIES.add(new Category("augment", title("augment"), "module.augment", aug));

        tab = "orbing";
        List<Row> orb = new ArrayList<>();
        orb.add(new Row(4, "module.orbing", n("module.orbing"), d("module.orbing"), null, Settings.MODULE_ORBING));
        orb.add(head("minimums"));
        orb.add(new Row(11, "reforgeMin", n("reforgeMin"), d("reforgeMin"), null));
        orb.add(new Row(11, "divinityMin", n("divinityMin"), d("divinityMin"), null));
        orb.add(head("limit"));
        orb.add(new Row(11, "defaultLimit", n("defaultLimit"), d("defaultLimit"), null));
        CATEGORIES.add(new Category("orbing", title("orbing"), "module.orbing", orb));

        tab = "shopping";
        List<Row> shop = new ArrayList<>();
        shop.add(new Row(
                4, "module.shopping", n("module.shopping"), d("module.shopping"), null, Settings.MODULE_SHOPPING));
        shop.add(opt("shopFrames", Settings.SHOP_FRAMES));
        shop.add(opt("shopPriceHelp", Settings.SHOP_PRICE_HELP));
        shop.add(opt("shopTrades", Settings.SHOP_TRADES));
        shop.add(opt("shopFlagPrices", Settings.SHOP_FLAG_PRICES));
        CATEGORIES.add(new Category("shopping", title("shopping"), "module.shopping", shop));

        tab = "protection";
        List<Row> prot = new ArrayList<>();
        prot.add(new Row(
                4,
                "module.protection",
                n("module.protection"),
                d("module.protection"),
                null,
                Settings.MODULE_PROTECTION));
        prot.add(opt("itemLock", Settings.ITEM_LOCK));
        CATEGORIES.add(new Category("protection", title("protection"), "module.protection", prot));

        tab = "wiki";
        List<Row> wiki = new ArrayList<>();
        wiki.add(new Row(4, "module.wiki", n("module.wiki"), d("module.wiki"), null, Settings.MODULE_WIKI));
        CATEGORIES.add(new Category("wiki", title("wiki"), "module.wiki", wiki));

        tab = "debug";
        List<Row> dbg = new ArrayList<>();
        dbg.add(new Row(4, "module.debug", n("module.debug"), d("module.debug"), null, Settings.MODULE_DEBUG));
        dbg.add(head("streams"));
        for (DebugStreams.Stream st : DebugStreams.Stream.values())
            dbg.add(opt(
                    "debug." + st.name().toLowerCase(java.util.Locale.ROOT),
                    st.setting(),
                    st.label(),
                    st.description()));
        dbg.add(new Row(21, "debugRadius", n("debugRadius"), d("debugRadius"), null));
        dbg.add(head("retention"));
        dbg.add(opt("debugPruneAuto", Settings.DEBUG_PRUNE_AUTO));
        dbg.add(new Row(12, "debugKeepDays", n("debugKeepDays"), d("debugKeepDays"), null));
        dbg.add(new Row(22, "debugMaxMb", n("debugMaxMb"), d("debugMaxMb"), null));
        dbg.add(opt("compressLogs", Settings.COMPRESS_LOGS));
        dbg.add(new Row(13, "debugPruneNow", "", null, null));
        CATEGORIES.add(new Category("debug", title("debug"), "module.debug", dbg));

        tab = "map";
        List<Row> map = new ArrayList<>();
        map.add(head("layers"));
        for (MapLayerToggles.Layer l : MapLayerToggles.Layer.values()) map.add(opt(l.rowKey(), l.label(), l.desc()));
        map.add(new Row(8, "mapCaves", n("mapCaves"), d("mapCaves"), null));
        map.add(opt("compassLetters", Settings.MAP_COMPASS));
        map.add(opt("packWarning", Settings.MAP_PACK_WARNING));
        map.add(opt("moveWithMap", Settings.MAP_MOVE));
        map.add(opt("routesOnMinimap", Settings.MAP_ROUTES_MINI));
        map.add(opt("eliteDrops", Settings.MAP_ELITE_DROPS));
        map.add(head("minimap"));
        map.add(opt("mm.on"));
        map.add(new Row(9, "mmSize", n("mmSize"), d("mmSize"), null));
        map.add(new Row(9, "mmZoom", n("mmZoom"), d("mmZoom"), null));
        map.add(new Row(9, "mmLayer", n("mmLayer"), d("mmLayer"), null));
        map.add(new Row(9, "mmOpacity", n("mmOpacity"), d("mmOpacity"), null));
        map.add(new Row(8, "mmNames", n("mmNames"), d("mmNames"), null));
        map.add(opt("mm.elites"));
        map.add(opt("mm.coords"));
        map.add(head("advancedMap"));
        for (AdvancedMapSettings s : AdvancedMapSettings.values()) map.add(opt(s.rowKey(), s.label(), s.desc()));
        CATEGORIES.add(new Category("map", title("map"), null, map));

        tab = "wipes";
        List<Row> wipes = new ArrayList<>();
        wipes.add(head("wipes"));
        wipes.add(new Row(7, "wipesNote", n("wipesNote"), null, null));
        wipes.add(new Row(7, "wipesNote2", n("wipesNote2"), null, null));
        wipes.add(new Row(7, "wipesNote3", n("wipesNote3"), null, null));
        wipes.add(new Row(16, "wipeStatus", "", null, null));
        CATEGORIES.add(new Category("wipes", title("wipes"), null, wipes));
    }

    /** The settings that have a plain on/off row on some tab (the settings test checks the rest are named). */
    static List<Setting<Boolean>> toggleSettings() {
        define();
        List<Setting<Boolean>> out = new ArrayList<>();
        for (Category c : CATEGORIES) for (Row r : c.rows()) if (r.setting() != null) out.add(r.setting());
        return out;
    }

    static StatPanel.Source zeroSource() {
        return new StatPanel.Source() {
            @Override
            public long get(String cat, String key) {
                return 0;
            }

            @Override
            public long total(String cat) {
                return 0;
            }

            @Override
            public Map<String, Long> map(String cat) {
                return Collections.emptyMap();
            }
        };
    }
}
