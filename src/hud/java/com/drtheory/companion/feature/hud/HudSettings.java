package com.drtheory.companion.feature.hud;

import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.api.v0.SettingsEntry;
import com.drtheory.companion.api.v0.SettingsPage;
import com.drtheory.companion.core.chat.ChatHistory;
import com.drtheory.companion.core.config.Setting;
import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.core.io.DataDirs;
import com.drtheory.companion.core.io.DataLayout;
import com.drtheory.companion.core.io.Lang;
import com.drtheory.companion.platform.session.PlayerState;
import com.drtheory.companion.platform.session.Session;
import java.io.File;
import java.util.List;

/**
 * The HUD module's settings: section {@code hud} of drtcompanion.json. Before 3.2.0 they were {@code ui.<key>} (the item
 * find title {@code effects.itemFindTitle}); the upgrade step {@code drtcompanion:core/settings-hud} copies the values.
 */
public final class HudSettings {

    /** Container slots: tier-coloured fill + rarity-coloured outline. */
    public static final Setting<Boolean> SLOT_OVERLAY =
            Setting.bool("hud", "slotOverlay", true).gatedBy(Settings.MODULE_HUD);

    /** Armour / shield durability % right of the hotbar. */
    public static final Setting<Boolean> GEAR_HUD =
            Setting.bool("hud", "gearHud", true).gatedBy(Settings.MODULE_HUD);

    /** Gem pouch "held/capacity" right of the hotbar. */
    public static final Setting<Boolean> POUCH_HUD =
            Setting.bool("hud", "pouchHud", true).gatedBy(Settings.MODULE_HUD);

    /** Ore counter (every ore item in the inventory) right of the hotbar, beside the gem pouch. */
    public static final Setting<Boolean> ORE_HUD =
            Setting.bool("hud", "oreHud", true).gatedBy(Settings.MODULE_HUD);

    /** Drop counter (weapons and armour in the inventory, not worn, not in hotbar slot 1) right of the hotbar. */
    public static final Setting<Boolean> DROP_HUD =
            Setting.bool("hud", "dropHud", true).gatedBy(Settings.MODULE_HUD);

    /** Beside the drops: the potions in the inventory, with a potion of the tier held most of. */
    public static final Setting<Boolean> POTION_COUNT_HUD =
            Setting.bool("hud", "potionCountHud", true).gatedBy(Settings.MODULE_HUD);

    /** Beside the potions: the raw fish in the inventory (plain, of Luck and of Agility). */
    public static final Setting<Boolean> FISH_HUD =
            Setting.bool("hud", "fishHud", true).gatedBy(Settings.MODULE_HUD);

    /** DR boss bars (quest, player Lv/HP/XP, named elite, rift, gateway) restyled as vertical bars. */
    public static final Setting<Boolean> RESTYLE_BOSS_BARS =
            Setting.bool("ui", "restyleBossBars", true).gatedBy(Settings.MODULE_HUD);
    /** Named elite spawn progress bar: off = DR's own bar. */
    public static final Setting<Boolean> OBJ_SPAWN_PROGRESS =
            Setting.bool("ui", "objSpawnProgress", true).gatedBy(RESTYLE_BOSS_BARS);
    /** Elite enemy cards (the boss health frame): off = DR's own card. */
    public static final Setting<Boolean> OBJ_ELITE_CARDS =
            Setting.bool("ui", "objEliteCards", true).gatedBy(RESTYLE_BOSS_BARS);
    /** Quest cards: off = DR's own quest bar. */
    public static final Setting<Boolean> OBJ_QUEST_CARDS =
            Setting.bool("ui", "objQuestCards", true).gatedBy(RESTYLE_BOSS_BARS);
    /** Headhunter in DRT's objectives panel: off hides only that part. */
    public static final Setting<Boolean> OBJ_HEADHUNTER =
            Setting.bool("ui", "objHeadhunter", true).gatedBy(RESTYLE_BOSS_BARS);
    /** Hot Zone in DRT's objectives panel. */
    public static final Setting<Boolean> OBJ_HOT_ZONE =
            Setting.bool("ui", "objHotZone", true).gatedBy(RESTYLE_BOSS_BARS);
    /** The mod's own Tierlock entry in the objectives panel: next tier, its unlock countdown, dungeon and level. */
    public static final Setting<Boolean> OBJ_TIERLOCK =
            Setting.bool("ui", "objTierlock", true).gatedBy(RESTYLE_BOSS_BARS);
    /** Dungeon in DRT's objectives panel. */
    public static final Setting<Boolean> OBJ_DUNGEON =
            Setting.bool("ui", "objDungeon", true).gatedBy(RESTYLE_BOSS_BARS);
    /** Conquest in DRT's objectives panel. */
    public static final Setting<Boolean> OBJ_CONQUEST =
            Setting.bool("ui", "objConquest", true).gatedBy(RESTYLE_BOSS_BARS);
    /** Rift in DRT's objectives panel. */
    public static final Setting<Boolean> OBJ_RIFT =
            Setting.bool("ui", "objRift", true).gatedBy(RESTYLE_BOSS_BARS);
    /** Infernal Gateway in DRT's objectives panel. */
    public static final Setting<Boolean> OBJ_GATEWAY =
            Setting.bool("ui", "objGateway", true).gatedBy(RESTYLE_BOSS_BARS);
    /** Named elites in DRT's objectives panel. */
    public static final Setting<Boolean> OBJ_NAMED_ELITE =
            Setting.bool("ui", "objNamedElite", true).gatedBy(RESTYLE_BOSS_BARS);
    /** The elite's dry count (kills since one of its items dropped) in the corner of its Named elite card. */
    public static final Setting<Boolean> ELITE_CARD_DRY =
            Setting.bool("hud", "eliteCardDry", true).gatedBy(OBJ_NAMED_ELITE);
    /** The player bar ("Lv 28 Rogue - HP ..."): off = DR's own bar. */
    public static final Setting<Boolean> OBJ_PLAYER_BAR =
            Setting.bool("ui", "objPlayerBar", true).gatedBy(RESTYLE_BOSS_BARS);
    /** The zone pop-up bar: off = DR's own bar. */
    public static final Setting<Boolean> OBJ_ZONE_POPUP =
            Setting.bool("ui", "objZonePopup", true).gatedBy(RESTYLE_BOSS_BARS);

