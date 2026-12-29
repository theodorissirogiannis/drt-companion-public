package com.drtheory.companion.core.domain.stats;

import com.drtheory.companion.core.domain.ProcKind;
import com.drtheory.companion.core.domain.event.DomainEvent;
import java.util.List;

/**
 * What the Statistics module counts, as events: capture publishes them as it sees kills, items that come from a kill, proc lines, mined ore,
 * caught fish, opened chests and finished dungeons. Never stores a player's name. Times are epoch ms.
 */
public sealed interface LootFacts extends DomainEvent {

    /** When it happened, epoch ms. */
    long t();

    /** What kind of kill a {@link MobKill} is. */
    enum KillKind {
        NORMAL,
        SLIME,
        REALMBINDER,
        RIFT,
        GATEWAY,
        DUNGEON
    }

    /** What an item that came from a kill is, as the tables tell them apart. */
    enum Category {
        GEAR,
        ARTIFACT,
        TABLET,
        KEY_FRAGMENT,
        VAULT_KEY,
        GEMS,
        PARCHMENT,
        ORB,
        SCROLL,
        OTHER
    }

    /** A kill of yours of tier {@code tier} of {@code mobName} at ({@code x}, {@code z}) in dimension {@code dim}. */
    record MobKill(
            long t,
            String dim,
            int tier,
            String mobName,
            double x,
            double z,
            boolean elite,
            boolean named,
            KillKind kind)
            implements LootFacts {}

    /** An item that belongs to the kill at {@code killT}; {@code itemFind} when an Item Find proc line sits with it. */
    record ItemFromKill(
            long t,
            long killT,
            Category category,
            int tier,
            String itemName,
            boolean itemFind,
            boolean mythic,
            int amount)
            implements LootFacts {
        public ItemFromKill(
                long t, long killT, Category category, int tier, String itemName, boolean itemFind, boolean mythic) {
            this(t, killT, category, tier, itemName, itemFind, mythic, 1);
        }

        public ItemFromKill(long t, long killT, Category category, int tier, String itemName, boolean itemFind) {
            this(t, killT, category, tier, itemName, itemFind, false);
        }
    }

    /** A proc line (Item Find, Treasure Find, Double Find...) with the amount and what it gave. */
    record Proc(long t, ProcKind kind, int amount, String what, Activity activity) implements LootFacts {
        public Proc(long t, ProcKind kind, int amount, String what) {
            this(t, kind, amount, what, null);
        }
    }

    /** A new fragment or tablet received without a direct ground-to-kill link. */
    record MobDropReceipt(long t, String dim, Category category, int tier, String itemName, int amount, boolean pickup)
            implements LootFacts {
        public MobDropReceipt(long t, String dim, Category category, int tier, String itemName, int amount) {
            this(t, dim, category, tier, itemName, amount, false);
        }
    }

    /** A recorded ground pickup whose source does not establish a tablet drop opportunity. */
    record TabletPickup(long t, int tier, String name, int amount) implements LootFacts {}

    /** Gems received from a nearby kill. */
    record GemsReceived(long t, long amount, String dim) implements LootFacts {
        public GemsReceived(long t, long amount) {
            this(t, amount, "");
        }
    }

    /** An ore of tier {@code tier} was mined. */
    record OreMined(long t, int tier, String ore) implements LootFacts {}

    /** {@code count} fish of one kind were caught. */
    record FishCaught(long t, int tier, String fish, int count) implements LootFacts {}

    /** A chest of {@code type} and {@code tier} was opened at ({@code x}, {@code y}, {@code z}). */
    record ChestOpened(long t, String type, int tier, int x, int y, int z) implements LootFacts {}

    /** One item that came out of the chest opened at {@code chestT}. */
    record ChestLootItem(long t, long chestT, Category category, String itemName, int count) implements LootFacts {}

    /** A slime roll and its reward. */
    record SlimeRoll(long t, String reward) implements LootFacts {}

