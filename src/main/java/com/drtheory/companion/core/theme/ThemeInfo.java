package com.drtheory.companion.core.theme;

import com.drtheory.companion.api.v0.ui.ThemeRole;
import java.util.Map;

/**
 * A theme as the settings page lists it.
 *
 * @param id the theme's id (the value of {@code ui.theme})
 * @param name the display name
 * @param dark whether the theme is dark
 * @param roles every role's colour (ARGB), for swatches (the theme's own accent, before any custom accent)
 */
public record ThemeInfo(String id, String name, boolean dark, Map<ThemeRole, Integer> roles) {

    /** The colour (ARGB) of {@code role}. */
    public int colour(ThemeRole role) {
        return roles.getOrDefault(role, 0);
    }
}
