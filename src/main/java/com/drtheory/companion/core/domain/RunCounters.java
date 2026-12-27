package com.drtheory.companion.core.domain;

/**
 * The run counters' names, as saved in {@code run_current.json} and {@code runs.jsonl} under {@code counters}: one nested
 * class per category ({@code CAT}) with the keys the code names. Keys built at run time (item, mob and fish names, "T" + tier) are
 * not listed. Spelling is frozen: it is on disk.
 */
public final class RunCounters {

    /** Counter category {@code mining}. */
    public static final class Mining {
        public static final String CAT = "mining";
        public static final String LEVEL_UPS = "levelUps";
        public static final String FAILED = "failed";
        public static final String DOUBLE_FIND = "doubleFind";
        public static final String TRIPLE_FIND = "tripleFind";
        public static final String GEM_FIND = "gemFind";
        public static final String GEM_FIND_GEMS = "gemFindGems";
        public static final String DURABILITY_SAVES = "durabilitySaves";
        public static final String FRACTURED = "fractured";
        public static final String RESURGENCE = "resurgence";
        public static final String ORE_MINED = "oreMined";
        public static final String XP = "xp";
        public static final String ORE_SAVED = "oreSaved";
        public static final String TREASURE_FIND = "treasureFind";

        private Mining() {}
    }

    /** Counter category {@code fishing}. */
    public static final class Fishing {
        public static final String CAT = "fishing";
        public static final String LEVEL_UPS = "levelUps";
        public static final String DOUBLE_FIND = "doubleFind";
        public static final String TRIPLE_FIND = "tripleFind";
        public static final String FISH_SAVED = "fishSaved";
        public static final String FORTUNE = "fortune";
        public static final String FAILED = "failed";
        public static final String CAUGHT_MESSAGES = "caughtMessages";
        public static final String JUNK_FIND = "junkFind";
        public static final String CATCHES_EXAMINED = "catchesExamined";
        public static final String LURE = "lure";
        public static final String FISH_CAUGHT = "fishCaught";
        public static final String XP = "xp";
        public static final String TREASURE_FIND = "treasureFind";

        private Fishing() {}
    }

    /** Counter category {@code fishFortune}. */
    public static final class FishFortune {
        public static final String CAT = "fishFortune";

        private FishFortune() {}
    }

    /** Counter category {@code fishMissed}. */
    public static final class FishMissed {
        public static final String CAT = "fishMissed";

        private FishMissed() {}
    }

    /** Counter category {@code fishCaughtMessages}. */
    public static final class FishCaughtMessages {
        public static final String CAT = "fishCaughtMessages";

        private FishCaughtMessages() {}
    }

    /** Counter category {@code fishingJunk}. */
    public static final class FishingJunk {
        public static final String CAT = "fishingJunk";

        private FishingJunk() {}
    }

    /** Counter category {@code pvp}. */
    public static final class Pvp {
        public static final String CAT = "pvp";
        public static final String KILLS = "kills";
        public static final String DEATHS = "deaths";

        private Pvp() {}
    }

    /** Counter category {@code pvpKills}. */
    public static final class PvpKills {
        public static final String CAT = "pvpKills";

        private PvpKills() {}
    }

    /** Counter category {@code killedBy}. */
    public static final class KilledBy {
        public static final String CAT = "killedBy";

        private KilledBy() {}
    }

    /** Counter category {@code gems}. */
    public static final class Gems {
        public static final String CAT = "gems";
        public static final String RECEIVED = "received";
        public static final String SPENT = "spent";
        public static final String TAXED_TO_GUILD = "taxedToGuild";
        public static final String TERRITORY_BONUS = "territoryBonus";
        public static final String GEM_FIND_PROCS = "gemFindProcs";
        public static final String INVENTORY_GAIN = "inventoryGain";

        private Gems() {}
    }

    /** Counter category {@code vaultsBySource}. */
    public static final class VaultsBySource {
        public static final String CAT = "vaultsBySource";

        private VaultsBySource() {}
    }

    /** Counter category {@code beacons}. */
    public static final class BeaconsCounts {
        public static final String CAT = "beacons";
        public static final String DESTROYED = "destroyed";

        private BeaconsCounts() {}
    }

    /** Counter category {@code beaconBuffs}. */
    public static final class BeaconBuffs {
        public static final String CAT = "beaconBuffs";

        private BeaconBuffs() {}
    }

