package com.drtheory.companion.app;

import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.feature.map.MapModule;
import com.drtheory.companion.feature.shopping.ShopMarker;
import com.drtheory.companion.feature.shopping.ShopMarkerStore;
import com.drtheory.companion.feature.wiki.WikiData;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;

/**
 * The waypoints of the shops the player marked in the Shops tab (the map module draws them like its own, the shopping module only knows its
 * markers): one per marked shop in the dimension the player is in, named after the shop, until the shop is opened.
 */
final class ShopWaypoints {

    /** The colour of a shop waypoint: the gold of the floating frames. */
    static final int GOLD = 0xFFD34D;
    /** The {@code kind} of a shop waypoint. */
    static final String KIND = "shop";

    static List<WikiData.Place> places() {
        List<WikiData.Place> out = new ArrayList<>();
        if (!Settings.MODULE_SHOPPING.get()) return out;
        String dim = ShopMarkerStore.world(Minecraft.getInstance());
        if (dim == null) return out;
        for (ShopMarker m : ShopMarkerStore.markers()) {
            if (!m.marked() || !m.world().equals(dim)) continue;
            out.add(place(m, MapModule.drawWorld()));
        }
        return out;
    }

    /** The waypoint of a marked shop: at the chest's top, filed under the map world the player is in. */
    static WikiData.Place place(ShopMarker m, String mapWorld) {
        return new WikiData.Place(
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
    static void unmark(WikiData.Place p) {
        for (ShopMarker m : ShopMarkerStore.markers()) {
            if (!m.marked() || !place(m, p.world()).equals(p)) continue;
            ShopMarkerStore.unmark(m.owner(), m.world());
            return;
        }
    }

    /** The map menu's row that unmarks the shop of a waypoint. */
    static String unmarkLabel(WikiData.Place p) {
        return "Unmark shop";
    }

    private ShopWaypoints() {}
}