    /** Energy crescents around the crosshair. */
    public static final Setting<Boolean> ENERGY_HUD =
            Setting.bool("hud", "energyHud", true).gatedBy(Settings.MODULE_HUD);

    /** Hotbar + off-hand as a WoW-style action bar under the crescents (replaces the vanilla hotbar). */
    public static final Setting<Boolean> RESTYLE_HOTBAR =
            Setting.bool("hud", "restyleHotbar", true).gatedBy(Settings.MODULE_HUD);

    /**
     * The player inventory and every container with a vanilla background are drawn in the mod's look (panel, slot wells, DR's
     * tabs and option buttons, the inventory's column of five); off, or the HUD module off, is vanilla.
     */
    public static final Setting<Boolean> RESTYLE_CONTAINERS =
            Setting.bool("ui", "restyleContainers", true).gatedBy(Settings.MODULE_HUD);

    /** Hide vanilla hearts, hunger, XP bar and level (DR doesn't use them; HP / XP / hunger are in the DRT frame). */
    public static final Setting<Boolean> HIDE_VANILLA_STATUS =
            Setting.bool("hud", "hideVanillaStatus", true).gatedBy(Settings.MODULE_HUD);

    /** "Dash [6s]" / "PvM Combat: [1s]" action-bar timers as bars under the crosshair. */
    public static final Setting<Boolean> ABILITY_BARS =
            Setting.bool("hud", "abilityBars", true).gatedBy(Settings.MODULE_HUD);

    /** Skill-tree passives that are working now (after a kill, at a fight's start, below 50 % HP...) as rows with the timed buffs. */
    public static final Setting<Boolean> PASSIVE_HUD =
            Setting.bool("hud", "passiveHud", true).gatedBy(Settings.MODULE_HUD);

    /** Buff rows: Adrenaline, Soul Harvest and Leech after a kill. */
    public static final Setting<Boolean> PASSIVE_KILL =
            Setting.bool("hud", "passiveKill", true).gatedBy(PASSIVE_HUD);

    /** Buff rows: Analysis, Adroitness, Ambush and First Strike at a fight's start. */
    public static final Setting<Boolean> PASSIVE_FIGHT =
            Setting.bool("hud", "passiveFight", true).gatedBy(PASSIVE_HUD);

    /** Buff rows: Rows that work below 50% or 25% HP. */
    public static final Setting<Boolean> PASSIVE_LOW_HP =
            Setting.bool("hud", "passiveLowHp", true).gatedBy(PASSIVE_HUD);

    /** Buff rows: Gladiator, Juggernaut and Champion, stacking while you fight. */
    public static final Setting<Boolean> PASSIVE_STACKING =
            Setting.bool("hud", "passiveStacking", true).gatedBy(PASSIVE_HUD);

    /** Buff rows: Strength in Numbers, Zeal Aura, Guardian Angel (allies within 15 blocks) and Overwhelming Odds (enemies within 25 blocks). */
    public static final Setting<Boolean> PASSIVE_NEARBY =
            Setting.bool("hud", "passiveNearby", true).gatedBy(PASSIVE_HUD);

    /** Buff rows: A chosen skill modifier while its ability lasts (Divine Protection, The Fast, Berserk, Bloodthirsty). */
    public static final Setting<Boolean> PASSIVE_MODIFIER =
            Setting.bool("hud", "passiveModifier", true).gatedBy(PASSIVE_HUD);

