package com.drtheory.companion.feature.shopping;

import com.drtheory.companion.core.text.Strip;
import com.drtheory.companion.feature.shopping.markers.api.ShopFlag;
import java.util.List;
import net.minecraft.world.phys.Vec3;

/**
 * One look into a player shop (D1): who owns it, where it is, when, what it stocks and which stock matched a flag. Immutable; the
 * module replaces it whenever the stock changes or the nameplate is found. The found-item marker (S4) and the price history (S5)
 * read it through {@code ShoppingModule.current()} and the close listeners.
 *
 * @param openPos where the player stood when the shop opened
 * @param chest   the top centre of the shop's chest block (the one clicked to open it, else the chest below the nameplate), or null
 * @param plate   the shop's nameplate (a {@code text_display} above the chest, or one reading "<owner>'s Shop"), or null when none was found near
 * @param name    the shop's own name: the first line of its nameplate (a renamed shop's plate reads that name, not "<owner>'s Shop"), or null
 */
public record ShopVisit(
        String owner,
        Vec3 openPos,
        Vec3 plate,
        Vec3 chest,
        long time,
        List<ShopScreen.Stock> stock,
        List<ShopHits.Hit> hits,
        String name) {

    public ShopVisit {
        stock = stock == null ? List.of() : List.copyOf(stock);
        hits = hits == null ? List.of() : List.copyOf(hits);
    }

    public ShopVisit(
            String owner,
            Vec3 openPos,
            Vec3 plate,
            Vec3 chest,
            long time,
            List<ShopScreen.Stock> stock,
            List<ShopHits.Hit> hits) {
        this(owner, openPos, plate, chest, time, stock, hits, null);
    }

    public ShopVisit(
            String owner, Vec3 openPos, Vec3 plate, long time, List<ShopScreen.Stock> stock, List<ShopHits.Hit> hits) {
        this(owner, openPos, plate, null, time, stock, hits, null);
    }

    /** The shop's position for the marker: the chest's top centre, else the nameplate; null when neither is known (the player's position is never used). */
    public Vec3 anchor() {
        return chest != null ? chest : plate;
    }

    public ShopVisit withStock(List<ShopScreen.Stock> newStock, List<ShopFlag> flags) {
        return new ShopVisit(owner, openPos, plate, chest, time, newStock, ShopHits.compute(newStock, flags), name);
    }

    public ShopVisit withPlate(Vec3 newPlate) {
        return new ShopVisit(owner, openPos, newPlate, chest, time, stock, hits, name);
    }

    public ShopVisit withChest(Vec3 newChest) {
        return new ShopVisit(owner, openPos, plate, newChest, time, stock, hits, name);
    }

    public ShopVisit withName(String newName) {
        return new ShopVisit(owner, openPos, plate, chest, time, stock, hits, newName);
    }

    /** Whether the block at (x, y, z) is a chest-like container. */
    public interface BlockTest {
        boolean at(int x, int y, int z);
    }

    /** The top centre of the chest closest to the nameplate within 1 block sideways and 5 down from it (the plate floats over its chest), or null. */
    public static Vec3 chestBelow(Vec3 plate, BlockTest isChest) {
        if (plate == null) return null;
        int bx = (int) Math.floor(plate.x), by = (int) Math.floor(plate.y), bz = (int) Math.floor(plate.z);
        Vec3 best = null;
        double bestD = Double.MAX_VALUE;
        for (int dy = 0; dy >= -5; dy--)
            for (int dx = -1; dx <= 1; dx++)
                for (int dz = -1; dz <= 1; dz++) {
                    if (!isChest.at(bx + dx, by + dy, bz + dz)) continue;
                    Vec3 top = new Vec3(bx + dx + 0.5, by + dy + 1, bz + dz + 0.5);
                    double d = top.distanceToSqr(plate);
                    if (d < bestD) {
                        bestD = d;
                        best = top;
                    }
                }
        return best;
    }

    /** How far the nameplate search reaches. */
    public static final double PLATE_RADIUS = 8;

    /** A nameplate text for this owner's shop: "<owner>'s Shop" (the likes line and colours do not matter). */
    public static boolean isPlateOf(String text, String owner) {
        if (text == null || owner == null || owner.isEmpty()) return false;
        return text.contains(owner + "'s Shop") || text.contains(owner + "’s Shop");
    }

    /** The nearest of {@code candidates} (text, position) that is this owner's plate within {@link #PLATE_RADIUS} of {@code from}, or null. */
    public static Vec3 nearestPlate(String owner, Vec3 from, List<PlateCandidate> candidates) {
        Vec3 best = null;
        double bestD = PLATE_RADIUS * PLATE_RADIUS;
        for (PlateCandidate c : candidates) {
            if (!isPlateOf(c.text(), owner)) continue;
            double d = c.pos().distanceToSqr(from);
            if (d <= bestD) {
                bestD = d;
                best = c.pos();
            }
        }
        return best;
    }

    /** How far a nameplate may sit sideways from its chest, and how far below / above the chest's top it floats. */
    static final double PLATE_SIDE = 1.5, PLATE_BELOW = 1, PLATE_ABOVE = 5;

    /**
     * The nameplate of the chest that was clicked: the text display nearest to it within {@link #PLATE_SIDE} blocks sideways and from
     * {@link #PLATE_BELOW} under its top to {@link #PLATE_ABOVE} over it, whatever it reads (a renamed shop's plate reads the shop's
     * name). Null when none is there.
     */
    public static PlateCandidate plateAbove(Vec3 chest, List<PlateCandidate> candidates) {
        if (chest == null) return null;
        PlateCandidate best = null;
        double bestD = Double.MAX_VALUE;
        for (PlateCandidate c : candidates) {
            double dx = c.pos().x - chest.x, dz = c.pos().z - chest.z, dy = c.pos().y - chest.y;
            if (Math.abs(dx) > PLATE_SIDE || Math.abs(dz) > PLATE_SIDE || dy < -PLATE_BELOW || dy > PLATE_ABOVE)
                continue;
            double d = c.pos().distanceToSqr(chest);
            if (d < bestD) {
                bestD = d;
                best = c;
            }
        }
        return best;
    }

    /** The nameplate of a shop: the one above the clicked chest when its place is known, else the nearest one reading "<owner>'s Shop". */
    public static PlateCandidate findPlate(String owner, Vec3 from, Vec3 chest, List<PlateCandidate> candidates) {
        PlateCandidate above = plateAbove(chest, candidates);
        if (above != null) return above;
        Vec3 v = nearestPlate(owner, from, candidates);
        for (PlateCandidate c : candidates) if (c.pos().equals(v) && isPlateOf(c.text(), owner)) return c;
        return null;
    }

    /** The shop's name from a nameplate's text: its first non-blank line without colour codes; null when there is none. */
    public static String shopName(String plateText) {
        if (plateText == null) return null;
        for (String line : plateText.split("\\R")) {
            String t = Strip.strip(line).strip();
            if (!t.isEmpty()) return t;
        }
        return null;
    }

    /** A text display seen in the world. */
    public record PlateCandidate(String text, Vec3 pos) {}
}