    /** Counter category {@code territoryBonusBy}. */
    public static final class TerritoryBonusBy {
        public static final String CAT = "territoryBonusBy";

        private TerritoryBonusBy() {}
    }

    /** Counter category {@code portalShards}. */
    public static final class PortalShards {
        public static final String CAT = "portalShards";
        public static final String TOTAL = "total";

        private PortalShards() {}
    }

    /** Counter category {@code portalShardsBySource}. */
    public static final class PortalShardsBySource {
        public static final String CAT = "portalShardsBySource";

        private PortalShardsBySource() {}
    }

    /** Counter category {@code hotZoneElites}. */
    public static final class HotZoneElitesCounts {
        public static final String CAT = "hotZoneElites";
        public static final String SHARDS = "shards";
        public static final String KILLS = "kills";

        private HotZoneElitesCounts() {}
    }

    /** Counter category {@code portalShardsByTier}. */
    public static final class PortalShardsByTier {
        public static final String CAT = "portalShardsByTier";

        private PortalShardsByTier() {}
    }

    /** Counter category {@code dropAnnouncementsByMob}. */
    public static final class DropAnnouncementsByMob {
        public static final String CAT = "dropAnnouncementsByMob";

        private DropAnnouncementsByMob() {}
    }

    /** Counter category {@code dropAnnouncements}. */
    public static final class DropAnnouncements {
        public static final String CAT = "dropAnnouncements";
        public static final String TOTAL = "total";

        private DropAnnouncements() {}
    }

    /** Counter category {@code announcedGearByTier}. */
    public static final class AnnouncedGearByTier {
        public static final String CAT = "announcedGearByTier";

        private AnnouncedGearByTier() {}
    }

    /** Counter category {@code announcedGearByTierRarity}. */
    public static final class AnnouncedGearByTierRarity {
        public static final String CAT = "announcedGearByTierRarity";

        private AnnouncedGearByTierRarity() {}
    }

    /** Counter category {@code announcedGearBySlot}. */
    public static final class AnnouncedGearBySlot {
        public static final String CAT = "announcedGearBySlot";

        /** The key a stored {@code key} counts under: the old "MACE T3" is the polearm's "POLEARM T3", so old and new runs add up. */
        public static String normalise(String key) {
            return key != null && key.startsWith("MACE ")
                    ? "POLEARM " + key.substring(5)
                    : key; // run files from before the polearm's rename
        }

        private AnnouncedGearBySlot() {}
    }

    /** Counter category {@code announcedOther}. */
    public static final class AnnouncedOther {
        public static final String CAT = "announcedOther";

        private AnnouncedOther() {}
    }

    /** Counter category {@code guildMaterials}. */
    public static final class GuildMaterials {
        public static final String CAT = "guildMaterials";

        private GuildMaterials() {}
    }

    /** Counter category {@code lureFish}. */
    public static final class LureFish {
        public static final String CAT = "lureFish";

        private LureFish() {}
    }

    /** Counter category {@code relicProcs}. */
    public static final class RelicProcs {
        public static final String CAT = "relicProcs";

        private RelicProcs() {}
    }

    /** Counter category {@code misc}. */
    public static final class Misc {
        public static final String CAT = "misc";
        public static final String KEY_CHESTS_UNLOCKED = "keyChestsUnlocked";
        public static final String LOOT_SLIME_AMBUSHES = "lootSlimeAmbushes";
        public static final String RESUMED_AFTER_RESTART = "resumedAfterRestart";
        public static final String PLAYER_DEATHS = "playerDeaths";

        private Misc() {}
    }

    /** Counter category {@code experience}. */
    public static final class Experience {
        public static final String CAT = "experience";
        public static final String TOTAL = "total";
        public static final String GAINS = "gains";
        public static final String POPUP_XP = "popupXp";
        public static final String POPUPS = "popups";

        private Experience() {}
    }

    /** Counter category {@code experienceByTier}. */
    public static final class ExperienceByTier {
        public static final String CAT = "experienceByTier";

        private ExperienceByTier() {}
    }

    /** Counter category {@code experienceBonus}. */
    public static final class ExperienceBonus {
        public static final String CAT = "experienceBonus";

        private ExperienceBonus() {}
    }

    /** Counter category {@code fishBuffs}. */
    public static final class FishBuffs {
        public static final String CAT = "fishBuffs";

        private FishBuffs() {}
    }

    /** Counter category {@code alignmentChanges}. */
    public static final class AlignmentChanges {
        public static final String CAT = "alignmentChanges";