    /** Buff rows: Defender while blocking and Relentless Pursuit while you have Speed. */
    public static final Setting<Boolean> PASSIVE_OTHER =
            Setting.bool("hud", "passiveOther", true).gatedBy(PASSIVE_HUD);

    /** Buff rows: Passive rows while you play a Rogue. */
    public static final Setting<Boolean> PASSIVE_ROGUE =
            Setting.bool("hud", "passiveRogue", true).gatedBy(PASSIVE_HUD);

    /** Buff rows: Passive rows while you play a Reaver. */
    public static final Setting<Boolean> PASSIVE_REAVER =
            Setting.bool("hud", "passiveReaver", true).gatedBy(PASSIVE_HUD);

    /** Buff rows: Passive rows while you play a Warrior. */
    public static final Setting<Boolean> PASSIVE_WARRIOR =
            Setting.bool("hud", "passiveWarrior", true).gatedBy(PASSIVE_HUD);

    /** Buff rows: Passive rows while you play a Paladin. */
    public static final Setting<Boolean> PASSIVE_PALADIN =
            Setting.bool("hud", "passivePaladin", true).gatedBy(PASSIVE_HUD);

    /**
     * Buff rows: one switch per node, by node name ({@code hud.passive<NodeName>}); off hides that node's row. A node is gated by
     * the toggle of its class tree in the skill catalog, and by "Buff rows" when the catalog lacks the node.
     */
    private static final java.util.Map<String, Setting<Boolean>> PASSIVE_NODES = passiveNodes();

    private static java.util.Map<String, Setting<Boolean>> passiveNodes() {
        java.util.Map<String, Setting<Boolean>> m = new java.util.LinkedHashMap<>();
        for (String cls : com.drtheory.companion.core.skills.SkillCatalog.CLASSES)
            for (String name : com.drtheory.companion.core.skills.Passives.rowNames())
                if (cls.equals(com.drtheory.companion.core.skills.SkillCatalog.classOf(name)))
                    m.put(name, nodeSetting(name, classToggle(cls)));
        for (String name : com.drtheory.companion.core.skills.Passives.rowNames())
            if (!m.containsKey(name)) m.put(name, nodeSetting(name, PASSIVE_HUD));
        return java.util.Collections.unmodifiableMap(m);
    }

    private static Setting<Boolean> nodeSetting(String name, Setting<Boolean> gate) {
        return Setting.bool("hud", passiveNodeKey(name), true).gatedBy(gate);
    }

    /** The "<class> rows" toggle of a class tree. */
    private static Setting<Boolean> classToggle(String cls) {
        return switch (cls) {
            case "Rogue" -> PASSIVE_ROGUE;
            case "Reaver" -> PASSIVE_REAVER;
            case "Warrior" -> PASSIVE_WARRIOR;
            default -> PASSIVE_PALADIN;
        };
    }

    /** "The Furious" as "passiveTheFurious". */
    public static String passiveNodeKey(String node) {
        return com.drtheory.companion.core.skills.SkillCatalog.passiveKey(node);
    }

    /** The switch of the buff row for node {@code name}; null for a name without a row. */
    public static Setting<Boolean> passiveNode(String name) {
        return PASSIVE_NODES.get(name);
    }

    /** Buff rows: Off: a row shows the node's name only. */
    public static final Setting<Boolean> PASSIVE_DESC =
            Setting.bool("hud", "passiveDesc", true).gatedBy(PASSIVE_HUD);

    /** Rows of one group that share their timer (start of fight, low HP, stacking, nearby) show as one line. */
    public static final Setting<Boolean> PASSIVE_GROUP =
            Setting.bool("hud", "passiveGroup", true).gatedBy(PASSIVE_HUD);

    /** Buff rows: Off: no time left or stack count on a row. */
    public static final Setting<Boolean> PASSIVE_TIME =
            Setting.bool("hud", "passiveTime", true).gatedBy(PASSIVE_HUD);

    /** Buff rows: Off: no "low HP" / "nearby" tag on a held row. */
    public static final Setting<Boolean> PASSIVE_HELD =
            Setting.bool("hud", "passiveHeld", true).gatedBy(PASSIVE_HUD);

    /** Debuff rows: the ailments on you (Scorch, Shock, Chill, Purify, Poison, Glow, Slow) as red rows saying what each does. */
    public static final Setting<Boolean> DEBUFF_HUD =
            Setting.bool("hud", "debuffHud", true).gatedBy(Settings.MODULE_HUD);

    /** Debuff rows: Scorch. */
    public static final Setting<Boolean> DEBUFF_SCORCH =
            Setting.bool("hud", "debuffScorch", true).gatedBy(DEBUFF_HUD);

    /** Debuff rows: Shock. */
    public static final Setting<Boolean> DEBUFF_SHOCK =
            Setting.bool("hud", "debuffShock", true).gatedBy(DEBUFF_HUD);

