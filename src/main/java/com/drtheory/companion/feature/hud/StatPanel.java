package com.drtheory.companion.feature.hud;

import com.drtheory.companion.core.domain.RunCounters.Altars;
import com.drtheory.companion.core.domain.RunCounters.BeaconsCounts;
import com.drtheory.companion.core.domain.RunCounters.Drops;
import com.drtheory.companion.core.domain.RunCounters.Dungeons;
import com.drtheory.companion.core.domain.RunCounters.EliteKills;
import com.drtheory.companion.core.domain.RunCounters.Experience;
import com.drtheory.companion.core.domain.RunCounters.Fishing;
import com.drtheory.companion.core.domain.RunCounters.Gateways;
import com.drtheory.companion.core.domain.RunCounters.Gems;
import com.drtheory.companion.core.domain.RunCounters.HotZoneElitesCounts;
import com.drtheory.companion.core.domain.RunCounters.KeyFragments;
import com.drtheory.companion.core.domain.RunCounters.Kills;
import com.drtheory.companion.core.domain.RunCounters.LootSlimeKills;
import com.drtheory.companion.core.domain.RunCounters.Mining;
import com.drtheory.companion.core.domain.RunCounters.NamedEliteKills;
import com.drtheory.companion.core.domain.RunCounters.Parchments;
import com.drtheory.companion.core.domain.RunCounters.PortalShards;
import com.drtheory.companion.core.domain.RunCounters.Procs;
import com.drtheory.companion.core.domain.RunCounters.ProcsBySource;
import com.drtheory.companion.core.domain.RunCounters.Pvp;
import com.drtheory.companion.core.domain.RunCounters.RelicProcs;
import com.drtheory.companion.core.domain.RunCounters.RiftFragments;
import com.drtheory.companion.core.domain.RunCounters.RiftTitans;
import com.drtheory.companion.core.domain.RunCounters.Rifts;
import com.drtheory.companion.core.domain.RunCounters.Vaults;
import com.drtheory.companion.core.io.BundledJson;
import com.drtheory.companion.core.io.Lang;
import com.drtheory.companion.ui.Theme;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The stat sections shared by the HUD and the Run history window, so both look and read the same:
 * LOOT · COMBAT · MULTIPLIER PROCS · PROFESSIONS · RATES. Each cell = icon + muted label + bright value, drawn at
 * {@link #TEXT} scale; every value is white; a cell that does not fit half the width takes a full row, and one that does not fit a row
 * splits label / value over two lines.
 */
public final class StatPanel {

    /** Where the numbers come from: a live run's Counters or a finished run's JSON row. */
    public interface Source {
        long get(String cat, String key);

        long total(String cat);

        Map<String, Long> map(String cat);
    }

    public static final class Cell {
        public final String id, label, value;
        public final ItemStack icon;
        public final int color;

        Cell(String id, ItemStack icon, String label, String value, int color) {
            this.id = id;
            this.icon = icon;
            this.label = label;
            this.value = value;
            this.color = color;
        }
    }

    public static final class Section {
        public final String id, title;
        public final List<Cell> cells = new ArrayList<>();

        Section(String id, String title) {
            this.id = id;
            this.title = title;
        }

        Section add(String id, ItemStack icon, String label, long v, int color) {
            cells.add(new Cell(id, icon, label, compact(v), color));
            return this;
        }

        Section add(String id, ItemStack icon, String label, String v, int color) {
            cells.add(new Cell(id, icon, label, v, color));
            return this;
        }
    }

    // Palette.
    public static final int LABEL = Theme.MUTED, VALUE = Theme.VALUE, MUTED = 0xFF5D6577, DIVIDER = 0x22FFFFFF;

    /** Cell text scale — one or two letters narrower than the default font so long labels fit a half cell. */
    public static final float TEXT = 0.8F;

    public static final int ROW = 11;

    // The text rules in force for the next draw: the run HUD sets them for its HUD scale (see HudTextScale), everything
    // else keeps the defaults.
    private static float curText = TEXT;
    private static int curRow = ROW, curLabel = LABEL, curMuted = MUTED;
    private static boolean curShadow = false;

    /** Draws the following panels the way the run HUD wants at this HUD scale; call {@link #resetScale()} when done. */
    public static void useHudScale(float hudScale) {
        curText = HudTextScale.text(hudScale);
        curRow = HudTextScale.row(hudScale);
        curLabel = HudTextScale.label(hudScale);
        curMuted = HudTextScale.muted(hudScale);
        curShadow = HudTextScale.boost(hudScale);
    }

    public static void resetScale() {
        curText = TEXT;
        curRow = ROW;
        curLabel = LABEL;
        curMuted = MUTED;
        curShadow = false;
    }

    /** The cell text scale in force. */
    public static float textScale() {
        return curText;
    }
    /** Icon column + minimum label/value gap — kept tight so "Portal shards 1.2k" / "Item Find (Mythic) 12" fit a half cell. */
    static final int ICON_W = 10, GAP = 2;

    // Icons (lazily created: the item registry must exist first).
    private static ItemStack I_GEM,
            I_GEAR,
            I_ORB,
            I_TABLET,
            I_SCROLL,
            I_POTION,
            I_KEY,
            I_RIFT,
            I_KILL,
            I_XP,
            I_NAMED,
            I_ELITE,
            I_SLIME,
            I_SHARD,
            I_DUNGEON,
            I_GEMFIND,
            I_ITEMFIND,
            I_KEYFIND,
            I_ORE,
            I_FISH,
            I_PICK,
            I_ROD,
            I_CLOCK,
            I_GATEWAY,
            I_ALTAR,
            I_LOOTBUFF,
            I_VAULT,
            I_VAULT_FOOD,
            I_VAULT_ELITE,
            I_BEACON,
            I_TREASURE,
            I_ANVIL,
            I_FRACTURE,
            I_ALIGN,
            I_JUNK,
            I_PVP,
            I_SKULL,
            I_PARCHMENT,
            I_TITAN;

    static void initIcons() {
        if (I_GEM != null) return;
        I_GEM = new ItemStack(Items.EMERALD);
        I_GEAR = new ItemStack(Items.DIAMOND_CHESTPLATE);
        I_ORB = new ItemStack(Items.SLIME_BALL);
        I_TABLET = new ItemStack(Items.FILLED_MAP);
        I_SCROLL = new ItemStack(Items.MAP);
        I_POTION = new ItemStack(Items.POTION);
        I_KEY = new ItemStack(Items.IRON_NUGGET);
        I_RIFT = new ItemStack(Items.PRISMARINE_SHARD); // swapped with portal shards (user)
        I_KILL = new ItemStack(Items.IRON_SWORD);
        I_XP = new ItemStack(Items.EXPERIENCE_BOTTLE);
        I_NAMED = new ItemStack(Items.WITHER_SKELETON_SKULL);
        I_ELITE = new ItemStack(Items.SKELETON_SKULL);
        I_SLIME = new ItemStack(Items.MAGMA_CREAM);
        I_SHARD = new ItemStack(Items.PRISMARINE_CRYSTALS); // swapped with rift fragments (user)
        I_DUNGEON = new ItemStack(Items.TOTEM_OF_UNDYING);
        I_GEMFIND = new ItemStack(Items.EMERALD);
        I_ITEMFIND = new ItemStack(Items.NETHER_STAR); // Item Find + Item Find (Mythic) share the star (user)
        I_KEYFIND = new ItemStack(Items.TRIPWIRE_HOOK);
        I_ORE = new ItemStack(Items.COAL_ORE);
        I_FISH = new ItemStack(Items.COD);
        I_PICK = new ItemStack(Items.WOODEN_PICKAXE);
        I_ROD = new ItemStack(Items.FISHING_ROD);
        I_CLOCK = new ItemStack(Items.CLOCK);
        I_GATEWAY = new ItemStack(Items.BLAZE_POWDER);
        I_ALTAR = new ItemStack(Items.END_PORTAL_FRAME);
        I_LOOTBUFF = new ItemStack(Items.GOLD_INGOT);
        I_VAULT = new ItemStack(Items.CHEST);
        I_VAULT_FOOD = new ItemStack(Items.BREAD);
        I_VAULT_ELITE = new ItemStack(Items.ENDER_CHEST);
        I_BEACON = new ItemStack(Items.BEACON);
        I_TREASURE = new ItemStack(Items.GOLD_NUGGET);
        I_ANVIL = new ItemStack(Items.ANVIL);
        I_FRACTURE = new ItemStack(Items.FLINT);
        I_ALIGN = new ItemStack(Items.TOTEM_OF_UNDYING);
        I_JUNK = new ItemStack(Items.STRING);
        I_PARCHMENT = new ItemStack(Items.FILLED_MAP);
        I_TITAN = new ItemStack(Items.POPPED_CHORUS_FRUIT);
        I_PVP = new ItemStack(Items.DIAMOND_SWORD);
        I_SKULL = new ItemStack(Items.SKELETON_SKULL);
    }

    /** Every section with every item (0 until it happens); relic cells only where they apply (see relic()). */
    public static List<Section> sections(Source s, long durationMs) {
        return sections(s, durationMs, false);
    }

    /**
     * Relic perks (2026-11), each with the relic that gives it: {kind counted by ChatEvents.relicKind, label, relic}.
     * A cell shows while that relic is equipped, or once it counted something in the run (so finished runs keep it).
     */
    private static final String[][] RELICS = relics();

    /** {@code data/relic_perks.json}: {@code {"perks": [{"kind", "label", "relic"}]}}. */
    private static String[][] relics() {
        JsonObject doc = BundledJson.object("/assets/drtcompanion/data/relic_perks.json");
        if (doc == null || !doc.has("perks")) return new String[0][];
        List<String[]> out = new ArrayList<>();
        for (JsonElement e : doc.getAsJsonArray("perks")) {
            JsonObject o = e.getAsJsonObject();
            out.add(new String[] {
                o.get("kind").getAsString(),
                o.get("label").getAsString(),
                o.get("relic").getAsString()
            });
        }
        return out.toArray(new String[0][]);
    }

    /** Built on first use (item stacks need the game's registries), once and safely. */
    private static final class RelicIcon {
        static final ItemStack STACK = new ItemStack(Items.AMETHYST_SHARD);

        static {
            STACK.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath("dungeonrealms", "relic"));
        }
    }

    /** listAll: every cell regardless of the relic worn (the settings page lists them all to switch on / off). */
    public static List<Section> sections(Source s, long durationMs, boolean listAll) {
        initIcons();
        String worn = PlayerState.equipped("relic");
        List<Section> out = new ArrayList<>();
        out.add(new Section("LOOT", Lang.get("drtcompanion.stats.section.loot"))
                .add("gems", I_GEM, Lang.get("drtcompanion.stats.cell.gems"), s.get(Gems.CAT, Gems.RECEIVED), VALUE)
                // 26.3: tax shows up as "N gems were generated as a territory bonus for <guild>".
                .add(
                        "gemsTaxed",
                        I_GEM,
                        Lang.get("drtcompanion.stats.cell.gemsTaxed"),
                        s.get(Gems.CAT, Gems.TERRITORY_BONUS) + s.get(Gems.CAT, Gems.TAXED_TO_GUILD),
                        VALUE)
                .add("gear", I_GEAR, Lang.get("drtcompanion.stats.cell.gear"), s.get(Drops.CAT, Drops.GEAR), VALUE)
                .add("orbs", I_ORB, Lang.get("drtcompanion.stats.cell.orbs"), s.get(Drops.CAT, Drops.ORBS), VALUE)
                .add(
                        "tablets",
                        I_TABLET,
                        Lang.get("drtcompanion.stats.cell.tablets"),
                        s.get(Drops.CAT, Drops.TABLETS),
                        VALUE)
                .add(
                        "scrolls",
                        I_SCROLL,
                        Lang.get("drtcompanion.stats.cell.scrolls"),
                        s.get(Drops.CAT, Drops.ENCHANT_SCROLLS),
                        VALUE)
                .add(
                        "potions",
                        I_POTION,
                        Lang.get("drtcompanion.stats.cell.potions"),
                        s.get(Drops.CAT, Drops.POTIONS),
                        VALUE)
                .add(
                        "keyFrags",
                        I_KEY,
                        Lang.get("drtcompanion.stats.cell.keyFrags"),
                        s.get(KeyFragments.CAT, KeyFragments.UTOTAL),
                        VALUE)
                .add(
                        "riftFrags",
                        I_RIFT,
                        Lang.get("drtcompanion.stats.cell.riftFrags"),
                        s.get(RiftFragments.CAT, RiftFragments.UTOTAL),
                        VALUE)
                // Tattered Parchments from mobs (fishing ones are under PROFESSIONS).
                .add(
                        "parchments",
                        I_PARCHMENT,
                        Lang.get("drtcompanion.stats.cell.parchments"),
                        s.get(Parchments.CAT, Parchments.PVE),
                        VALUE));
        out.add(new Section("COMBAT", Lang.get("drtcompanion.stats.section.combat"))
                .add("kills", I_KILL, Lang.get("drtcompanion.stats.cell.kills"), s.get(Kills.CAT, Kills.TOTAL), VALUE)
                .add("xp", I_XP, Lang.get("drtcompanion.stats.cell.xp"), s.get(Experience.CAT, Experience.TOTAL), VALUE)
                .add(
                        "namedElites",
                        I_NAMED,
                        Lang.get("drtcompanion.stats.cell.namedElites"),
                        s.total(NamedEliteKills.CAT),
                        VALUE)
                .add(
                        "elites",
                        I_ELITE,
                        Lang.get("drtcompanion.stats.cell.elites"),
                        s.get(EliteKills.CAT, EliteKills.UTOTAL),
                        VALUE)
                .add(
                        "hotElites",
                        I_ELITE,
                        Lang.get("drtcompanion.stats.cell.hotElites"),
                        s.get(HotZoneElitesCounts.CAT, HotZoneElitesCounts.KILLS),
                        VALUE)
                .add(
                        "hotShards",
                        I_SHARD,
                        Lang.get("drtcompanion.stats.cell.hotShards"),
                        s.get(HotZoneElitesCounts.CAT, HotZoneElitesCounts.SHARDS),
                        VALUE)
                .add(
                        "lootSlimes",
                        I_SLIME,
                        Lang.get("drtcompanion.stats.cell.lootSlimes"),
                        s.get(LootSlimeKills.CAT, LootSlimeKills.UTOTAL),
                        VALUE)
                .add(
                        "portalShards",
                        I_SHARD,
                        Lang.get("drtcompanion.stats.cell.portalShards"),
                        s.get(PortalShards.CAT, PortalShards.TOTAL),
                        VALUE)
                // "X was slain by Y with W" (26.3): players you killed / times a player killed you.
                .add("pvpKills", I_PVP, Lang.get("drtcompanion.stats.cell.pvpKills"), s.get(Pvp.CAT, Pvp.KILLS), VALUE)
                .add(
                        "pvpDeaths",
                        I_SKULL,
                        Lang.get("drtcompanion.stats.cell.pvpDeaths"),
                        s.get(Pvp.CAT, Pvp.DEATHS),
                        VALUE));
        long altarTries = s.get(Altars.CAT, Altars.SUCCESS) + s.get(Altars.CAT, Altars.FAILED);
        out.add(new Section("EVENTS", Lang.get("drtcompanion.stats.section.events"))
                .add(
                        "dungeons",
                        I_DUNGEON,
                        Lang.get("drtcompanion.stats.cell.dungeons"),
                        s.get(Dungeons.CAT, Dungeons.UCOMPLETED),
                        VALUE)
                .add(
                        "rifts",
                        I_RIFT,
                        Lang.get("drtcompanion.stats.cell.rifts"),
                        s.get(Rifts.CAT, Rifts.COMPLETED) + "/" + s.get(Rifts.CAT, Rifts.JOINED),
                        VALUE)
                .add(
                        "gateways",
                        I_GATEWAY,
                        Lang.get("drtcompanion.stats.cell.gateways"),
                        s.get(Gateways.CAT, Gateways.COMPLETED) + "/" + s.get(Gateways.CAT, Gateways.JOINED),
                        VALUE)
                .add(
                        "altars",
                        I_ALTAR,
                        Lang.get("drtcompanion.stats.cell.altars"),
                        s.get(Altars.CAT, Altars.SUCCESS) + "/" + altarTries,
                        VALUE)
                .add(
                        "vaultsFood",
                        I_VAULT_FOOD,
                        Lang.get("drtcompanion.stats.cell.vaultsFood"),
                        s.get(Vaults.CAT, Vaults.FOOD),
                        VALUE)
                .add(
                        "vaults",
                        I_VAULT,
                        Lang.get("drtcompanion.stats.cell.vaults"),
                        s.get(Vaults.CAT, Vaults.NORMAL),
                        VALUE)
                .add(
                        "vaultsElite",
                        I_VAULT_ELITE,
                        Lang.get("drtcompanion.stats.cell.vaultsElite"),
                        s.get(Vaults.CAT, Vaults.ELITE),
                        VALUE)
                .add(
                        "beacons",
                        I_BEACON,
                        Lang.get("drtcompanion.stats.cell.beacons"),
                        s.get(BeaconsCounts.CAT, BeaconsCounts.DESTROYED),
                        VALUE)
                // Rift titan instances (Rift Stone → passage → "Titan Defeated!").
                .add(
                        "riftTitans",
                        I_TITAN,
                        Lang.get("drtcompanion.stats.cell.riftTitans"),
                        s.get(RiftTitans.CAT, RiftTitans.DEFEATED),
                        VALUE));
        out.add(new Section("PROCS", Lang.get("drtcompanion.stats.section.procs"))
                .add(
                        "gemFind",
                        I_GEMFIND,
                        Lang.get("drtcompanion.stats.cell.gemFind"),
                        s.get(Gems.CAT, Gems.GEM_FIND_PROCS),
                        VALUE)
                .add(
                        "itemFind",
                        I_ITEMFIND,
                        Lang.get("drtcompanion.stats.cell.itemFind"),
                        sumPrefix(s.map(Procs.CAT), "Item Find ->", false),
                        VALUE)
                // Item Find (Mythic) == mythic procs (user): every proc whose result was a mythic drop.
                .add(
                        "itemFindMythic",
                        I_ITEMFIND,
                        Lang.get("drtcompanion.stats.cell.itemFindMythic"),
                        s.get(Procs.CAT, Procs.MYTHIC),
                        VALUE)
                .add(
                        "keyFind",
                        I_KEYFIND,
                        Lang.get("drtcompanion.stats.cell.keyFind"),
                        s.get(ProcsBySource.CAT, ProcsBySource.KEY_FIND),
                        VALUE)
                // Someone's server-wide Global Loot Buff added an extra drop to one of your kills.
                .add(
                        "lootBuff",
                        I_LOOTBUFF,
                        Lang.get("drtcompanion.stats.cell.lootBuff"),
                        s.get(ProcsBySource.CAT, ProcsBySource.GLOBAL_LOOT_BUFF),
                        VALUE)
                // "Your alignment bonus resulted in a drop." (1.12 wording; any source containing "alignment").
                .add(
                        "alignment",
                        I_ALIGN,
                        Lang.get("drtcompanion.stats.cell.alignment"),
                        sumMatching(s.map(ProcsBySource.CAT), "alignment"),
                        VALUE));
        Section procs = out.get(out.size() - 1);
        for (String[] r : RELICS) {
            long v = s.get(RelicProcs.CAT, r[0]);
            if (listAll || v > 0 || (worn != null && worn.startsWith(r[2])))
                procs.add("relic." + r[0], RelicIcon.STACK, r[1], v, VALUE);
        }
        out.add(new Section("PROFESSIONS", Lang.get("drtcompanion.stats.section.professions"))
                .add("ore", I_ORE, Lang.get("drtcompanion.stats.cell.ore"), s.get(Mining.CAT, Mining.ORE_MINED), VALUE)
                .add(
                        "fish",
                        I_FISH,
                        Lang.get("drtcompanion.stats.cell.fish"),
                        s.get(Fishing.CAT, Fishing.FISH_CAUGHT),
                        VALUE)
                .add(
                        "miningXp",
                        I_PICK,
                        Lang.get("drtcompanion.stats.cell.miningXp"),
                        s.get(Mining.CAT, Mining.XP),
                        VALUE)
                .add(
                        "fishingXp",
                        I_ROD,
                        Lang.get("drtcompanion.stats.cell.fishingXp"),
                        s.get(Fishing.CAT, Fishing.XP),
                        VALUE)
                // Pickaxe procs (26.3 chat): saves, Double / Triple Find, Gem Find (gems found), Treasure Find,
                // Durability, Fracturing.
                .add(
                        "successChance",
                        I_PICK,
                        Lang.get("drtcompanion.stats.cell.successChance"),
                        s.get(Mining.CAT, Mining.ORE_SAVED),
                        VALUE)
                .add(
                        "doubleFind",
                        I_ORE,
                        Lang.get("drtcompanion.stats.cell.doubleFind"),
                        s.get(Mining.CAT, Mining.DOUBLE_FIND),
                        VALUE)
                .add(
                        "tripleFind",
                        I_ORE,
                        Lang.get("drtcompanion.stats.cell.tripleFind"),
                        s.get(Mining.CAT, Mining.TRIPLE_FIND),
                        VALUE)
                .add(
                        "miningGemFind",
                        I_GEM,
                        Lang.get("drtcompanion.stats.cell.miningGemFind"),
                        s.get(Mining.CAT, Mining.GEM_FIND)
                                + (s.get(Mining.CAT, Mining.GEM_FIND_GEMS) > 0
                                        ? " \u00a77(" + s.get(Mining.CAT, Mining.GEM_FIND_GEMS) + "g)"
                                        : ""),
                        VALUE)
                .add(
                        "treasureFind",
                        I_TREASURE,
                        Lang.get("drtcompanion.stats.cell.treasureFind"),
                        s.get(Mining.CAT, Mining.TREASURE_FIND),
                        VALUE)
                .add(
                        "durability",
                        I_ANVIL,
                        Lang.get("drtcompanion.stats.cell.durability"),
                        s.get(Mining.CAT, Mining.DURABILITY_SAVES),
                        VALUE)
                .add(
                        "fracturing",
                        I_FRACTURE,
                        Lang.get("drtcompanion.stats.cell.fracturing"),
                        s.get(Mining.CAT, Mining.FRACTURED),
                        VALUE)
                // Glove RESURGENCE: "ORE RESPAWNED".
                .add(
                        "resurgence",
                        I_ORE,
                        Lang.get("drtcompanion.stats.cell.resurgence"),
                        s.get(Mining.CAT, Mining.RESURGENCE),
                        VALUE)
                // Spear fishing procs (26.3 chat).
                .add(
                        "fishSaves",
                        I_ROD,
                        Lang.get("drtcompanion.stats.cell.fishSaves"),
                        s.get(Fishing.CAT, Fishing.FISH_SAVED),
                        VALUE)
                .add(
                        "fishDouble",
                        I_FISH,
                        Lang.get("drtcompanion.stats.cell.fishDouble"),
                        s.get(Fishing.CAT, Fishing.DOUBLE_FIND),
                        VALUE)
                .add(
                        "fishTriple",
                        I_FISH,
                        Lang.get("drtcompanion.stats.cell.fishTriple"),
                        s.get(Fishing.CAT, Fishing.TRIPLE_FIND),
                        VALUE)
                .add(
                        "fishFortune",
                        I_FISH,
                        Lang.get("drtcompanion.stats.cell.fishFortune"),
                        s.get(Fishing.CAT, Fishing.FORTUNE),
                        VALUE)
                .add(
                        "fishTreasure",
                        I_TREASURE,
                        Lang.get("drtcompanion.stats.cell.fishTreasure"),
                        s.get(Fishing.CAT, Fishing.TREASURE_FIND),
                        VALUE)
                .add(
                        "junkFind",
                        I_JUNK,
                        Lang.get("drtcompanion.stats.cell.junkFind"),
                        s.get(Fishing.CAT, Fishing.JUNK_FIND),
                        VALUE)
                // Lure trinket: "Your Lure drew another Sardine into the pond."
                .add("lure", I_FISH, Lang.get("drtcompanion.stats.cell.lure"), s.get(Fishing.CAT, Fishing.LURE), VALUE)
                .add(
                        "fishParchments",
                        I_PARCHMENT,
                        Lang.get("drtcompanion.stats.cell.fishParchments"),
                        s.get(Parchments.CAT, Parchments.FISHING),
                        VALUE));
        double hours = Math.max(1, durationMs) / 3600000.0;
        out.add(new Section("RATES", Lang.get("drtcompanion.stats.section.rates"))
                .add(
                        "killsPerHour",
                        I_CLOCK,
                        Lang.get("drtcompanion.stats.cell.killsPerHour"),
                        compact(s.get(Kills.CAT, Kills.TOTAL) / hours),
                        VALUE)
                .add(
                        "gemsPerHour",
                        I_CLOCK,
                        Lang.get("drtcompanion.stats.cell.gemsPerHour"),
                        compact(s.get(Gems.CAT, Gems.RECEIVED) / hours),
                        VALUE)
                // Gear only (user): orbs, fragments, scrolls etc. are not "drops" here.
                .add(
                        "dropsPerHour",
                        I_CLOCK,
                        Lang.get("drtcompanion.stats.cell.dropsPerHour"),
                        compact(s.get(Drops.CAT, Drops.GEAR) / hours),
                        VALUE));
        return out;
    }

    /** Sum of map entries whose key starts with prefix; mythic results excluded unless includeMythic. */
    /** Sum of the entries whose key contains `part` (case-insensitive). */
    private static long sumMatching(Map<String, Long> m, String part) {
        long t = 0;
        for (Map.Entry<String, Long> e : m.entrySet())
            if (e.getKey().toLowerCase(Locale.ROOT).contains(part)) t += e.getValue();
        return t;
    }

    private static long sumPrefix(Map<String, Long> m, String prefix, boolean includeMythic) {
        long t = 0;
        for (Map.Entry<String, Long> e : m.entrySet()) {
            if (!e.getKey().startsWith(prefix)) continue;
            if (!includeMythic && e.getKey().contains("mythic")) continue;
            t += e.getValue();
        }
        return t;
    }

    /**
     * Lays out (and when draw = true, renders) the sections at (x, y) in width w. Returns the height used.
     * applyLayout = true honours the HUD on/off switches (HUD); false shows everything (Run history).
     */
    public static int draw(
            GuiGraphicsExtractor g,
            Font fr,
            List<Section> sections,
            int x,
            int y,
            int w,
            boolean draw,
            boolean applyLayout) {
        int cy = y;
        int colW = (w - 4) / 2;
        for (Section sec : sections) {
            if (applyLayout && !HudLayout.sectionOn(sec.id)) continue;
            List<Cell> cells = new ArrayList<>();
            for (Cell c : sec.cells) if (!applyLayout || HudLayout.itemOn(sec.id, c.id)) cells.add(c);
            if (cells.isEmpty()) continue;
            if (draw) {
                g.fill(x - 2, cy, x + w + 2, cy + 1, DIVIDER);
                text(g, fr, "§l" + sec.title, x, cy + 4, curMuted, curShadow);
            }
            cy += 13 + (curRow - ROW);
            int col = 0;
            for (Cell c : cells) {
                int need = ICON_W + width(fr, c.label) + GAP + width(fr, c.value);
                if (need <= colW) {
                    if (draw) cell(g, fr, c, x + col * (colW + 4), cy, colW, false);
                    if (++col == 2) {
                        col = 0;
                        cy += curRow;
                    }
                } else {
                    if (col == 1) {
                        col = 0;
                        cy += curRow;
                    }
                    boolean twoLine = need > w;
                    if (draw) cell(g, fr, c, x, cy, w, twoLine);
                    cy += twoLine ? curRow * 2 : curRow;
                }
            }
            if (col == 1) cy += curRow;
            cy += 2;
        }
        return cy - y;
    }

    private static void cell(GuiGraphicsExtractor g, Font fr, Cell c, int cx, int cy, int w, boolean twoLine) {
        icon(g, c.icon, cx, cy - 1, 0.5F * curText / TEXT);
        text(g, fr, c.label, cx + ICON_W, cy + 1, curLabel, curShadow);
        int vy = twoLine ? cy + 1 + curRow : cy + 1;
        text(g, fr, c.value, cx + w - 1 - width(fr, c.value), vy, c.color, true);
    }

    /** Width of s at the cell text scale. */
    public static int width(Font fr, String s) {
        return (int) Math.ceil(fr.width(s) * curText);
    }

    public static void text(GuiGraphicsExtractor g, Font fr, String s, int x, int y, int color, boolean shadow) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(curText, curText);
        g.text(fr, s, 0, 0, color, shadow);
        g.pose().popMatrix();
    }

    public static void icon(GuiGraphicsExtractor g, ItemStack stack, int x, int y, float s) {
        if (stack == null || stack.isEmpty()) return;
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(s, s);
        g.item(stack, 0, 0);
        g.pose().popMatrix();
    }

    /**
     * Word-wrap a §-coded string to maxWidth pixels (unscaled font width), carrying the active colour / format codes
     * onto continuation lines.
     */
    public static List<String> wrap(Font fr, String s, int maxWidth) {
        List<String> out = new ArrayList<>();
        if (s == null || s.isEmpty()) {
            out.add("");
            return out;
        }
        StringBuilder line = new StringBuilder();
        for (String word : s.split(" ")) {
            String candidate = line.length() == 0 ? word : line + " " + word;
            if (line.length() > 0 && fr.width(candidate) > maxWidth) {
                out.add(line.toString());
                line = new StringBuilder(activeCodes(line.toString())).append(word);
            } else {
                line = new StringBuilder(candidate);
            }
            while (fr.width(line.toString()) > maxWidth && line.length() > 1) {
                // a single word longer than the line: hard-cut it
                String cut = fr.plainSubstrByWidth(line.toString(), maxWidth);
                if (cut.isEmpty()) break;
                out.add(cut);
                line = new StringBuilder(activeCodes(cut)).append(line.substring(cut.length()));
            }
        }
        if (line.length() > 0) out.add(line.toString());
        return out;
    }

    /** The colour + format codes in effect at the end of s (a colour code resets formats, §r resets all). */
    static String activeCodes(String s) {
        String color = "";
        StringBuilder fmt = new StringBuilder();
        for (int i = 0; i + 1 < s.length(); i++) {
            if (s.charAt(i) != '\u00a7') continue;
            char c = Character.toLowerCase(s.charAt(i + 1));
            if ("0123456789abcdef".indexOf(c) >= 0) {
                color = "\u00a7" + c;
                fmt.setLength(0);
            } else if (c == 'r') {
                color = "";
                fmt.setLength(0);
            } else if ("klmno".indexOf(c) >= 0) fmt.append('\u00a7').append(c);
        }
        return color + fmt;
    }

    public static String compact(double v) {
        if (v >= 1_000_000) return trim(v / 1_000_000) + "m";
        if (v >= 10_000) return Math.round(v / 1000) + "k";
        if (v >= 1_000) return trim(v / 1000) + "k";
        return String.valueOf(Math.round(v));
    }

    private static String trim(double v) {
        String s = String.format("%.1f", v);
        return s.endsWith(".0") ? s.substring(0, s.length() - 2) : s;
    }

    private StatPanel() {}
}
