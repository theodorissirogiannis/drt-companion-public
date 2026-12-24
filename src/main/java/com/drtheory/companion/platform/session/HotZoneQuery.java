package com.drtheory.companion.platform.session;

import org.jspecify.annotations.Nullable;

/** Offered by the map module: why a death is a hot-zone elite kill. */
public interface HotZoneQuery {
    /**
     * "promoted" / "region" when the elite {@code baseName} that died at (x, y, z) counts as a hot-zone elite kill, or
     * null when it does not.
     */
    @Nullable
    String eliteReason(String uuid, String baseName, double x, double y, double z, long now);
}