    /** Debuff rows: Chill. */
    public static final Setting<Boolean> DEBUFF_CHILL =
            Setting.bool("hud", "debuffChill", true).gatedBy(DEBUFF_HUD);

    /** Debuff rows: Purify. */
    public static final Setting<Boolean> DEBUFF_PURIFY =
            Setting.bool("hud", "debuffPurify", true).gatedBy(DEBUFF_HUD);

    /** Debuff rows: Poison. */
    public static final Setting<Boolean> DEBUFF_POISON =
            Setting.bool("hud", "debuffPoison", true).gatedBy(DEBUFF_HUD);

    /** Debuff rows: Glow. */
    public static final Setting<Boolean> DEBUFF_GLOW =
            Setting.bool("hud", "debuffGlow", true).gatedBy(DEBUFF_HUD);

    /** Debuff rows: Slow. */
    public static final Setting<Boolean> DEBUFF_SLOW =
            Setting.bool("hud", "debuffSlow", true).gatedBy(DEBUFF_HUD);

    /** Plate icons: the class icon of Frenzy, Cull The Weak and Potency on a target's plate while the node applies to it. */
    public static final Setting<Boolean> PLATE_ICONS =
            Setting.bool("hud", "plateIcons", true).gatedBy(Settings.MODULE_HUD);

    /** Plate icons: Frenzy (Warrior), a target below 20% HP. */
    public static final Setting<Boolean> PLATE_ICON_FRENZY =
            Setting.bool("hud", "plateIconFrenzy", true).gatedBy(PLATE_ICONS);

    /** Plate icons: Cull The Weak (Reaver), a slowed target. */
    public static final Setting<Boolean> PLATE_ICON_CULL =
            Setting.bool("hud", "plateIconCull", true).gatedBy(PLATE_ICONS);

    /** Plate icons: Potency (Rogue), a poisoned target. */
    public static final Setting<Boolean> PLATE_ICON_POTENCY =
            Setting.bool("hud", "plateIconPotency", true).gatedBy(PLATE_ICONS);

    /** Plate icons: On: every plate in view shows them; off: only the plate of your current target. */
    public static final Setting<Boolean> PLATE_ICONS_ALL =
            Setting.bool("hud", "plateIconsAll", false).gatedBy(PLATE_ICONS);

    /** Plate icons: On: the class icons come before DR's ailment and effect icons; off: after them. */
    public static final Setting<Boolean> PLATE_ICONS_FIRST =
            Setting.bool("hud", "plateIconsFirst", false).gatedBy(PLATE_ICONS);

    /** The timed buffs and passive rows drawn by the HP / EXP frame, stacked under it, instead of as their own Move HUD element. */
    public static final Setting<Boolean> BUFFS_IN_FRAME =
            Setting.bool("hud", "buffsInFrame", false).gatedBy(Settings.MODULE_HUD);

    /** The drops counter also shows the dry count of the highest tier the tier lock has unlocked. */
    public static final Setting<Boolean> DROP_TIER_DRY =
            Setting.bool("hud", "dropTierDry", true).gatedBy(DROP_HUD);

    /** Big "EAT" indicator above the crosshair at 10 food or below. */
    public static final Setting<Boolean> FOOD_WARNING =
            Setting.bool("hud", "foodWarning", true).gatedBy(Settings.MODULE_HUD);

    /** Held weapon / tool card (top left) and the hearthstone tracker. */
    public static final Setting<Boolean> WEAPON_HUD =
            Setting.bool("hud", "weaponHud", true).gatedBy(Settings.MODULE_HUD);

    public static final Setting<Boolean> HEARTH_HUD =
            Setting.bool("hud", "hearthHud", true).gatedBy(Settings.MODULE_HUD);

    /** Yellowish screen edges below 30 % HP, reddish below 10 %. */
    public static final Setting<Boolean> LOW_HP_TINT =
            Setting.bool("hud", "lowHpTint", true).gatedBy(Settings.MODULE_HUD);

    /** Steady green screen edges below 30 % energy, deeper as energy falls (HP's tint wins when both are low). */
    public static final Setting<Boolean> LOW_ENERGY_TINT =
            Setting.bool("hud", "lowEnergyTint", true).gatedBy(Settings.MODULE_HUD);

    /** "Ready" icons (ability, double jump) with their keys, under the crosshair crescents. */
    public static final Setting<Boolean> READY_HUD =
            Setting.bool("hud", "readyHud", true).gatedBy(Settings.MODULE_HUD);

    /** Colour casting icons for one or two casts from the available mana. */
    public static final Setting<Boolean> MANA_TINT =
            Setting.bool("hud", "manaTint", false).gatedBy(Settings.MODULE_HUD);

    /** Mob health frame next to the HP frame; hides DR's health line under mob nameplates. */
    public static final Setting<Boolean> MOB_HEALTH_HUD =
            Setting.bool("hud", "mobHealthHud", true).gatedBy(Settings.MODULE_HUD);