    /** An item of {@code category} picked up that no kill claimed (a parchment of mining or fishing, say). */
    record ItemPicked(long t, Category category, String itemName) implements LootFacts {}

    enum Activity {
        COMBAT,
        MINING,
        FISHING
    }

    /** A Tattered Parchment with a recorded source in its lore. */
    record TreasureScroll(long t, Activity source, int tier) implements LootFacts {
        public TreasureScroll(long t, Activity source) {
            this(t, source, 0);
        }
    }

    /** A tracked reward from a confirmed Treasure Find in a known profession. */
    record ProfessionTreasure(long t, Activity source, String reward) implements LootFacts {}

    /** A Realmbinder spawned a mob; {@code opens} when it opened a portal. */
    record RealmbinderSpawn(long t, boolean opens, int tier) implements LootFacts {
        public RealmbinderSpawn(long t, boolean opens) {
            this(t, opens, 0);
        }
    }

    /** A player-attributed Realmbinder encounter and its first recorded hit. */
    record RealmbinderEncounter(long t, long firstHitT) implements LootFacts {}

    /** A newly appeared portal, correlated to a player's Realmbinder spawn. */
    record PortalAppeared(long t, String outcome) implements LootFacts {}

    /** A confirmed titan reward with its encounter context. */
    record TitanReward(long t, int tier, String grade, String rarity) implements LootFacts {}

    /** A confirmed Headhunter purchase item or merchant replacement. */
    record TrinketResult(long t, String kind, String rarity) implements LootFacts {}

    /** A completed boss and its distinct mythic items. */
    record BossMythics(long t, String dungeon, String boss, java.util.List<String> items) implements LootFacts {}

    /** A rift titan of {@code type} was killed. */
    record TitanKilled(long t, String type) implements LootFacts {}

    /** The Altar gave {@code reward}. */
    record AltarResult(long t, String reward) implements LootFacts {}

    /** A recorded item occurrence. Empty metadata means it was not captured. */
    record AltarItem(
            String name,
            int count,
            int tier,
            String rarity,
            String type,
            String stack,
            String itemId,
            List<String> lore) {
        public AltarItem {
            name = name == null ? "" : name;
            rarity = rarity == null ? "" : rarity;
            type = type == null ? "" : type;
            stack = stack == null ? "" : stack;
            itemId = itemId == null ? "" : itemId;
            lore = lore == null ? List.of() : List.copyOf(lore);
        }

        public AltarItem(String name, int count, int tier, String rarity, String type, String stack) {
            this(name, count, tier, rarity, type, stack, "", List.of());
        }

        public AltarItem(String name, int count) {
            this(name, count, 0, "", "", "");
        }
    }

    /** A completed or cancelled ritual and its ordered item occurrences. */
    record AltarRitual(long t, String outcome, List<AltarItem> offerings, List<AltarItem> rewards, boolean testShard)
            implements LootFacts {
        public AltarRitual {
            offerings = List.copyOf(offerings);
            rewards = List.copyOf(rewards);
        }

        public AltarRitual(long t, String outcome, List<AltarItem> offerings, List<AltarItem> rewards) {
            this(t, outcome, offerings, rewards, false);
        }
    }

    /** A dungeon run finished: its key multipliers, the Transcendent Orbs and items it gave. */
    record DungeonResult(
            long t,
            String dungeon,
            double baseMultiplier,
            double multiplier,
            int transOrbs,
            boolean mythic,
            int killScore,
            int items,
            boolean confirmedGroup)
            implements LootFacts {
        public DungeonResult(
                long t,
                String dungeon,
                double baseMultiplier,
                double multiplier,
                int transOrbs,
                boolean mythic,
                int killScore,
                int items) {
            this(t, dungeon, baseMultiplier, multiplier, transOrbs, mythic, killScore, items, false);
        }

        public boolean eligible() {
            return killScore > 0 || confirmedGroup;
        }
    }
}