        private AlignmentChanges() {}
    }

    /** Counter category {@code bought}. */
    public static final class Bought {
        public static final String CAT = "bought";

        private Bought() {}
    }

    /** Counter category {@code collectionBin}. */
    public static final class CollectionBin {
        public static final String CAT = "collectionBin";

        private CollectionBin() {}
    }

    /** Counter category {@code eliteSpawns}. */
    public static final class EliteSpawnsCounts {
        public static final String CAT = "eliteSpawns";

        private EliteSpawnsCounts() {}
    }

    /** Counter category {@code namedEliteKillsByTier}. */
    public static final class NamedEliteKillsByTier {
        public static final String CAT = "namedEliteKillsByTier";

        private NamedEliteKillsByTier() {}
    }

    /** Counter category {@code procs}. */
    public static final class Procs {
        public static final String CAT = "procs";
        public static final String MYTHIC = "mythic";

        private Procs() {}
    }

    /** Counter category {@code procsBySource}. */
    public static final class ProcsBySource {
        public static final String CAT = "procsBySource";
        public static final String KEY_FIND = "Key Find";
        public static final String GLOBAL_LOOT_BUFF = "Global Loot Buff";

        private ProcsBySource() {}
    }

    /** Counter category {@code mythicProcs}. */
    public static final class MythicProcs {
        public static final String CAT = "mythicProcs";

        private MythicProcs() {}
    }

    /** Counter category {@code riftTitanRewards}. */
    public static final class RiftTitanRewards {
        public static final String CAT = "riftTitanRewards";

        private RiftTitanRewards() {}
    }

    /** Counter category {@code gateways}. */
    public static final class Gateways {
        public static final String CAT = "gateways";
        public static final String EXPIRED = "expired";
        public static final String SUMMONED = "summoned";
        public static final String SCORE_TOTAL = "scoreTotal";
        public static final String COMPLETED = "completed";
        public static final String JOINED = "joined";

        private Gateways() {}
    }

    /** Counter category {@code altars}. */
    public static final class Altars {
        public static final String CAT = "altars";
        public static final String SUCCESS = "success";
        public static final String FAILED = "failed";
        public static final String CANCELLED = "cancelled";
        public static final String STARTED = "started";

        private Altars() {}
    }

    /** Counter category {@code altarRewards}. */
    public static final class AltarRewards {
        public static final String CAT = "altarRewards";

        private AltarRewards() {}
    }

    /** Counter category {@code altarItemsLost}. */
    public static final class AltarItemsLost {
        public static final String CAT = "altarItemsLost";

        private AltarItemsLost() {}
    }

    /** Counter category {@code riftTitans}. */
    public static final class RiftTitans {
        public static final String CAT = "riftTitans";
        public static final String DEFEATED = "defeated";

        private RiftTitans() {}
    }

    /** Counter category {@code riftTitansByGrade}. */
    public static final class RiftTitansByGrade {
        public static final String CAT = "riftTitansByGrade";

        private RiftTitansByGrade() {}
    }

    /** Counter category {@code riftTitansByTier}. */
    public static final class RiftTitansByTier {
        public static final String CAT = "riftTitansByTier";

        private RiftTitansByTier() {}
    }

    /** Counter category {@code gatewayScores}. */
    public static final class GatewayScores {
        public static final String CAT = "gatewayScores";

        private GatewayScores() {}
    }

    /** Counter category {@code gatewayRewards}. */
    public static final class GatewayRewards {
        public static final String CAT = "gatewayRewards";

        private GatewayRewards() {}
    }

    /** Counter category {@code dungeons}. */
    public static final class Dungeons {
        public static final String CAT = "dungeons";
        public static final String UCOMPLETED = "_completed";

        private Dungeons() {}
    }

    /** Counter category {@code dungeonMounts}. */
    public static final class DungeonMountsCounts {
        public static final String CAT = "dungeonMounts";
        public static final String UDUPLICATES = "_duplicates";
        public static final String USHARDS_FROM_DUPLICATES = "_shardsFromDuplicates";

        private DungeonMountsCounts() {}
    }

    /** Counter category {@code dungeonClearSeconds}. */
    public static final class DungeonClearSeconds {
        public static final String CAT = "dungeonClearSeconds";

        private DungeonClearSeconds() {}
    }

