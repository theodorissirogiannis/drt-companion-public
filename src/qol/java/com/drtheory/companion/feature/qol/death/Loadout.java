package com.drtheory.companion.feature.qol.death;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * What the player carried: the four things the death messages look at. The inventory is empty by the time a death is reported, so the
 * Minecraft side keeps a short history of these ({@link Ring}) and a death uses the one from before it.
 *
 * @param epicDrops epic or better gear that is neither worn nor the weapon in hand
 * @param spear a fishing spear
 * @param pickaxe a pickaxe
 * @param scythe the weapon in hotbar slot 1 is a scythe
 */
public record Loadout(boolean epicDrops, boolean spear, boolean pickaxe, boolean scythe) {

    public static final Loadout NOTHING = new Loadout(false, false, false, false);

    /** The last few loadouts with the time each was taken (oldest first). */
    public static final class Ring {
        private record Entry(long at, Loadout loadout) {}

        private final int capacity;
        private final Deque<Entry> entries = new ArrayDeque<>();

        public Ring(int capacity) {
            this.capacity = capacity;
        }

        public void add(long at, Loadout l) {
            entries.addLast(new Entry(at, l));
            while (entries.size() > capacity) entries.removeFirst();
        }

        /**
         * The newest loadout taken at least {@code margin} ms before {@code deathAt} (the inventory may already have been emptied
         * by then), else the oldest one kept; {@link #NOTHING} when there is none.
         */
        public Loadout before(long deathAt, long margin) {
            Loadout found = null;
            for (Entry e : entries) if (e.at() <= deathAt - margin) found = e.loadout();
            if (found != null) return found;
            return entries.isEmpty() ? NOTHING : entries.peekFirst().loadout();
        }

        public void clear() {
            entries.clear();
        }
    }
}
