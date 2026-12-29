package com.drtheory.companion.feature.capture.drops;

import com.drtheory.companion.core.io.Json;
import com.drtheory.companion.feature.capture.RunSettings;
import com.drtheory.companion.platform.item.ItemRecord;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;

/**
 * Holds recent pickups (ground stack read from the EntityItem at pickup time) until the matching
 * inventory change shows up, so an acquisition can be labelled source="pickup" with the ground
 * position and the ground-entity NBT (to check whether the server strips NBT on dropped items).
 */
public final class PickupTracker {

    public static final class Pickup {
        final long tick;
        final ItemRecord ground;
        final int amount;
        final double x, y, z;
        final int ageTicks;

        Pickup(long tick, ItemRecord ground, int amount, double x, double y, double z, int ageTicks) {
            this.tick = tick;
            this.ground = ground;
            this.amount = amount;
            this.x = x;
            this.y = y;
            this.z = z;
            this.ageTicks = ageTicks;
        }

        /** Where the item lay and for how long, for linking it to a kill or a chest. */
        ItemFacts.Ground ground() {
            return new ItemFacts.Ground(x, y, z, ageTicks);
        }

        public Json toJson(ItemRecord inInventory, long nowTick) {
            Json j = Json.obj()
                    .put("ticksBeforeInventory", nowTick - tick)
                    .put("amount", amount)
                    .put("x", x)
                    .put("y", y)
                    .put("z", z)
                    .put("cx", ((int) Math.floor(x)) >> 4)
                    .put("cz", ((int) Math.floor(z)) >> 4)
                    .put("groundAgeTicks", ageTicks)
                    .put("groundNbtHash", ground.nbtHash)
                    .put("groundNbtSame", inInventory != null && ground.nbtHash.equals(inInventory.nbtHash));
            if (inInventory == null || !ground.nbtHash.equals(inInventory.nbtHash)) j.put("groundSnbt", ground.snbt);
            return j;
        }
    }

    private static final List<Pickup> PENDING = new ArrayList<>();
    /** Pickups that never matched an inventory change (e.g. absorbed into a full stack we don't key). */
    private static int unmatched = 0;

    /** How many pickups never matched an inventory change. */
    public static int unmatched() {
        return unmatched;
    }

    /** Called from the ClientPacketListener mixin (handleTakeItemEntity) before the entity is removed. */
    public static void onCollect(int itemEntityId, int collectorId, int amount) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || collectorId != mc.player.getId()) return;
        Entity e = mc.level.getEntity(itemEntityId);
        if (!(e instanceof ItemEntity ei)) return; // xp orbs / arrows
        if (ei.getItem().isEmpty()) return;
        add(new Pickup(
                InventoryWatcher.tickCount(),
                new ItemRecord(ei.getItem()),
                amount,
                ei.getX(),
                ei.getY(),
                ei.getZ(),
                ei.getAge()));
    }

    static void add(Pickup p) {
        PENDING.add(p);
    }

    /** Claim the best pending pickup for an item that just appeared: same NBT first, then same kind. */
    static Pickup claim(ItemRecord rec, long nowTick) {
        expire(nowTick);
        Pickup kindMatch = null;
        for (Pickup p : PENDING) {
            if (!p.ground.baseKind().equals(rec.baseKind())) continue;
            if (p.ground.nbtHash.equals(rec.nbtHash)) {
                PENDING.remove(p);
                return p;
            }
            if (kindMatch == null) kindMatch = p;
        }
        if (kindMatch != null) PENDING.remove(kindMatch);
        return kindMatch;
    }

    static void expire(long nowTick) {
        Iterator<Pickup> it = PENDING.iterator();
        while (it.hasNext()) {
            if (nowTick - it.next().tick > RunSettings.PICKUP_MATCH_TICKS.get()) {
                it.remove();
                unmatched++;
            }
        }
    }

    static void clear() {
        PENDING.clear();
    }

    /** On disconnect: no pending pickups, and the unmatched count starts again. */
    public static void reset() {
        clear();
        unmatched = 0;
    }

    private PickupTracker() {}
}
