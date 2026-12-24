package com.drtheory.companion.api.v0.ui;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.core.id.Id;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The named palettes of colours that come from game data: item rarity, tier, Dungeon Realms' text colour codes and the
 * health ramp. Each entry is a {@link ColourToken} ({@code drtcompanion:palette/<name>}) with today's value, so a theme can
 * restyle it like any other token; a module never draws with a raw ARGB. Experimental (API v0).
 */
public final class DataPalettes {

    private static final Logger LOG = LoggerFactory.getLogger("drtcompanion/palette");
    private static final Id OWNER = Id.of("palette");

    private static final String[] RARITY_NAMES = {
        "common", "uncommon", "rare", "epic", "legendary", "mythic", "red_mythic"
    };
    private static final int[] TIER_RGB = {0xAAAAAA, 0xFFFFFF, 0x55FF55, 0x55FFFF, 0xFF55FF, 0xFFFF55};
    private static final int[] RARITY_RGB = {0xAAAAAA, 0x55FF55, 0x55FFFF, 0xAA00AA, 0xFFFF55, 0xFFAA00, 0xAA0000};
    private static final ColourToken[] RARITY = new ColourToken[RARITY_RGB.length];
    private static final ColourToken[] TIER = new ColourToken[TIER_RGB.length];
    private static final ColourToken[] TIER_FILL = new ColourToken[TIER_RGB.length];
    private static final String CODES = "0123456789abcdef";
    private static final int[] CODE_RGB = {
        0x000000, 0x0000AA, 0x00AA00, 0x00AAAA, 0xAA0000, 0xAA00AA, 0xFFAA00, 0xAAAAAA,
        0x555555, 0x5555FF, 0x55FF55, 0x55FFFF, 0xFF5555, 0xFF55FF, 0xFFFF55, 0xFFFFFF
    };
    private static final ColourToken[] DR_TEXT = new ColourToken[CODES.length()];

    /** The health ramp: full, half, low. */
    public static final ColourToken HEALTH_FULL = ColourToken.fixed(OWNER, "health_full", 0xFF22C55E);

    public static final ColourToken HEALTH_HALF = ColourToken.fixed(OWNER, "health_half", 0xFFF59E0B);
    public static final ColourToken HEALTH_LOW = ColourToken.fixed(OWNER, "health_low", 0xFFEF4444);

    static {
        for (int i = 0; i < RARITY.length; i++)
            RARITY[i] = ColourToken.fixed(OWNER, "rarity_" + RARITY_NAMES[i], 0xFF000000 | RARITY_RGB[i]);
        for (int t = 0; t < TIER_RGB.length; t++) {
            TIER[t] = ColourToken.fixed(OWNER, "tier_" + t, 0xFF000000 | TIER_RGB[t]);
            TIER_FILL[t] = ColourToken.fixed(OWNER, "tier_fill_" + t, (0x50 << 24) | TIER_RGB[t]);
        }
        for (int i = 0; i < DR_TEXT.length; i++)
            DR_TEXT[i] = ColourToken.fixed(OWNER, "dr_text_" + CODES.charAt(i), 0xFF000000 | CODE_RGB[i]);
    }

    /**
     * The colour of the rarity named {@code name} ({@code common}, {@code uncommon}, {@code rare}, {@code epic},
     * {@code legendary}, {@code mythic}, {@code red_mythic}; case-insensitive), opaque; the common grey for null or an unknown
     * name.
     */
    public static ColourToken rarity(@Nullable String name) {
        if (name != null)
            for (int i = 0; i < RARITY_NAMES.length; i++) if (RARITY_NAMES[i].equalsIgnoreCase(name)) return RARITY[i];
        return RARITY[0];
    }

    /** The text colour (opaque) of tier {@code number} (0, none, to 5); grey outside that. */
    public static ColourToken tier(int number) {
        return TIER[number >= 0 && number < TIER.length ? number : 0];
    }