    /** Party members' names purple and guild members' cyan (lawful names; DR's plate and the cards). */
    public static final Setting<Boolean> PARTY_NAME_COLOURS =
            Setting.bool("hud", "partyNameColours", true).gatedBy(Settings.MODULE_HUD);

    /** In PvP combat party and guild members get no card and no DR plate, only their coloured name. */
    public static final Setting<Boolean> LIGHT_PVP_NAMES =
            Setting.bool("hud", "lightPvpNames", true).gatedBy(Settings.MODULE_HUD);

    /** The place line under each party member's name ("Region · Place", from the map's regions). */
    public static final Setting<Boolean> PARTY_PLACE =
            Setting.bool("hud", "partyPlace", true).gatedBy(Settings.MODULE_HUD);

    /** Headhunter coins (yours and the guild's) in the Headhunter objective. */
    public static final Setting<Boolean> HEADHUNTER_COINS =
            Setting.bool("hud", "headhunterCoins", true).gatedBy(Settings.MODULE_HUD);

    /** Size of the health cards over mobs / players, in % (75–200). */
    public static final Setting<Integer> PLATE_SCALE = Setting.integer("hud", "plateScale", 100, 75, 200);

    /** DR's party frames / objectives panel restyled; DPS meters; crossbow bolts next to slot 9. */
    public static final Setting<Boolean> PARTY_HUD =
            Setting.bool("hud", "partyHud", true).gatedBy(Settings.MODULE_HUD);

    public static final Setting<Boolean> OBJECTIVES_HUD =
            Setting.bool("hud", "objectivesHud", true).gatedBy(Settings.MODULE_HUD);

    public static final Setting<Boolean> CROSSBOW_HUD =
            Setting.bool("hud", "crossbowHud", true).gatedBy(Settings.MODULE_HUD);

    /** Hide vanilla's off-hand slot beside hotbar slot 1 while the off hand holds a crossbow (DR keeps it there; the crossbow HUD shows it instead). */
    public static final Setting<Boolean> HIDE_OFFHAND_CROSSBOW =
            Setting.bool("hud", "hideOffhandCrossbow", true).gatedBy(Settings.MODULE_HUD);

    /** XP + food bars under the HP bar in the frame (the centred low-food bar has its own switch). */
    public static final Setting<Boolean> FRAME_XP = Setting.bool("hud", "frameXp", true);

    public static final Setting<Boolean> FRAME_FOOD = Setting.bool("hud", "frameFood", true);

    /** Potion charges next to slot 8; mount HP / jump bars while riding. */
    public static final Setting<Boolean> POTION_HUD =
            Setting.bool("hud", "potionHud", true).gatedBy(Settings.MODULE_HUD);

    public static final Setting<Boolean> MOUNT_HUD =
            Setting.bool("hud", "mountHud", true).gatedBy(Settings.MODULE_HUD);

    /** Alignment / coordinates line, trinket HUDs, parchment mini quests, durability pop. */
    public static final Setting<Boolean> SHOW_COORDS = Setting.bool("hud", "showCoords", true);

    public static final Setting<Boolean> TRINKET_HUD =
            Setting.bool("hud", "trinketHud", true).gatedBy(Settings.MODULE_HUD);

    public static final Setting<Boolean> MINI_QUESTS =
            Setting.bool("hud", "miniQuests", true).gatedBy(Settings.MODULE_HUD);

    /** The parchment cards continue the objectives' column instead of the bottom-right corner. */
    public static final Setting<Boolean> MINI_QUESTS_UNDER_OBJECTIVES =
            Setting.bool("hud", "miniQuestsUnderObjectives", true).gatedBy(Settings.MODULE_HUD);

    public static final Setting<Boolean> DURABILITY_POP =
            Setting.bool("hud", "durabilityPop", true).gatedBy(Settings.MODULE_HUD);

    /** effects.itemFindTitle: "Item Find!" in the middle of the screen for about 1.5 s, in the drop's rarity colour. */
    public static final Setting<Boolean> PROC_ITEM_FIND_TITLE =
            Setting.bool("hud", "itemFindTitle", true).gatedBy(Settings.MODULE_HUD);

    /** Slots 6–7 as their own vertical pair (off: they stay in the action bar; 8–9 are always apart). */
    public static final Setting<Boolean> DETACH_67 = Setting.bool("hud", "detach67", false);

    /** Every setting here, for the module to register. */
    static Setting<?>[] all() {
        List<Setting<?>> l = new java.util.ArrayList<>(List.of(allFixed()));
        l.addAll(PASSIVE_NODES.values());
        return l.toArray(new Setting<?>[0]);
    }

