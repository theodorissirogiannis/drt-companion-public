package com.drtheory.companion.feature.capture;

import com.drtheory.companion.api.v0.fact.ChestDiscovered;
import com.drtheory.companion.api.v0.fact.ChestOpened;
import com.drtheory.companion.api.v0.fact.ChestRewarded;
import com.drtheory.companion.api.v0.fact.ChestSeen;
import com.drtheory.companion.api.v0.fact.ChestStateChanged;
import com.drtheory.companion.core.diag.ChannelRow;
import com.drtheory.companion.core.diag.Channels;
import com.drtheory.companion.core.domain.ChestFinder;
import com.drtheory.companion.core.domain.RunCounters.Vaults;
import com.drtheory.companion.core.domain.VaultChests;
import com.drtheory.companion.core.domain.VaultIndex;
import com.drtheory.companion.core.domain.stats.AreaTier;
import com.drtheory.companion.core.domain.stats.LootFacts;
import com.drtheory.companion.core.event.Service;
import com.drtheory.companion.core.io.Json;
import com.drtheory.companion.platform.input.EntitySnapshot;
import com.drtheory.companion.platform.input.Inputs;
import com.drtheory.companion.platform.session.ChestIndex;
import com.drtheory.companion.platform.session.Session;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.TrialSpawnerBlock;
import net.minecraft.world.level.block.VaultBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * DR loot chests. They are {@code minecraft:trial_spawner} blocks ({@code minecraft:vault} is accepted as an alias): found in
 * the block entities of every chunk the map scans ({@link #scanChunk}), in the 17×17×17 box around the player (every 5
 * ticks) and by block updates ({@link #onBlockUpdate}), and typed by the particle in the block's space or just above it
 * (happy_villager = food, end_rod = normal, dragon_breath = elite, {@link VaultChests}). Other end_rod / dragon_breath
 * particles are trails behind horses, players and projectiles and never make a chest. An opening is the "key unlocks a nearby
 * vault" message (nearest chest within 2.5 blocks) or the chest's block state turning to a reward-ejecting one; every state
 * or block change at a known chest is logged as a "chest_state" debug row so a test shows what really happens. One opening
 * reported twice counts once. Legacy dispensers / droppers / chests keep the old run-data rule (typed by particle,
 * "chest_opened" when the tracked block within 8 blocks disappears) but are not map chests. Pickups within chestLootRadius of
 * a chest opened in the last 60 s are tagged as its loot. The map's chest records are made by its subscribers of the chest facts.
 */
public final class ChestTracker {

    public static final class Opened {
        final BlockPos pos;
        public String type;
        private boolean typePending;
        private boolean personalOpening;
        final long t;
        boolean rewarded;

        Opened(BlockPos pos, String type, long t) {
            this.pos = pos;
            this.type = type;
            this.t = t;
        }

        /** When it was opened, epoch ms. */
        public long openedAt() {
            return t;
        }

        /** How far (blocks) the point is from the middle of the chest. */
        public double distanceTo(double x, double y, double z) {
            return Math.sqrt(sq(pos.getX() + 0.5 - x) + sq(pos.getY() + 0.5 - y) + sq(pos.getZ() + 0.5 - z));
        }

        private static double sq(double v) {
            return v * v;
        }

        /** Tells the Statistics module this chest was opened (once the type is known). */
        void announce() {
            announce(false);
        }

        void publishOpening() {
            if (personalOpening || type == null || "unknown".equals(type)) return;
            personalOpening = true;
            StatsFacts.publish(new LootFacts.ChestOpened(
                    t,
                    type == null ? "unknown" : type,
                    AreaTier.at(pos.getX(), pos.getZ()),
                    pos.getX(),
                    pos.getY(),
                    pos.getZ()));
        }

        /** A nearby qualifying reward reached this player's inventory. */
        public void confirmPickup() {
            resolve();
            publishOpening();
        }

        void announce(boolean byClick) {
            if (byClick) publishOpening();
            if (Session.capturing()) {
                Session.eventsWriter()
                        .write(Session.baseRow("chest_opened", t)
                                .put("type", type)
                                .put("byClick", byClick)
                                .put("x", pos.getX())
                                .put("y", pos.getY())
                                .put("z", pos.getZ())
                                .toString());
            }
        }

        /** An opening whose map type is read once the facts published with it were delivered (see {@link #resolve}). */
        static Opened typedLater(BlockPos pos, long t) {
            Opened o = new Opened(pos, null, t);
            o.typePending = true;
            return o;
        }

        /** Reads the pending type from the map's chest index (the facts of the same input are delivered by now). */
        void resolve() {
            if (!typePending) return;
            typePending = false;
            type = typeAt(pos.getX(), pos.getY(), pos.getZ());
            announce();
        }
    }

    private static final Map<BlockPos, String> TYPE = new HashMap<>();
    private static final Map<BlockPos, Long> CLICKED = new HashMap<>();
    private static Set<BlockPos> tracked = new HashSet<>();
    private static final List<Opened> RECENT = new ArrayList<>();
    private static int tick = 0;
    private static final Service<ChestIndex> INDEX = new Service<>();

    /** Installs the map's chest types; without it every chest is "unknown". */
    public static void chestIndex(ChestIndex index) {
        INDEX.install(index);
    }

    /** The map's type of the chest at the block, "unknown" when the map has none (or is absent). */
    private static String typeAt(int x, int y, int z) {
        ChestIndex index = INDEX.get();
        String t = index == null ? null : index.typeAt(x, y, z);
        return t == null ? "unknown" : t;
    }

    private static void publish(Object fact) {
        Inputs.dispatcher().publish(fact);
    }

    /** The vault blocks the client knows (for finding the vault a particle is over). */
    private static final VaultIndex VAULTS = new VaultIndex();

    private static final long RECENT_DEDUPE_MS = 5000L;

    private static BlockPos lastVault = null;
    private static long lastVaultAt = 0;

    static String typeForParticle(String particle) {
        return VaultChests.typeForParticle(particle);
    }

    /** Dispenser / dropper / chest / trapped chest: the old kinds of DR loot chest, whose opening is the block disappearing. */
    private static boolean isLegacyChest(Block b) {
        return b == Blocks.DISPENSER || b == Blocks.DROPPER || b == Blocks.CHEST || b == Blocks.TRAPPED_CHEST;
    }

    private static boolean isChestBlock(Block b) {
        return b == Blocks.DISPENSER
                || b == Blocks.DROPPER
                || b == Blocks.CHEST
                || b == Blocks.TRAPPED_CHEST
                || b == Blocks.VAULT
                || b == Blocks.TRIAL_SPAWNER;
    }

    /**
     * "The key unlocks a nearby vault at x, y, z!" — sent when a vault key is picked up (the key never reaches the
     * inventory). Counted from chat only: vaults.{_total, food, normal, elite}. The type is the message colour
     * (26.3 capture, 32 unlocks): green = food, white = normal, light purple = elite — the same colours as the
     * particles above the vaults.
     */
    public static void vaultUnlocked(int x, int y, int z, String type) {
        long now = System.currentTimeMillis();
        BlockPos pos = new BlockPos(x, y, z);
        if (pos.equals(lastVault) && now - lastVaultAt < 3000L) return; // same message twice
        lastVault = pos;
        lastVaultAt = now;
        RunTracker.count(Vaults.CAT, Vaults.UTOTAL, 1);
        RunTracker.count(Vaults.CAT, type, 1);
        int[] known = VAULTS.nearest(x + 0.5, y + 0.5, z + 0.5, 2.0);
        BlockPos at = known == null ? pos : new BlockPos(known[0], known[1], known[2]);
        // The message colour is only the run stats' type; the map's type comes from the particle over the chest.
        publish(new ChestOpened(at.getX(), at.getY(), at.getZ()));
        Opened recent = recentOpening(at, now);
        if (recent == null) {
            Opened o = new Opened(at, type, now);
            RECENT.add(o); // loot dropped next to it is tagged as vault loot
            o.publishOpening();
        } else {
            if (!recent.personalOpening) recent.type = type;
            recent.typePending = false;
            recent.publishOpening();
        }
        if (Session.capturing())
            Session.eventsWriter()
                    .write(Session.baseRow("vault_unlocked")
                            .put("type", type)
                            .put("x", x)
                            .put("y", y)
                            .put("z", z)
                            .toString());
    }

    /** Fabric AttackBlockCallback / UseBlockCallback. */
    public static void click(BlockPos pos) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || pos == null) return;
        if (isChestBlock(mc.level.getBlockState(pos).getBlock()))
            CLICKED.put(pos.immutable(), System.currentTimeMillis());
    }

    /** The spots (particle id @ floor block) a "chest_probe" row was written for, so each typed spot is probed once. */
    private static final Set<String> PROBED = new HashSet<>();

    /** The level as the chest finder sees it. */
    private static ChestFinder.Probe probe(ClientLevel level) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        return new ChestFinder.Probe() {
            public String block(int x, int y, int z) {
                return BuiltInRegistries.BLOCK
                        .getKey(level.getBlockState(p.set(x, y, z)).getBlock())
                        .toString();
            }
        };
    }

    /**
     * From the ClientPacketListener mixin (handleParticleEvent); main thread. A food / normal / elite particle (happy_villager /
     * end_rod / dragon_breath) over a trial spawner (or vault) block, in its block space or the one above, types that chest and
     * records it with its block id; the first particle at each such spot writes a "chest_probe" debug row. A typed particle
     * with no such block is a trail and is ignored by the map. Other particles are only logged when they are over a known chest.
     */
    public static void onParticle(String particle, double x, double y, double z) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        String type = typeForParticle(particle);
        if (type == null) {
            int[] v = VAULTS.vaultAbove(x, y, z);
            if (v != null)
                Channels.PROBES.write(
                        new ChannelRow.VaultParticle(particle, v[0], v[1], v[2], null, typeAt(v[0], v[1], v[2])));
            return;
        }
        ChestFinder.Found f = ChestFinder.find(x, y, z, probe(mc.level));
        if (f != null) {
            VAULTS.add(f.x(), f.y(), f.z());
            Channels.PROBES.write(
                    new ChannelRow.VaultParticle(particle, f.x(), f.y(), f.z(), type, typeAt(f.x(), f.y(), f.z())));
            if (Channels.PROBES.on()) {
                String spot =
                        particle + "@" + (int) Math.floor(x) + "," + (int) Math.floor(y) + "," + (int) Math.floor(z);
                if (PROBED.size() > 4096) PROBED.clear();
                if (PROBED.add(spot))
                    Channels.PROBES.write(
                            new ChannelRow.ChestProbe(particle, x, y, z, type, f.block(), column(mc.level, x, y, z)));
            }
            publish(new ChestDiscovered(f.x(), f.y(), f.z(), f.block(), type));
        }
        // Legacy run data: a typed dispenser / dropper / chest under the particle (the old "disappeared = opened"
        // rule).
        BlockPos base = BlockPos.containing(x, y, z);
        for (int dy = 0; dy <= 3; dy++) {
            BlockPos at = base.below(dy);
            if (isLegacyChest(mc.level.getBlockState(at).getBlock())) {
                TYPE.put(at.immutable(), type);
                return;
            }
        }
    }

    /** "dx,dy,dz:block[:blockEntityType]" for the 3x5x3 blocks under a particle (dy 0 to -4), ";"-separated. */
    private static String column(ClientLevel level, double x, double y, double z) {
        int bx = (int) Math.floor(x), by = (int) Math.floor(y), bz = (int) Math.floor(z);
        StringBuilder sb = new StringBuilder();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int dy = 0; dy >= -4; dy--)
            for (int dx = -1; dx <= 1; dx++)
                for (int dz = -1; dz <= 1; dz++) {
                    p.set(bx + dx, by + dy, bz + dz);
                    String id = BuiltInRegistries.BLOCK
                            .getKey(level.getBlockState(p).getBlock())
                            .toString();
                    if ("minecraft:air".equals(id)
                            || "minecraft:cave_air".equals(id)
                            || "minecraft:void_air".equals(id)) continue;
                    BlockEntity be = level.getBlockEntity(p);
                    if (sb.length() > 0) sb.append(';');
                    sb.append(dx)
                            .append(',')
                            .append(dy)
                            .append(',')
                            .append(dz)
                            .append(':')
                            .append(id);
                    if (be != null) sb.append(':').append(BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(be.getType()));
                }
        return sb.length() == 0 ? "all air" : sb.toString();
    }

    public static void tick(Minecraft mc) {
        if (mc.level == null || mc.player == null) {
            VAULTS.clear();
            TYPE.clear();
            CLICKED.clear();
            tracked.clear();
            RECENT.clear();
            return;
        }
        for (Opened o : RECENT) o.resolve();
        if (!RECENT.isEmpty()) checkRewards(mc);
        // The box around the player only serves the legacy dispenser rule and is a backup finder of spawners (chunk
        // scans and
        // block updates find them first): every 5 ticks while legacy chests are tracked, else every 100 ticks.
        int every = TYPE.isEmpty() && tracked.isEmpty() ? 100 : 5;
        if ((++tick % every) != 0) return;
        long now = System.currentTimeMillis();
        BlockPos center = mc.player.blockPosition();
        Set<BlockPos> current = new HashSet<>();
        for (BlockPos p : BlockPos.betweenClosed(center.offset(-8, -8, -8), center.offset(8, 8, 8))) {
            BlockState st = mc.level.getBlockState(p);
            Block b = st.getBlock();
            if (isChestBlock(st)) noteChest(p, st);
            else if (isLegacyChest(b)) current.add(p.immutable());
        }
        for (BlockPos pos : tracked) {
            if (current.contains(pos) || !mc.level.isLoaded(pos)) continue;
            if (isLegacyChest(mc.level.getBlockState(pos).getBlock())) continue;
            if (pos.distSqr(center) > 8 * 8 * 3) continue; // just walked out of the box
            Long clicked = CLICKED.get(pos);
            String type = TYPE.get(pos);
            boolean byClick = clicked != null && now - clicked < 10000L;
            Opened opened = new Opened(pos, type, now);
            RECENT.add(opened);
            opened.announce(byClick);
        }
        tracked = current;
        Iterator<Opened> it = RECENT.iterator();
        while (it.hasNext()) if (now - it.next().t > 60000L) it.remove();
        if (CLICKED.size() > 500) CLICKED.clear();
        if (TYPE.size() > 5000) TYPE.clear();
    }

    /**
     * The reward of a chest opened in the last {@value VaultChests#REWARD_WINDOW_MS} ms: a Writable Book item next to it makes it
     * Miscellaneous ({@link VaultChests#isMiscReward}). Scans the client's entities only while such an opening is recent.
     */
    private static void checkRewards(Minecraft mc) {
        long now = System.currentTimeMillis();
        boolean any = false;
        for (Opened o : RECENT) if (!o.rewarded && now - o.t <= VaultChests.REWARD_WINDOW_MS) any = true;
        if (!any) return;
        for (Entity e : EntitySnapshot.of(mc)) {
            if (!(e instanceof ItemEntity ie) || ie.getItem().isEmpty()) continue;
            String id = BuiltInRegistries.ITEM.getKey(ie.getItem().getItem()).toString();
            if (!VaultChests.MISC_REWARD_ITEM.equals(id)) continue;
            for (Opened o : RECENT) {
                if (o.rewarded
                        || !VaultChests.isMiscReward(
                                id, e.getX(), e.getY(), e.getZ(), o.pos.getX(), o.pos.getY(), o.pos.getZ(), now - o.t))
                    continue;
                o.rewarded = true;
                publish(new ChestRewarded(o.pos.getX(), o.pos.getY(), o.pos.getZ()));
            }
        }
    }

    /** Trial spawner or vault: a map chest block. */
    private static boolean isChestBlock(BlockState st) {
        return st.is(Blocks.TRIAL_SPAWNER) || st.is(Blocks.VAULT);
    }

    /** The block state's name ("ejecting_reward", "active" ...) of a chest block. */
    private static String stateName(BlockState st) {
        return st.is(Blocks.VAULT)
                ? st.getValue(VaultBlock.STATE).getSerializedName()
                : st.getValue(TrialSpawnerBlock.STATE).getSerializedName();
    }

    private static boolean ominous(BlockState st) {
        return st.is(Blocks.VAULT) ? st.getValue(VaultBlock.OMINOUS) : st.getValue(TrialSpawnerBlock.OMINOUS);
    }

    private static String blockId(BlockState st) {
        return BuiltInRegistries.BLOCK.getKey(st.getBlock()).toString();
    }

    /** A chest block was found at the position: indexed, and recorded on the map with its block id and state (type unknown until a particle types it). */
    private static void noteChest(BlockPos pos, BlockState st) {
        VAULTS.add(pos.getX(), pos.getY(), pos.getZ());
        // The map keeps its chest record out while world sampling is paused (the run's own bookkeeping above stays).
        publish(new ChestSeen(pos.getX(), pos.getY(), pos.getZ(), blockId(st), stateName(st), ominous(st)));
    }

    /** The chest blocks among a chunk's block entities (called once per chunk the map scans); main thread. */
    public static void scanChunk(LevelChunk chunk) {
        for (BlockEntity be : chunk.getBlockEntities().values()) {
            BlockState st = be.getBlockState();
            if (isChestBlock(st)) noteChest(be.getBlockPos(), st);
        }
    }

    /**
     * From the ClientLevel mixin on every block update: a chest block appearing, changing state or being replaced. Every change at a
     * known chest position is a "chest_state" debug row. A change into a reward-ejecting state (or the block going away) is an
     * opening, counted once even when the unlock message reports it too.
     */
    public static void onBlockUpdate(BlockPos pos, BlockState oldState, BlockState newState) {
        boolean was = isChestBlock(oldState), is = isChestBlock(newState);
        boolean known = VAULTS.contains(pos.getX(), pos.getY(), pos.getZ());
        if (!was && !is && !known) return;
        String os = was ? stateName(oldState) : null, ns = is ? stateName(newState) : null;
        if (known || was || is) {
            Channels.PROBES.write(new ChannelRow.ChestState(
                    pos.getX(),
                    pos.getY(),
                    pos.getZ(),
                    blockId(oldState),
                    blockId(newState),
                    os,
                    ns,
                    is && ominous(newState)));
        }
        boolean opened;
        if (is) {
            VAULTS.add(pos.getX(), pos.getY(), pos.getZ());
            publish(new ChestStateChanged(
                    pos.getX(), pos.getY(), pos.getZ(), blockId(newState), ns, ominous(newState)));
            opened = VaultChests.opensOn(os, ns);
        } else {
            VAULTS.remove(pos.getX(), pos.getY(), pos.getZ());
            opened = was; // the chest block was replaced: gone, opened
        }
        if (opened) {
            publish(new ChestOpened(pos.getX(), pos.getY(), pos.getZ()));
            long now = System.currentTimeMillis();
            BlockPos at = pos.immutable();
            if (!recentAt(at, now))
                RECENT.add(Opened.typedLater(at, now)); // the map has recorded the opening once this input is done
        }
    }

    private static boolean recentAt(BlockPos pos, long now) {
        return recentOpening(pos, now) != null;
    }

    private static Opened recentOpening(BlockPos pos, long now) {
        for (int i = RECENT.size() - 1; i >= 0; i--) {
            Opened o = RECENT.get(i);
            if (now - o.t > RECENT_DEDUPE_MS) break;
            if (o.pos.equals(pos)) return o;
        }
        return null;
    }

    /** The chest opened in the last 60 s within chestLootRadius of (x,y,z), or null. */
    public static Opened lootOf(double x, double y, double z) {
        double r = RunSettings.CHEST_LOOT_RADIUS.get();
        for (int i = RECENT.size() - 1; i >= 0; i--) {
            Opened o = RECENT.get(i);
            double dx = o.pos.getX() + 0.5 - x, dy = o.pos.getY() + 0.5 - y, dz = o.pos.getZ() + 0.5 - z;
            if (dx * dx + dy * dy + dz * dz <= r * r) return o;
        }
        return null;
    }

    public static Json toJson(Opened o) {
        o.resolve();
        return Json.obj()
                .put("type", o.type)
                .put("msSinceOpen", System.currentTimeMillis() - o.t)
                .put("x", o.pos.getX())
                .put("y", o.pos.getY())
                .put("z", o.pos.getZ());
    }

    private ChestTracker() {}
}
