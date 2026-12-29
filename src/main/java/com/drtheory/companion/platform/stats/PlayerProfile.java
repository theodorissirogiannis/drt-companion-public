package com.drtheory.companion.platform.stats;

import com.drtheory.companion.core.domain.profile.ProfileReading;
import com.drtheory.companion.core.domain.profile.ProfileReading.Page;
import org.jspecify.annotations.Nullable;

/** The newest reading of each Profile menu page for the current character, offered by the capture module. */
public interface PlayerProfile {

    /** The last reading of {@code page} this session for the current character, or null when it was not opened. */
    @Nullable
    ProfileReading latest(Page page);
}
