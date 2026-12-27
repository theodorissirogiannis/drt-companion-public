package com.drtheory.companion.platform.session;

import com.drtheory.companion.core.domain.CurrentDungeon;
import com.drtheory.companion.core.domain.DrWorlds;
import net.minecraft.client.Minecraft;
import org.jspecify.annotations.Nullable;

/**
 * The one {@link CurrentDungeon} of the game: the dungeon tracker writes it from DR's dungeon chat (with the run module off too), and the
 * kill watch (the tier of a dungeon mob), the T5 helper and the map read it. The name chat gave outlives the dungeon's end for
 * {@link #chatDungeon}: chat names the dungeon a moment before the client sees the new dimension, and the dimension-entry time keeps an
 * earlier run's name out. Not reset on disconnect, as the tracker is not.
 */
public final class SharedDungeon {

    /** Chat may name the dungeon this long before the client sees the new dimension. */
    private static final long CHAT_LEAD_MS = 5000L;

    private static volatile @Nullable CurrentDungeon current;
    private static volatile @Nullable CurrentDungeon last;

    private SharedDungeon() {}

    /** The dungeon chat put the player in, or null when none. */
    public static @Nullable CurrentDungeon get() {
        return current;
    }

    /** Replaces the current dungeon; null when the dungeon is over (its name stays for {@link #chatDungeon}). */
    public static void set(@Nullable CurrentDungeon d) {
        current = d;
        if (d != null) last = d;
    }

    /** Forgets everything (tests). */
    static void clear() {
        current = null;
        last = null;
    }

    /** The tier of the dungeon the player is in now (its dimension is loaded and chat named it), 0 when not in one. */
    public static int activeTier() {
        CurrentDungeon d = current;
        Minecraft mc = Minecraft.getInstance();
        if (d == null || mc == null || mc.level == null) return 0;
        return DrWorlds.isDungeonDimension(mc.level.dimension().identifier().toString()) ? d.tier() : 0;
    }

    /** The name chat gave for the dimension entered at {@code dimSinceMs} (not an earlier run's), else null. */
    public static @Nullable String chatDungeon(long dimSinceMs) {
        CurrentDungeon d = last;
        return d != null && !d.name().isBlank() && d.enteredAt() >= dimSinceMs - CHAT_LEAD_MS ? d.name() : null;
    }
}
