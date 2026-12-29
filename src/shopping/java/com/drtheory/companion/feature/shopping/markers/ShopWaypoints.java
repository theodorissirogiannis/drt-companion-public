package com.drtheory.companion.feature.shopping.markers;

import com.drtheory.companion.core.domain.world.WorldCatalog;
import com.drtheory.companion.feature.shopping.markers.api.ShopMarker;
import com.drtheory.companion.feature.shopping.markers.api.ShopMarkerStore;
import com.drtheory.companion.platform.map.MapPlaces;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;

/**
 * The waypoints of the shops the player marked in the Shops tab, as the {@link MapPlaces} service the module provides (the map
 * draws them like its own, the shopping module only knows its markers): one per marked shop in the dimension the player is in,
 * named after the shop, until the shop is opened.
 */
public final class ShopWaypoints implements MapPlaces {

    /** The colour of a shop waypoint: the gold of the floating frames. */
    static final int GOLD = 0xFFD34D;
    /** The {@code kind} of a shop waypoint. */
    static final String KIND = "shop";

    @Override
    public List<WorldCatalog.Place> places(String mapWorld) {
        List<WorldCatalog.Place> out = new ArrayList<>();
        String dim = ShopMarkerStore.world(Minecraft.getInstance());
        if (dim == null) return out;
        for (ShopMarker m : ShopMarkerStore.markers()) {
            if (!m.marked() || !m.world().equals(dim)) continue;
            out.add(place(m, mapWorld));
        }
        return out;
    }

    /** The waypoint of a marked shop: at the chest's top, filed under the map world the player is in. */
    static WorldCatalog.Place place(ShopMarker m, String mapWorld) {
        return new WorldCatalog.Place(
                "Shop: " + m.label(),
                0,
                (int) Math.floor(m.x()),
                (int) Math.floor(m.y() - ShopMarker.ABOVE_CHEST),
                (int) Math.floor(m.z()),
                mapWorld,
                GOLD,
                KIND);
    }

    /** Takes the mark off the shop a shop waypoint stands for (the waypoint goes with it); nothing for any other place. */
    @Override
    public void remove(WorldCatalog.Place p) {
        for (ShopMarker m : ShopMarkerStore.markers()) {
            if (!m.marked() || !place(m, p.world()).equals(p)) continue;
            ShopMarkerStore.unmark(m.owner(), m.world());
            return;
        }
    }

    /** The map menu's row that unmarks the shop of a waypoint. */
    @Override
    public String removeLabel(WorldCatalog.Place p) {
        return "Unmark shop";
    }
}