    /** The translucent wash behind an item icon of tier {@code number} (0 to 5). */
    public static ColourToken tierFill(int number) {
        return TIER_FILL[number >= 0 && number < TIER_FILL.length ? number : 0];
    }

    /** The colour of a Dungeon Realms text colour code ({@code 0}-{@code 9}, {@code a}-{@code f}); grey for any other. */
    public static ColourToken drText(char code) {
        int i = CODES.indexOf(Character.toLowerCase(code));
        return DR_TEXT[i < 0 ? 7 : i];
    }

    /** The health ramp at {@code fraction} (0 to 1): above 0.5 full, above 0.2 half, else low. */
    public static ColourToken health(float fraction) {
        return fraction > 0.5F ? HEALTH_FULL : fraction > 0.2F ? HEALTH_HALF : HEALTH_LOW;
    }

    /**
     * The colour of one status effect (or any game effect), {@code drtcompanion:palette/effect/<namespace>/<path>} with the
     * game's colour as its default: one stable token per effect, so a theme can restyle each by its id. Experimental.
     */
    public static ColourToken effect(Id effect, int gameDefault) {
        return named("effect/" + effect.namespace() + "/" + effect.path(), gameDefault);
    }

    /** The colour of the buff {@code kind} (for example {@code Luck}), {@code palette/buff/<kind>}, with {@code gameDefault}. */
    public static ColourToken buff(String kind, int gameDefault) {
        return named("buff/" + slug(kind), gameDefault);
    }

    /**
     * The colour of an element in DR's charge bar. No element has a known name yet, so each colour keeps its own entry,
     * {@code palette/element/<rrggbb>}; the first use of a colour is logged at debug, so a name can be added for it.
     */
    public static ColourToken element(int rgb) {
        return fallback("element", rgb);
    }

    /**
     * The colour of a dropped item's rarity as the game announced it: the {@link #rarity} entry when {@code rgb} is a rarity
     * colour, else {@code palette/drop/<rrggbb>} (logged once at debug).
     */
    public static ColourToken drop(int rgb) {
        int i = indexOf(RARITY_RGB, rgb & 0xFFFFFF);
        return i >= 0 ? RARITY[i] : fallback("drop", rgb);
    }

    /** The screen-edge tint's colour for {@code rgb} (see {@link #tintName}), at {@code alpha} (0 to 255). */
    public static ColourToken tint(int rgb, int alpha) {
        String name = tintName(rgb);
        return (name != null ? named("tint/" + name, 0xFF000000 | rgb) : fallback("tint", rgb)).withAlphaByte(alpha);
    }

    /** The tint entry's name for a known screen tint colour ({@code low_health}, {@code critical_health}, {@code low_energy}), else null. */
    public static @Nullable String tintName(int rgb) {
        return switch (rgb & 0xFFFFFF) {
            case 0xEAB308 -> "low_health";
            case 0xDC2626 -> "critical_health";
            case 0x22C55E -> "low_energy";
            default -> null;
        };
    }

    private static int indexOf(int[] values, int v) {
        for (int i = 0; i < values.length; i++) if (values[i] == v) return i;
        return -1;
    }

    private static final java.util.Set<String> LOGGED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** A hex-keyed entry for a value no name covers yet; the first use of each is logged at debug. */
    private static ColourToken fallback(String kind, int rgb) {
        String name = kind + "/" + hex(rgb);
        if (LOGGED.add(name)) LOG.debug("palette entry without a name: {}", name);
        return named(name, 0xFF000000 | rgb);
    }

    private static ColourToken named(String name, int argb) {
        return ColourToken.fixed(OWNER, name, argb);
    }

    private static String hex(int rgb) {
        return String.format("%06x", rgb & 0xFFFFFF);
    }

    private static String slug(String text) {
        String s = text.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9_]+", "_");
        return s.isEmpty() ? "unknown" : s;
    }

    private DataPalettes() {}
}
