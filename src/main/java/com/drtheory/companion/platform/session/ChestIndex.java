package com.drtheory.companion.platform.session;

import org.jspecify.annotations.Nullable;

/** Offered by the map module: the chest type it knows at a block. */
public interface ChestIndex {
    /** The recorded type of the chest at the block, or null when the map knows none. */
    @Nullable
    String typeAt(int x, int y, int z);
}
