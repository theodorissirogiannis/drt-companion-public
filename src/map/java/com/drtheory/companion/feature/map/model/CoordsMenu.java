package com.drtheory.companion.feature.map.model;

import com.drtheory.companion.core.domain.world.WorldCatalog;
import java.util.ArrayList;
import java.util.List;

/**
 * The right-click menu on the map: set a waypoint (an ordinary one, or one that is kept: never removed on reaching it) or copy the
 * coordinates of the block it was opened on. Opened on a marker another module draws (a marked shop) it has one more row, to take that
 * marker off ({@link #extraLabel}); opened on a permanent waypoint it has two more, to hide it and to rename it ({@link #KEPT_ITEMS}).
 */
public final class CoordsMenu {

    public static final List<String> ITEMS =
            List.of("Set waypoint here", "Set permanent waypoint here", "Copy coordinates");
    private boolean open;
    private int x, y, bx, bz;
    private Integer floorY;
    /** The extra rows of a menu opened on a permanent waypoint: hide it, rename it. */
    public static final List<String> KEPT_ITEMS = List.of("Hide waypoint", "Rename waypoint");

    private WorldCatalog.Place extra;
    private String extraLabel;
    private WorldCatalog.Place kept;

    /** The rows now: {@link #ITEMS}, and the extra row last when the menu was opened on a marker. */
    public List<String> items() {
        if (extra == null && kept == null) return ITEMS;
        List<String> l = new ArrayList<>(ITEMS);
        if (extra != null) l.add(extraLabel);
        else l.addAll(KEPT_ITEMS);
        return l;
    }

    /** The permanent waypoint the hide and rename rows act on, or null. */
    public WorldCatalog.Place kept() {
        return kept;
    }

    /** The marker the extra row acts on, or null. */
    public WorldCatalog.Place extra() {
        return extra;
    }

    public boolean isOpen() {
        return open;
    }

    public void close() {
        open = false;
    }

    /** Opens at the block (bx, bz) with the floor height shown there (null = unknown), kept inside the window. */
    public void open(int sx, int sy, int bx, int bz, Integer floorY, MapFrame f, int width) {
        open(sx, sy, bx, bz, floorY, f, width, null, null);
    }

    /** As above, with an extra last row {@code extraLabel} that acts on {@code extra} (a marker under the pointer; null for none). */
    public void open(
            int sx,
            int sy,
            int bx,
            int bz,
            Integer floorY,
            MapFrame f,
            int width,
            WorldCatalog.Place extra,
            String extraLabel) {
        open(sx, sy, bx, bz, floorY, f, width, extra, extraLabel, null);
    }

    /** As above; {@code kept} (a permanent waypoint under the pointer, used when there is no {@code extra}) adds the hide and rename rows. */
    public void open(
            int sx,
            int sy,
            int bx,
            int bz,
            Integer floorY,
            MapFrame f,
            int width,
            WorldCatalog.Place extra,
            String extraLabel,
            WorldCatalog.Place kept) {
        this.extra = extra;
        this.extraLabel = extraLabel;
        this.kept = extra == null ? kept : null;
        open = true;
        this.bx = bx;
        this.bz = bz;
        this.floorY = floorY;
        x = Math.min(sx, f.px() + f.pw() - width - 2);
        y = Math.min(sy, f.py() + f.ph() - items().size() * PopupRows.ROW_H - 2);
    }

    public int x() {
        return x;
    }

    public int y() {
        return y;
    }

    public int bx() {
        return bx;
    }

    public int bz() {
        return bz;
    }

    public Integer floorY() {
        return floorY;
    }

    /** 0 = waypoint, 1 = permanent waypoint, 2 = copy, 3 = the extra row (or hide), 4 = rename, -1 = outside the menu. */
    public int choice(double mx, double my, int width) {
        return PopupRows.choice(mx, my, x, width, y, items().size());
    }

    /** The text "Copy coordinates" puts on the clipboard. */
    public String coordsText() {
        return floorY == null ? bx + ", " + bz : bx + ", " + floorY + ", " + bz;
    }
}
