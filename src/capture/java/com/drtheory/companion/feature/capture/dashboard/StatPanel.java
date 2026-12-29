package com.drtheory.companion.feature.capture.dashboard;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.api.v0.ui.Painter;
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
import com.drtheory.companion.feature.capture.dashboard.api.PanelSource;
import com.drtheory.companion.platform.session.PlayerState;
import com.drtheory.companion.ui.CoreTokens;
import com.drtheory.companion.ui.ScaledText;
import com.drtheory.companion.ui.TextScale;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The stat sections shared by the HUD and the Run history window, so both look and read the same:
 * LOOT · COMBAT · MULTIPLIER PROCS · PROFESSIONS · RATES. Each cell = icon + muted label + bright value, drawn at
 * {@link ScaledText#TEXT} scale; every value is white; a cell that does not fit half the width takes a full row, and one that does not fit a row
 * splits label / value over two lines.
 */
public final class StatPanel {

    public static final class Cell {
        public final String id, label, value;
        public final ItemStack icon;
        public final ColourToken color;

        Cell(String id, ItemStack icon, String label, String value, ColourToken color) {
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

        Section add(String id, ItemStack icon, String label, long v, ColourToken color) {
            cells.add(new Cell(id, icon, label, ScaledText.compact(v), color));
            return this;
        }

        Section add(String id, ItemStack icon, String label, String v, ColourToken color) {
            cells.add(new Cell(id, icon, label, v, color));
            return this;
        }
    }

    /** The language keys every section and cell (but the relic cells) uses. */
    public static java.util.Set<String> langKeys() {
        java.util.Set<String> used = new java.util.TreeSet<>();
        for (Section s : sections(zeroSource(), 0, true)) {
            used.add("drtcompanion.stats.section." + s.id.toLowerCase(java.util.Locale.ROOT));
            for (Cell c : s.cells) if (!c.id.startsWith("relic.")) used.add("drtcompanion.stats.cell." + c.id);
        }
        return used;
    }

    /** A source that reads zero everywhere: what the layout lists (sections and cells) is the same. */
    public static PanelSource zeroSource() {
        return new PanelSource() {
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
                return java.util.Collections.emptyMap();
            }
        };
    }

    /** Draws the following panels the way the run HUD wants at this HUD scale; call {@link ScaledText#reset()} when done. */
    public static void useHudScale(float hudScale) {
        ScaledText.use(
                TextScale.text(hudScale),
                TextScale.row(hudScale),
                TextScale.label(hudScale),
                TextScale.muted(hudScale),
                TextScale.boost(hudScale));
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

    /**
     * Whether item stacks can be made: the item registries are bound (not while modules register, which runs before
     * that; the settings page then lists the sections without icons).
     */
    static boolean iconsReady() {
        if (I_GEM != null) return true;
        try {
            net.minecraft.server.Bootstrap.checkBootstrapCalled(() -> "stats panel icons");
            new ItemStack(Items.EMERALD);
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    static void initIcons() {
        if (I_GEM != null || !iconsReady()) return;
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
    public static List<Section> sections(PanelSource s, long durationMs) {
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
    public static List<Section> sections(PanelSource s, long durationMs, boolean listAll) {
        initIcons();
        String worn = PlayerState.equipped("relic");
        List<Section> out = new ArrayList<>();
        out.add(new Section("LOOT", Lang.get("drtcompanion.stats.section.loot"))
                .add(
                        "gems",
                        I_GEM,
                        Lang.get("drtcompanion.stats.cell.gems"),
                        s.get(Gems.CAT, Gems.RECEIVED),
                        CoreTokens.VALUE)
                // 26.3: tax shows up as "N gems were generated as a territory bonus for <guild>".
                .add(
                        "gemsTaxed",
                        I_GEM,
                        Lang.get("drtcompanion.stats.cell.gemsTaxed"),
                        s.get(Gems.CAT, Gems.TERRITORY_BONUS) + s.get(Gems.CAT, Gems.TAXED_TO_GUILD),
                        CoreTokens.VALUE)
                .add(
                        "gear",
                        I_GEAR,
                        Lang.get("drtcompanion.stats.cell.gear"),
                        s.get(Drops.CAT, Drops.GEAR),
                        CoreTokens.VALUE)
                .add(
                        "orbs",
                        I_ORB,
                        Lang.get("drtcompanion.stats.cell.orbs"),
                        s.get(Drops.CAT, Drops.ORBS),
                        CoreTokens.VALUE)
                .add(
                        "tablets",
                        I_TABLET,
                        Lang.get("drtcompanion.stats.cell.tablets"),
                        s.get(Drops.CAT, Drops.TABLETS),
                        CoreTokens.VALUE)
                .add(
                        "scrolls",
                        I_SCROLL,
                        Lang.get("drtcompanion.stats.cell.scrolls"),
                        s.get(Drops.CAT, Drops.ENCHANT_SCROLLS),
                        CoreTokens.VALUE)
                .add(
                        "potions",
                        I_POTION,
                        Lang.get("drtcompanion.stats.cell.potions"),
                        s.get(Drops.CAT, Drops.POTIONS),
                        CoreTokens.VALUE)
                .add(
                        "keyFrags",
                        I_KEY,
                        Lang.get("drtcompanion.stats.cell.keyFrags"),
                        s.get(KeyFragments.CAT, KeyFragments.UTOTAL),
                        CoreTokens.VALUE)
                .add(
                        "riftFrags",
                        I_RIFT,
                        Lang.get("drtcompanion.stats.cell.riftFrags"),
                        s.get(RiftFragments.CAT, RiftFragments.UTOTAL),
                        CoreTokens.VALUE)
                // Tattered Parchments from mobs (fishing ones are under PROFESSIONS).
                .add(
                        "parchments",
                        I_PARCHMENT,
                        Lang.get("drtcompanion.stats.cell.parchments"),
                        s.get(Parchments.CAT, Parchments.PVE),
                        CoreTokens.VALUE));
        out.add(new Section("COMBAT", Lang.get("drtcompanion.stats.section.combat"))
                .add(
                        "kills",
                        I_KILL,
                        Lang.get("drtcompanion.stats.cell.kills"),
                        s.get(Kills.CAT, Kills.TOTAL),
                        CoreTokens.VALUE)
                .add(
                        "xp",
                        I_XP,
                        Lang.get("drtcompanion.stats.cell.xp"),
                        s.get(Experience.CAT, Experience.TOTAL),
                        CoreTokens.VALUE)
                .add(
                        "namedElites",
                        I_NAMED,
                        Lang.get("drtcompanion.stats.cell.namedElites"),
                        s.total(NamedEliteKills.CAT),
                        CoreTokens.VALUE)
                .add(
                        "elites",
                        I_ELITE,
                        Lang.get("drtcompanion.stats.cell.elites"),
                        s.get(EliteKills.CAT, EliteKills.UTOTAL),
                        CoreTokens.VALUE)
                .add(
                        "hotElites",
                        I_ELITE,
                        Lang.get("drtcompanion.stats.cell.hotElites"),
                        s.get(HotZoneElitesCounts.CAT, HotZoneElitesCounts.KILLS),
                        CoreTokens.VALUE)
                .add(
                        "hotShards",
                        I_SHARD,
                        Lang.get("drtcompanion.stats.cell.hotShards"),
                        s.get(HotZoneElitesCounts.CAT, HotZoneElitesCounts.SHARDS),
                        CoreTokens.VALUE)
                .add(
                        "lootSlimes",
                        I_SLIME,
                        Lang.get("drtcompanion.stats.cell.lootSlimes"),
                        s.get(LootSlimeKills.CAT, LootSlimeKills.UTOTAL),
                        CoreTokens.VALUE)
                .add(
                        "portalShards",
                        I_SHARD,
                        Lang.get("drtcompanion.stats.cell.portalShards"),
                        s.get(PortalShards.CAT, PortalShards.TOTAL),
                        CoreTokens.VALUE)
                // "X was slain by Y with W" (26.3): players you killed / times a player killed you.
                .add(
                        "pvpKills",
                        I_PVP,
                        Lang.get("drtcompanion.stats.cell.pvpKills"),
                        s.get(Pvp.CAT, Pvp.KILLS),
                        CoreTokens.VALUE)
                .add(
                        "pvpDeaths",
                        I_SKULL,
                        Lang.get("drtcompanion.stats.cell.pvpDeaths"),
                        s.get(Pvp.CAT, Pvp.DEATHS),
                        CoreTokens.VALUE));
        long altarTries = s.get(Altars.CAT, Altars.SUCCESS) + s.get(Altars.CAT, Altars.FAILED);
        out.add(new Section("EVENTS", Lang.get("drtcompanion.stats.section.events"))
                .add(
                        "dungeons",
                        I_DUNGEON,
                        Lang.get("drtcompanion.stats.cell.dungeons"),
                        s.get(Dungeons.CAT, Dungeons.UCOMPLETED),
                        CoreTokens.VALUE)
                .add(
                        "rifts",
                        I_RIFT,
                        Lang.get("drtcompanion.stats.cell.rifts"),
                        s.get(Rifts.CAT, Rifts.COMPLETED) + "/" + s.get(Rifts.CAT, Rifts.JOINED),
                        CoreTokens.VALUE)
                .add(
                        "gateways",
                        I_GATEWAY,
                        Lang.get("drtcompanion.stats.cell.gateways"),
                        s.get(Gateways.CAT, Gateways.COMPLETED) + "/" + s.get(Gateways.CAT, Gateways.JOINED),
                        CoreTokens.VALUE)
                .add(
                        "altars",
                        I_ALTAR,
                        Lang.get("drtcompanion.stats.cell.altars"),
                        s.get(Altars.CAT, Altars.SUCCESS) + "/" + altarTries,
                        CoreTokens.VALUE)
                .add(
                        "vaultsFood",
                        I_VAULT_FOOD,
                        Lang.get("drtcompanion.stats.cell.vaultsFood"),
                        s.get(Vaults.CAT, Vaults.FOOD),
                        CoreTokens.VALUE)
                .add(
                        "vaults",
                        I_VAULT,
                        Lang.get("drtcompanion.stats.cell.vaults"),
                        s.get(Vaults.CAT, Vaults.NORMAL),
                        CoreTokens.VALUE)
                .add(
                        "vaultsElite",
                        I_VAULT_ELITE,
                        Lang.get("drtcompanion.stats.cell.vaultsElite"),
                        s.get(Vaults.CAT, Vaults.ELITE),
                        CoreTokens.VALUE)
                .add(
                        "beacons",
                        I_BEACON,
                        Lang.get("drtcompanion.stats.cell.beacons"),
                        s.get(BeaconsCounts.CAT, BeaconsCounts.DESTROYED),
                        CoreTokens.VALUE)
                // Rift titan instances (Rift Stone → passage → "Titan Defeated!").
                .add(
                        "riftTitans",
                        I_TITAN,
                        Lang.get("drtcompanion.stats.cell.riftTitans"),
                        s.get(RiftTitans.CAT, RiftTitans.DEFEATED),
                        CoreTokens.VALUE));
        out.add(new Section("PROCS", Lang.get("drtcompanion.stats.section.procs"))
                .add(
                        "gemFind",
                        I_GEMFIND,
                        Lang.get("drtcompanion.stats.cell.gemFind"),
                        s.get(Gems.CAT, Gems.GEM_FIND_PROCS),
                        CoreTokens.VALUE)
                .add(
                        "itemFind",
                        I_ITEMFIND,
                        Lang.get("drtcompanion.stats.cell.itemFind"),
                        sumPrefix(s.map(Procs.CAT), "Item Find ->", false),
                        CoreTokens.VALUE)
                // Item Find (Mythic) == mythic procs (user): every proc whose result was a mythic drop.
                .add(
                        "itemFindMythic",
                        I_ITEMFIND,
                        Lang.get("drtcompanion.stats.cell.itemFindMythic"),
                        s.get(Procs.CAT, Procs.MYTHIC),
                        CoreTokens.VALUE)
                .add(
                        "keyFind",
                        I_KEYFIND,
                        Lang.get("drtcompanion.stats.cell.keyFind"),
                        s.get(ProcsBySource.CAT, ProcsBySource.KEY_FIND),
                        CoreTokens.VALUE)
                // Someone's server-wide Global Loot Buff added an extra drop to one of your kills.
                .add(
                        "lootBuff",
                        I_LOOTBUFF,
                        Lang.get("drtcompanion.stats.cell.lootBuff"),
                        s.get(ProcsBySource.CAT, ProcsBySource.GLOBAL_LOOT_BUFF),
                        CoreTokens.VALUE)
                // "Your alignment bonus resulted in a drop." (1.12 wording; any source containing "alignment").
                .add(
                        "alignment",
                        I_ALIGN,
                        Lang.get("drtcompanion.stats.cell.alignment"),
                        sumMatching(s.map(ProcsBySource.CAT), "alignment"),
                        CoreTokens.VALUE));
        Section procs = out.get(out.size() - 1);
        for (String[] r : RELICS) {
            long v = s.get(RelicProcs.CAT, r[0]);
            if (listAll || v > 0 || (worn != null && worn.startsWith(r[2])))
                procs.add("relic." + r[0], iconsReady() ? RelicIcon.STACK : null, r[1], v, CoreTokens.VALUE);
        }
        out.add(new Section("PROFESSIONS", Lang.get("drtcompanion.stats.section.professions"))
                .add(
                        "ore",
                        I_ORE,
                        Lang.get("drtcompanion.stats.cell.ore"),
                        s.get(Mining.CAT, Mining.ORE_MINED),
                        CoreTokens.VALUE)
                .add(
                        "fish",
                        I_FISH,
                        Lang.get("drtcompanion.stats.cell.fish"),
                        s.get(Fishing.CAT, Fishing.FISH_CAUGHT),
                        CoreTokens.VALUE)
                .add(
                        "miningXp",
                        I_PICK,
                        Lang.get("drtcompanion.stats.cell.miningXp"),
                        s.get(Mining.CAT, Mining.XP),
                        CoreTokens.VALUE)
                .add(
                        "fishingXp",
                        I_ROD,
                        Lang.get("drtcompanion.stats.cell.fishingXp"),
                        s.get(Fishing.CAT, Fishing.XP),
                        CoreTokens.VALUE)
                // Pickaxe procs (26.3 chat): saves, Double / Triple Find, Gem Find (gems found), Treasure Find,
                // Durability, Fracturing.
                .add(
                        "successChance",
                        I_PICK,
                        Lang.get("drtcompanion.stats.cell.successChance"),
                        s.get(Mining.CAT, Mining.ORE_SAVED),
                        CoreTokens.VALUE)
                .add(
                        "doubleFind",
                        I_ORE,
                        Lang.get("drtcompanion.stats.cell.doubleFind"),
                        s.get(Mining.CAT, Mining.DOUBLE_FIND),
                        CoreTokens.VALUE)
                .add(
                        "tripleFind",
                        I_ORE,
                        Lang.get("drtcompanion.stats.cell.tripleFind"),
                        s.get(Mining.CAT, Mining.TRIPLE_FIND),
                        CoreTokens.VALUE)
                .add(
                        "miningGemFind",
                        I_GEM,
                        Lang.get("drtcompanion.stats.cell.miningGemFind"),
                        s.get(Mining.CAT, Mining.GEM_FIND)
                                + (s.get(Mining.CAT, Mining.GEM_FIND_GEMS) > 0
                                        ? " \u00a77(" + s.get(Mining.CAT, Mining.GEM_FIND_GEMS) + "g)"
                                        : ""),
                        CoreTokens.VALUE)
                .add(
                        "treasureFind",
                        I_TREASURE,
                        Lang.get("drtcompanion.stats.cell.treasureFind"),
                        s.get(Mining.CAT, Mining.TREASURE_FIND),
                        CoreTokens.VALUE)
                .add(
                        "durability",
                        I_ANVIL,
                        Lang.get("drtcompanion.stats.cell.durability"),
                        s.get(Mining.CAT, Mining.DURABILITY_SAVES),
                        CoreTokens.VALUE)
                .add(
                        "fracturing",
                        I_FRACTURE,
                        Lang.get("drtcompanion.stats.cell.fracturing"),
                        s.get(Mining.CAT, Mining.FRACTURED),
                        CoreTokens.VALUE)
                // Glove RESURGENCE: "ORE RESPAWNED".
                .add(
                        "resurgence",
                        I_ORE,
                        Lang.get("drtcompanion.stats.cell.resurgence"),
                        s.get(Mining.CAT, Mining.RESURGENCE),
                        CoreTokens.VALUE)
                // Spear fishing procs (26.3 chat).
                .add(
                        "fishSaves",
                        I_ROD,
                        Lang.get("drtcompanion.stats.cell.fishSaves"),
                        s.get(Fishing.CAT, Fishing.FISH_SAVED),
                        CoreTokens.VALUE)
                .add(
                        "fishDouble",
                        I_FISH,
                        Lang.get("drtcompanion.stats.cell.fishDouble"),
                        s.get(Fishing.CAT, Fishing.DOUBLE_FIND),
                        CoreTokens.VALUE)
                .add(
                        "fishTriple",
                        I_FISH,
                        Lang.get("drtcompanion.stats.cell.fishTriple"),
                        s.get(Fishing.CAT, Fishing.TRIPLE_FIND),
                        CoreTokens.VALUE)
                .add(
                        "fishFortune",
                        I_FISH,
                        Lang.get("drtcompanion.stats.cell.fishFortune"),
                        s.get(Fishing.CAT, Fishing.FORTUNE),
                        CoreTokens.VALUE)
                .add(
                        "fishTreasure",
                        I_TREASURE,
                        Lang.get("drtcompanion.stats.cell.fishTreasure"),
                        s.get(Fishing.CAT, Fishing.TREASURE_FIND),
                        CoreTokens.VALUE)
                .add(
                        "junkFind",
                        I_JUNK,
                        Lang.get("drtcompanion.stats.cell.junkFind"),
                        s.get(Fishing.CAT, Fishing.JUNK_FIND),
                        CoreTokens.VALUE)
                // Lure trinket: "Your Lure drew another Sardine into the pond."
                .add(
                        "lure",
                        I_FISH,
                        Lang.get("drtcompanion.stats.cell.lure"),
                        s.get(Fishing.CAT, Fishing.LURE),
                        CoreTokens.VALUE)
                .add(
                        "fishParchments",
                        I_PARCHMENT,
                        Lang.get("drtcompanion.stats.cell.fishParchments"),
                        s.get(Parchments.CAT, Parchments.FISHING),
                        CoreTokens.VALUE));
        double hours = Math.max(1, durationMs) / 3600000.0;
        out.add(new Section("RATES", Lang.get("drtcompanion.stats.section.rates"))
                .add(
                        "killsPerHour",
                        I_CLOCK,
                        Lang.get("drtcompanion.stats.cell.killsPerHour"),
                        ScaledText.compact(s.get(Kills.CAT, Kills.TOTAL) / hours),
                        CoreTokens.VALUE)
                .add(
                        "gemsPerHour",
                        I_CLOCK,
                        Lang.get("drtcompanion.stats.cell.gemsPerHour"),
                        ScaledText.compact(s.get(Gems.CAT, Gems.RECEIVED) / hours),
                        CoreTokens.VALUE)
                // Gear only (user): orbs, fragments, scrolls etc. are not "drops" here.
                .add(
                        "dropsPerHour",
                        I_CLOCK,
                        Lang.get("drtcompanion.stats.cell.dropsPerHour"),
                        ScaledText.compact(s.get(Drops.CAT, Drops.GEAR) / hours),
                        CoreTokens.VALUE));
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
    public static int draw(Painter p, List<Section> sections, int x, int y, int w, boolean draw, boolean applyLayout) {
        int cy = y;
        int colW = (w - 4) / 2;
        for (Section sec : sections) {
            if (applyLayout && !DashboardSettings.sectionOn(sec.id)) continue;
            List<Cell> cells = new ArrayList<>();
            for (Cell c : sec.cells) if (!applyLayout || DashboardSettings.itemOn(sec.id, c.id)) cells.add(c);
            if (cells.isEmpty()) continue;
            if (draw) {
                p.fill(x - 2, cy, w + 4, 1, CoreTokens.DIVIDER);
                ScaledText.text(p, "\u00a7l" + sec.title, x, cy + 4, token(ScaledText.muted()), ScaledText.shadow());
            }
            cy += 13 + (ScaledText.row() - ScaledText.ROW);
            int col = 0;
            for (Cell c : cells) {
                int need = ICON_W + ScaledText.width(p, c.label) + GAP + ScaledText.width(p, c.value);
                if (need <= colW) {
                    if (draw) cell(p, c, x + col * (colW + 4), cy, colW, false);
                    if (++col == 2) {
                        col = 0;
                        cy += ScaledText.row();
                    }
                } else {
                    if (col == 1) {
                        col = 0;
                        cy += ScaledText.row();
                    }
                    boolean twoLine = need > w;
                    if (draw) cell(p, c, x, cy, w, twoLine);
                    cy += twoLine ? ScaledText.row() * 2 : ScaledText.row();
                }
            }
            if (col == 1) cy += ScaledText.row();
            cy += 2;
        }
        return cy - y;
    }

    /** The token of one of the text colours {@link ScaledText} holds as an integer (the HUD's bright ones, else the plain ones). */
    private static ColourToken token(int argb) {
        if (argb == TextScale.LABEL_BOOST.argb()) return CoreTokens.LABEL_BOOST;
        if (argb == TextScale.MUTED_BOOST.argb()) return CoreTokens.MUTED_BOOST;
        return argb == TextScale.LABEL.argb() ? CoreTokens.MUTED : CoreTokens.FAINT;
    }

    private static void cell(Painter p, Cell c, int cx, int cy, int w, boolean twoLine) {
        ScaledText.icon(p, c.icon, cx, cy - 1, 0.5F * ScaledText.textScale() / ScaledText.TEXT);
        ScaledText.text(p, c.label, cx + ICON_W, cy + 1, token(ScaledText.label()), ScaledText.shadow());
        int vy = twoLine ? cy + 1 + ScaledText.row() : cy + 1;
        ScaledText.text(p, c.value, cx + w - 1 - ScaledText.width(p, c.value), vy, c.color, true);
    }

    private StatPanel() {}
}