    /** Counter category {@code dungeonRewards}. */
    public static final class DungeonRewards {
        public static final String CAT = "dungeonRewards";
        public static final String ORB_OF_WISDOM = "Orb of Wisdom";
        public static final String ORB_OF_TRANSCENDENCE = "Orb of Transcendence";
        public static final String SCRAP = "scrap";
        public static final String GEAR = "gear";
        public static final String OTHER = "other";
        public static final String GEMS = "gems";

        private DungeonRewards() {}
    }

    /** Counter category {@code kills}. */
    public static final class Kills {
        public static final String CAT = "kills";
        public static final String TOTAL = "total";
        public static final String ATTRIBUTED = "attributed";
        public static final String SOLO_INFERRED = "soloInferred";

        private Kills() {}
    }

    /** Counter category {@code killsByTier}. */
    public static final class KillsByTier {
        public static final String CAT = "killsByTier";

        private KillsByTier() {}
    }

    /** Counter category {@code killsByMob}. */
    public static final class KillsByMob {
        public static final String CAT = "killsByMob";

        private KillsByMob() {}
    }

    /** Counter category {@code nearbyDeaths}. */
    public static final class NearbyDeaths {
        public static final String CAT = "nearbyDeaths";

        private NearbyDeaths() {}
    }

    /** Counter category {@code chestLootByType}. */
    public static final class ChestLootByType {
        public static final String CAT = "chestLootByType";

        private ChestLootByType() {}
    }

    /** Counter category {@code chestLoot}. */
    public static final class ChestLoot {
        public static final String CAT = "chestLoot";

        private ChestLoot() {}
    }

    /** Counter category {@code vaults}. */
    public static final class Vaults {
        public static final String CAT = "vaults";
        public static final String UTOTAL = "_total";
        public static final String FOOD = "food";
        public static final String NORMAL = "normal";
        public static final String ELITE = "elite";

        private Vaults() {}
    }

    /** Counter category {@code gearDropsByTier}. */
    public static final class GearDropsByTier {
        public static final String CAT = "gearDropsByTier";

        private GearDropsByTier() {}
    }

    /** Counter category {@code pureDropsByTier}. */
    public static final class PureDropsByTier {
        public static final String CAT = "pureDropsByTier";

        private PureDropsByTier() {}
    }

    /** Counter category {@code fish}. */
    public static final class FishCounts {
        public static final String CAT = "fish";

        private FishCounts() {}
    }

    /** Counter category {@code fishByName}. */
    public static final class FishByName {
        public static final String CAT = "fishByName";

        private FishByName() {}
    }

    /** Counter category {@code ores}. */
    public static final class Ores {
        public static final String CAT = "ores";

        private Ores() {}
    }

    /** Counter category {@code rifts}. */
    public static final class Rifts {
        public static final String CAT = "rifts";
        public static final String EXPIRED = "expired";
        public static final String COMPLETED = "completed";
        public static final String JOINED = "joined";

        private Rifts() {}
    }

    /** Counter category {@code orbs}. */
    public static final class Orbs {
        public static final String CAT = "orbs";

        private Orbs() {}
    }

    /** Counter category {@code keyFragments}. */
    public static final class KeyFragments {
        public static final String CAT = "keyFragments";
        public static final String UTOTAL = "_total";

        private KeyFragments() {}
    }

    /** Counter category {@code riftFragments}. */
    public static final class RiftFragments {
        public static final String CAT = "riftFragments";
        public static final String UTOTAL = "_total";

        private RiftFragments() {}
    }

    /** Counter category {@code namedEliteKills}. */
    public static final class NamedEliteKills {
        public static final String CAT = "namedEliteKills";

        private NamedEliteKills() {}
    }

    /** Counter category {@code drops}. */
    public static final class Drops {
        public static final String CAT = "drops";
        public static final String GEM_POUCHES = "gemPouches";
        public static final String RIFT_FRAGMENTS = "riftFragments";
        public static final String ORE = "ore";
        public static final String FISH = "fish";
        public static final String PARCHMENTS = "parchments";
        public static final String KEY_FRAGMENTS = "keyFragments";
        public static final String GEAR = "gear";
        public static final String ORBS = "orbs";
        public static final String TABLETS = "tablets";
        public static final String ENCHANT_SCROLLS = "enchantScrolls";
        public static final String POTIONS = "potions";

        private Drops() {}
    }

    /** Counter category {@code zonesEntered}. */
    public static final class ZonesEntered {
        public static final String CAT = "zonesEntered";

        private ZonesEntered() {}
    }