    private static Setting<?>[] allFixed() {
        return new Setting<?>[] {
            SLOT_OVERLAY,
            com.drtheory.companion.feature.hud.channel.ChannelSettings.CHAT_CHANNEL_TAG,
            GEAR_HUD,
            POUCH_HUD,
            ORE_HUD,
            DROP_HUD,
            POTION_COUNT_HUD,
            FISH_HUD,
            RESTYLE_BOSS_BARS,
            OBJ_PLAYER_BAR,
            OBJ_ZONE_POPUP,
            OBJ_SPAWN_PROGRESS,
            OBJ_ELITE_CARDS,
            OBJ_QUEST_CARDS,
            OBJ_HEADHUNTER,
            OBJ_HOT_ZONE,
            OBJ_DUNGEON,
            OBJ_CONQUEST,
            OBJ_RIFT,
            OBJ_GATEWAY,
            OBJ_NAMED_ELITE,
            ELITE_CARD_DRY,
            OBJ_TIERLOCK,
            ENERGY_HUD,
            RESTYLE_HOTBAR,
            RESTYLE_CONTAINERS,
            HIDE_VANILLA_STATUS,
            ABILITY_BARS,
            PASSIVE_HUD,
            PASSIVE_KILL,
            PASSIVE_FIGHT,
            PASSIVE_LOW_HP,
            PASSIVE_STACKING,
            PASSIVE_NEARBY,
            PASSIVE_MODIFIER,
            PASSIVE_OTHER,
            PASSIVE_ROGUE,
            PASSIVE_REAVER,
            PASSIVE_WARRIOR,
            PASSIVE_PALADIN,
            PASSIVE_DESC,
            PASSIVE_GROUP,
            PASSIVE_TIME,
            PASSIVE_HELD,
            BUFFS_IN_FRAME,
            DROP_TIER_DRY,
            FOOD_WARNING,
            WEAPON_HUD,
            HEARTH_HUD,
            LOW_HP_TINT,
            LOW_ENERGY_TINT,
            READY_HUD,
            MANA_TINT,
            MOB_HEALTH_HUD,
            PARTY_NAME_COLOURS,
            LIGHT_PVP_NAMES,
            HEADHUNTER_COINS,
            PLATE_SCALE,
            DEBUFF_HUD,
            DEBUFF_SCORCH,
            DEBUFF_SHOCK,
            DEBUFF_CHILL,
            DEBUFF_PURIFY,
            DEBUFF_POISON,
            DEBUFF_GLOW,
            DEBUFF_SLOW,
            PLATE_ICONS,
            PLATE_ICON_FRENZY,
            PLATE_ICON_CULL,
            PLATE_ICON_POTENCY,
            PLATE_ICONS_ALL,
            PLATE_ICONS_FIRST,
            PARTY_HUD,
            PARTY_PLACE,
            OBJECTIVES_HUD,
            CROSSBOW_HUD,
            HIDE_OFFHAND_CROSSBOW,
            FRAME_XP,
            FRAME_FOOD,
            POTION_HUD,
            MOUNT_HUD,
            SHOW_COORDS,
            TRINKET_HUD,
            MINI_QUESTS,
            MINI_QUESTS_UNDER_OBJECTIVES,
            DURABILITY_POP,
            PROC_ITEM_FIND_TITLE,
            DETACH_67
        };
    }

