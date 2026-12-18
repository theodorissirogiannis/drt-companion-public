package com.drtheory.companion.core.domain;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * The id rule for everything the mod names from now on: Minecraft's identifier characters, lower-case {@code a-z},
 * {@code 0-9}, {@code _}, {@code .} and {@code -}. Ids already on disk (world folders from {@code MapWorld.slug}, marker
 * keys from {@code MarkerFilter.slug}) keep their own spelling and are never produced by this.
 */
public final class Ids {

    private static final Pattern OUTSIDE_RULE = Pattern.compile("[^a-z0-9_.-]+");
    private static final Pattern EDGE_UNDERSCORES = Pattern.compile("^_+|_+$");

    /**
     * The id for a name: lower-cased with {@link Locale#ROOT}, every run of characters outside the rule becomes one
     * {@code _}, and {@code _} at either end is dropped. "" when nothing is left (or the name is null).
     */
    public static String slug(String name) {
        if (name == null) return "";
        String lower = name.strip().toLowerCase(Locale.ROOT);
        return EDGE_UNDERSCORES
                .matcher(OUTSIDE_RULE.matcher(lower).replaceAll("_"))
                .replaceAll("");
    }

    private Ids() {}
}