    /** Counter category {@code areasVisited}. */
    public static final class AreasVisited {
        public static final String CAT = "areasVisited";

        private AreasVisited() {}
    }

    /** Counter category {@code itemsByType}. */
    public static final class ItemsByType {
        public static final String CAT = "itemsByType";

        private ItemsByType() {}
    }

    /** Counter category {@code gearDropsByTierRarity}. */
    public static final class GearDropsByTierRarity {
        public static final String CAT = "gearDropsByTierRarity";

        private GearDropsByTierRarity() {}
    }

    /** Counter category {@code mythicDrops}. */
    public static final class MythicDrops {
        public static final String CAT = "mythicDrops";

        private MythicDrops() {}
    }

    /** Counter category {@code gearDropsByType}. */
    public static final class GearDropsByType {
        public static final String CAT = "gearDropsByType";

        private GearDropsByType() {}
    }

    /** Counter category {@code gearByOrigin}. */
    public static final class GearByOrigin {
        public static final String CAT = "gearByOrigin";

        private GearByOrigin() {}
    }

    /** Counter category {@code pureDropsByOrigin}. */
    public static final class PureDropsByOrigin {
        public static final String CAT = "pureDropsByOrigin";

        private PureDropsByOrigin() {}
    }

    /** Counter category {@code namedEliteGear}. */
    public static final class NamedEliteGear {
        public static final String CAT = "namedEliteGear";

        private NamedEliteGear() {}
    }

    /** Counter category {@code flags}. */
    public static final class Flags {
        public static final String CAT = "flags";
        public static final String DUPLICATED = "duplicated";

        private Flags() {}
    }

    /** Counter category {@code orbsByTier}. */
    public static final class OrbsByTier {
        public static final String CAT = "orbsByTier";

        private OrbsByTier() {}
    }

    /** Counter category {@code oresByTier}. */
    public static final class OresByTier {
        public static final String CAT = "oresByTier";

        private OresByTier() {}
    }

    /** Counter category {@code tablets}. */
    public static final class Tablets {
        public static final String CAT = "tablets";

        private Tablets() {}
    }

    /** Counter category {@code tabletsByType}. */
    public static final class TabletsByType {
        public static final String CAT = "tabletsByType";

        private TabletsByType() {}
    }

    /** Counter category {@code enchantScrolls}. */
    public static final class EnchantScrolls {
        public static final String CAT = "enchantScrolls";

        private EnchantScrolls() {}
    }

    /** Counter category {@code potions}. */
    public static final class Potions {
        public static final String CAT = "potions";

        private Potions() {}
    }

    /** Counter category {@code potionsByForm}. */
    public static final class PotionsByForm {
        public static final String CAT = "potionsByForm";

        private PotionsByForm() {}
    }

    /** Counter category {@code gemPouches}. */
    public static final class GemPouches {
        public static final String CAT = "gemPouches";

        private GemPouches() {}
    }

    /** Counter category {@code parchments}. */
    public static final class Parchments {
        public static final String CAT = "parchments";
        public static final String UTOTAL = "_total";
        public static final String PVE = "pve";
        public static final String FISHING = "fishing";

        private Parchments() {}
    }

    /** Counter category {@code parchmentsByObjective}. */
    public static final class ParchmentsByObjective {
        public static final String CAT = "parchmentsByObjective";

        private ParchmentsByObjective() {}
    }

    /** Counter category {@code materials}. */
    public static final class Materials {
        public static final String CAT = "materials";

        private Materials() {}
    }

    /** Counter category {@code otherItems}. */
    public static final class OtherItems {
        public static final String CAT = "otherItems";

        private OtherItems() {}
    }

    /** Counter category {@code gatherSource}. */
    public static final class GatherSource {
        public static final String CAT = "gatherSource";

        private GatherSource() {}
    }

    /** Counter category {@code gatewayDrops}. */
    public static final class GatewayDrops {
        public static final String CAT = "gatewayDrops";

        private GatewayDrops() {}
    }

    /** Counter category {@code eliteKills}. */
    public static final class EliteKills {
        public static final String CAT = "eliteKills";
        public static final String UTOTAL = "_total";

        private EliteKills() {}
    }

    /** Counter category {@code lootSlimeKills}. */
    public static final class LootSlimeKills {
        public static final String CAT = "lootSlimeKills";
        public static final String UTOTAL = "_total";

        private LootSlimeKills() {}
    }

    private RunCounters() {}
}
