package com.drtheory.companion.core.theme;

import com.drtheory.companion.api.v0.ui.ThemeRole;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * One theme: the colour (ARGB) of each {@link ThemeRole} it sets and the tokens it overrides one by one.
 *
 * @param id the file's id ({@code [a-z0-9_]+})
 * @param name the display name
 * @param dark whether the theme is dark (text is light on it)
 * @param roles the colour of each role the theme sets (a catalogue entry has every role)
 * @param tokens token id ({@code namespace:path}) to ARGB, overriding the role's colour for that token
 * @param hudPair the id of the dark theme whose backgrounds the world HUD uses under a light theme (white text must stay
 *     readable over it); empty for a dark theme or when the theme names none
 */
public record ThemeDef(
        String id,
        String name,
        boolean dark,
        Map<ThemeRole, Integer> roles,
        Map<String, Integer> tokens,
        String hudPair) {

    /** A theme with no HUD pair. */
    public ThemeDef(String id, String name, boolean dark, Map<ThemeRole, Integer> roles, Map<String, Integer> tokens) {
        this(id, name, dark, roles, tokens, "");
    }

    /** Alpha of a derived hover wash. */
    private static final int HOVER_ALPHA = 0x30;
    /** Alpha of a derived selection wash. */
    private static final int SELECTED_ALPHA = 0x60;

    public ThemeDef {
        roles = roles.isEmpty() ? Map.of() : Map.copyOf(new EnumMap<>(roles));
        tokens = Map.copyOf(tokens);
    }

    /** The colour (ARGB) of {@code role}; 0 when this theme does not set it (a catalogue entry sets every role). */
    public int colour(ThemeRole role) {
        return roles.getOrDefault(role, 0);
    }

    /**
     * This theme with every role set: a role it leaves out is derived ({@code hover} from {@code text}, {@code selected}
     * from {@code accent}) or taken from {@code base}. Empty when {@code base} (or this theme) cannot supply one.
     */
    public Optional<ThemeDef> filled(ThemeDef base) {
        EnumMap<ThemeRole, Integer> all = new EnumMap<>(ThemeRole.class);
        all.putAll(roles);
        for (ThemeRole r : ThemeRole.values()) {
            if (all.containsKey(r)) continue;
            Integer v = derived(r, all);
            if (v == null) v = base.roles.get(r);
            if (v == null) return Optional.empty();
            all.put(r, v);
        }
        return Optional.of(new ThemeDef(id, name, dark, all, tokens, hudPair));
    }

    private static @Nullable Integer derived(ThemeRole r, Map<ThemeRole, Integer> have) {
        if (r == ThemeRole.HOVER && have.containsKey(ThemeRole.TEXT)) {
            return (HOVER_ALPHA << 24) | (have.get(ThemeRole.TEXT) & 0xFFFFFF);
        }
        if (r == ThemeRole.SELECTED && have.containsKey(ThemeRole.ACCENT)) {
            return (SELECTED_ALPHA << 24) | (have.get(ThemeRole.ACCENT) & 0xFFFFFF);
        }
        return null;
    }
}