    /** The HUD tab: the module's own tab, first of the module tabs (the refinery's group joins it). */
    static SettingsPage page() {
        return SettingsPage.tab(
                HudDrtModule.ID,
                HudDrtModule.ID,
                Settings.MODULE_HUD,
                "qol",
                -100,
                withNodeToggles(List.of(
                        new SettingsEntry.Header("frame"),
                        toggle("hideVanillaStatus", HIDE_VANILLA_STATUS),
                        toggle("frameXp", FRAME_XP),
                        toggle("frameFood", FRAME_FOOD),
                        toggle("mountHud", MOUNT_HUD),
                        new SettingsEntry.Header("combat"),
                        toggle("energyHud", ENERGY_HUD),
                        toggle("abilityBars", ABILITY_BARS),
                        toggle("passiveHud", PASSIVE_HUD),
                        toggle("buffsInFrame", BUFFS_IN_FRAME),
                        toggle("readyHud", READY_HUD),
                        toggle("manaTint", MANA_TINT),
                        toggle("mobHealthHud", MOB_HEALTH_HUD),
                        toggle("partyNameColours", PARTY_NAME_COLOURS),
                        toggle("lightPvpNames", LIGHT_PVP_NAMES),
                        new SettingsEntry.Stepper("plateScale", PLATE_SCALE, 75, 200, 25, "%"),
                        new SettingsEntry.Header("buffRows"),
                        toggle("passiveKill", PASSIVE_KILL),
                        toggle("passiveFight", PASSIVE_FIGHT),
                        toggle("passiveLowHp", PASSIVE_LOW_HP),
                        toggle("passiveStacking", PASSIVE_STACKING),
                        toggle("passiveNearby", PASSIVE_NEARBY),
                        toggle("passiveModifier", PASSIVE_MODIFIER),
                        toggle("passiveOther", PASSIVE_OTHER),
                        toggle("passiveRogue", PASSIVE_ROGUE),
                        toggle("passiveReaver", PASSIVE_REAVER),
                        toggle("passiveWarrior", PASSIVE_WARRIOR),
                        toggle("passivePaladin", PASSIVE_PALADIN),
                        toggle("passiveDesc", PASSIVE_DESC),
                        toggle("passiveGroup", PASSIVE_GROUP),
                        toggle("passiveTime", PASSIVE_TIME),
                        toggle("passiveHeld", PASSIVE_HELD),
                        new SettingsEntry.Header("debuffRows"),
                        toggle("debuffHud", DEBUFF_HUD),
                        toggle("debuffScorch", DEBUFF_SCORCH),
                        toggle("debuffShock", DEBUFF_SHOCK),
                        toggle("debuffChill", DEBUFF_CHILL),
                        toggle("debuffPurify", DEBUFF_PURIFY),
                        toggle("debuffPoison", DEBUFF_POISON),
                        toggle("debuffGlow", DEBUFF_GLOW),
                        toggle("debuffSlow", DEBUFF_SLOW),
                        new SettingsEntry.Header("plateIconRows"),
                        toggle("plateIcons", PLATE_ICONS),
                        toggle("plateIconFrenzy", PLATE_ICON_FRENZY),
                        toggle("plateIconCull", PLATE_ICON_CULL),
                        toggle("plateIconPotency", PLATE_ICON_POTENCY),
                        toggle("plateIconsAll", PLATE_ICONS_ALL),
                        toggle("plateIconsFirst", PLATE_ICONS_FIRST),
                        new SettingsEntry.Header("items"),
                        toggle("restyleHotbar", RESTYLE_HOTBAR),
                        toggle("restyleContainers", RESTYLE_CONTAINERS),
                        toggle("detach67", DETACH_67),
                        toggle("potionHud", POTION_HUD),
                        toggle("crossbowHud", CROSSBOW_HUD),
                        toggle("hideOffhandCrossbow", HIDE_OFFHAND_CROSSBOW),
                        toggle("gearHud", GEAR_HUD),
                        toggle("pouchHud", POUCH_HUD),
                        toggle("oreHud", ORE_HUD),
                        toggle("dropHud", DROP_HUD),
                        toggle("dropTierDry", DROP_TIER_DRY),
                        toggle("potionCountHud", POTION_COUNT_HUD),
                        toggle("fishHud", FISH_HUD),
                        toggle("hearthHud", HEARTH_HUD),
                        toggle("trinketHud", TRINKET_HUD),
                        new SettingsEntry.Action("resetTrinkets", HudSettings::resetTrinkets),
                        toggle("weaponHud", WEAPON_HUD),
                        new SettingsEntry.Header("bossBars"),
                        toggle("restyleBossBars", RESTYLE_BOSS_BARS),
                        new SettingsEntry.Header("drBars"),
                        toggle("objPlayerBar", OBJ_PLAYER_BAR),
                        toggle("objZonePopup", OBJ_ZONE_POPUP),
                        toggle("objSpawnProgress", OBJ_SPAWN_PROGRESS),
                        toggle("objEliteCards", OBJ_ELITE_CARDS),
                        toggle("objQuestCards", OBJ_QUEST_CARDS),
                        new SettingsEntry.Header("drPanel"),
                        toggle("objHeadhunter", OBJ_HEADHUNTER),
                        toggle("objHotZone", OBJ_HOT_ZONE),
                        toggle("objDungeon", OBJ_DUNGEON),
                        toggle("objConquest", OBJ_CONQUEST),
                        toggle("objRift", OBJ_RIFT),
                        toggle("objGateway", OBJ_GATEWAY),
                        toggle("objNamedElite", OBJ_NAMED_ELITE),
                        toggle("eliteCardDry", ELITE_CARD_DRY),
                        new SettingsEntry.Header("drtOwn"),
                        toggle("objTierlock", OBJ_TIERLOCK),
                        new SettingsEntry.Header("dr"),
                        toggle("partyHud", PARTY_HUD),
                        element("party"),
                        toggle("partyPlace", PARTY_PLACE),
                        toggle("objectivesHud", OBJECTIVES_HUD),
                        element("objectives"),
                        element("elites"),
                        toggle("miniQuests", MINI_QUESTS),
                        toggle("miniQuestsUnderObjectives", MINI_QUESTS_UNDER_OBJECTIVES),
                        toggle("headhunterCoins", HEADHUNTER_COINS),
                        new SettingsEntry.Header("screen"),
                        toggle("slotOverlay", SLOT_OVERLAY),
                        toggle("durabilityPop", DURABILITY_POP),
                        toggle("lowHpTint", LOW_HP_TINT),
                        toggle("lowEnergyTint", LOW_ENERGY_TINT),
                        toggle("foodWarning", FOOD_WARNING),
                        toggle("itemFindTitle", PROC_ITEM_FIND_TITLE))));
    }

    /** {@code base} with the toggles of each class tree's buff-row nodes right after that class's toggle (nodes without a class last). */
    private static List<SettingsEntry> withNodeToggles(List<SettingsEntry> base) {
        List<SettingsEntry> out = new java.util.ArrayList<>(base);
        java.util.Set<String> placed = new java.util.HashSet<>();
        for (String cls : com.drtheory.companion.core.skills.SkillCatalog.CLASSES) {
            Setting<Boolean> gate = classToggle(cls);
            List<SettingsEntry> nodes = new java.util.ArrayList<>();
            for (Setting<Boolean> n : PASSIVE_NODES.values())
                if (n.gate() == gate) {
                    nodes.add(toggle(n.key(), n));
                    placed.add(n.key());
                }
            out.addAll(indexOfToggle(out, gate.key()) + 1, nodes);
        }
        List<SettingsEntry> rest = new java.util.ArrayList<>();
        for (Setting<Boolean> n : PASSIVE_NODES.values()) if (!placed.contains(n.key())) rest.add(toggle(n.key(), n));
        out.addAll(indexOfToggle(out, "passivePaladin") + 1 + countNodesAfter(out), rest);
        return out;
    }

    private static int indexOfToggle(List<SettingsEntry> l, String key) {
        for (int i = 0; i < l.size(); i++)
            if (l.get(i) instanceof SettingsEntry.Toggle t && key.equals(t.key())) return i;
        return -1;
    }

    /** How many toggles of class-gated nodes follow the Paladin toggle. */
    private static int countNodesAfter(List<SettingsEntry> out) {
        int i = indexOfToggle(out, "passivePaladin") + 1, n = 0;
        while (i + n < out.size() && out.get(i + n) instanceof SettingsEntry.Toggle t && isNodeKey(t.key())) n++;
        return n;
    }

    private static boolean isNodeKey(String key) {
        for (Setting<Boolean> s : PASSIVE_NODES.values()) if (s.key().equals(key)) return true;
        return false;
    }

    /** The chat feed's group of the HUD tab (the Chats switch is on the Modules page): its sections, the kept history and the timestamps. */
    static SettingsPage chatPage() {
        return SettingsPage.group(
                HudDrtModule.CHATS,
                HudDrtModule.ID,
                "hud",
                null,
                List.of(
                        new SettingsEntry.Header("chatSections"),
                        toggle("chatSectionDrt", Settings.CHAT_SECTION_DRT),
                        toggle("chatSectionDmg", Settings.CHAT_SECTION_DMG),
                        toggle("chatSectionExp", Settings.CHAT_SECTION_EXP),
                        toggle("chatSectionGuild", Settings.CHAT_SECTION_GUILD),
                        toggle("chatSectionParty", Settings.CHAT_SECTION_PARTY),
                        toggle("chatSectionMessages", Settings.CHAT_SECTION_MESSAGES),
                        toggle("chatKeepHistory", Settings.CHAT_KEEP_HISTORY),
                        new SettingsEntry.Action("clearChatHistory", HudSettings::clearChatHistory),
                        new SettingsEntry.Header("chatTimes"),
                        toggle("chatTimestamps", Settings.CHAT_TIMESTAMPS),
                        toggle("chatTimestampSeconds", Settings.CHAT_TIMESTAMP_SECONDS),
                        new SettingsEntry.Header("chatInput", HudDrtModule.CHATS),
                        new SettingsEntry.Toggle(
                                "chatChannelTag",
                                com.drtheory.companion.feature.hud.channel.ChannelSettings.CHAT_CHANNEL_TAG,
                                HudDrtModule.CHATS)));
    }

    /** Deletes the kept main chat and guild lines. */
    private static void clearChatHistory() {
        File base = DataDirs.of(DataLayout.CHAT);
        if (base != null) ChatHistory.clear(base);
        Session.chat(Lang.get("drtcompanion.menu.chatHistoryDeleted"));
    }

    private static SettingsEntry toggle(String key, Setting<Boolean> setting) {
        return new SettingsEntry.Toggle(key, setting);
    }

    /** The position-mode row of a HUD panel (click: next mode, right click: the previous one). */
    private static SettingsEntry element(String key) {
        return new SettingsEntry.Custom(key, new SettingsEntry.Custom.Cell() {
            @Override
            public String value() {
                return HudView.mode(key).label();
            }

            @Override
            public void click(boolean up, boolean shift) {
                HudView.stepMode(key, up);
            }
        });
    }

    /** Forgets the worn trinkets and tells the player how they come back. */
    private static void resetTrinkets() {
        PlayerState.clearTrinkets();
        Session.chat(Lang.get("drtcompanion.menu.trinketsCleared", PlayerState.REFRESH_HINT));
    }

    /** Registers the settings and the page with the host. */
    public static void register(ModuleContext ctx) {
        ctx.settings().register(all());
        ctx.settings().page(page());
        ctx.settings().page(chatPage());
    }

    private HudSettings() {}
}
