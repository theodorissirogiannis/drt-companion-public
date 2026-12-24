package com.drtheory.companion.core.theme;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.api.v0.ui.ThemeRole;
import com.drtheory.companion.core.config.ModInfo;
import com.drtheory.companion.core.io.LogTag;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;

/**
 * The active theme: the resolver the colour tokens ask ({@link ColourToken#argb()}). A token takes the colour of its role in
 * the active theme; where a role's colour is the one DRT Classic has, the token keeps its own value (so under DRT Classic
 * every token is exactly its default, and a theme that changes only the accent changes only the accent's tokens). A changed
 * role gives the theme's RGB with the token's own alpha. A fixed token (data colours) and a token the theme names are not
 * touched by roles. A token without a role is given the role whose DRT Classic colour is nearest to its default.
 */
public final class ThemeEngine implements ColourToken.Resolver {

    /** The id of the bundled default theme. */
    public static final String CLASSIC_ID = "drt_classic";

    /** Roles a token can be matched to by colour (the washes and the text-on-accent role are only assigned explicitly). */
    private static final List<ThemeRole> NEAREST_CANDIDATES = List.of(
            ThemeRole.BG,
            ThemeRole.BG_POPUP,
            ThemeRole.PANE,
            ThemeRole.FIELD,
            ThemeRole.ROW,
            ThemeRole.EDGE,
            ThemeRole.TEXT,
            ThemeRole.TEXT_DIM,
            ThemeRole.TEXT_FAINT,
            ThemeRole.ACCENT,
            ThemeRole.ON,
            ThemeRole.OFF,
            ThemeRole.SUCCESS,
            ThemeRole.WARNING,
            ThemeRole.DANGER);

    private static volatile @Nullable ThemeDef classic;
    private static volatile Map<String, ThemeDef> catalog = Map.of();
    private static volatile String activeId = CLASSIC_ID;

    /** The custom accent ({@code #RRGGBB}) of {@code ui.themeAccent}; 0 when the theme's own accent is used. */
    private static volatile int customAccent;
    /** Whether the accent hue cycles ({@code ui.themeChroma}). */
    private static volatile boolean chroma;
    /** The engine now installed (null when themes are off). */
    private static volatile @Nullable ThemeEngine current;

    /** The alpha byte of an ARGB colour. */
    private static final int ALPHA_MASK = 0xFF << 24;

    /** The seconds one chroma cycle takes. */
    private static final double CHROMA_SECONDS = 6.0;

    private final ThemeDef base;
    private final ThemeDef active;
    /** The accent in force instead of the theme's (ARGB), with its selection wash and text colour; 0 when none. */
    private volatile int accent;

    private volatile int accentSelected;
    private volatile int accentText;
    /** The engine of the world context (the HUD over the game), see {@link #worldDef}; null on the world engine itself. */
    private @Nullable ThemeEngine world;

    private final ConcurrentHashMap<ColourToken, ThemeRole> nearest = new ConcurrentHashMap<>();

    /** An engine for {@code active} (both themes have every role). */
    public ThemeEngine(ThemeDef base, ThemeDef active) {
        this.base = base;
        this.active = active;
    }

    @Override
    public int resolve(ColourToken token) {
        Integer override = active.tokens().get(token.id().toString());
        if (override != null) return override;
        if (token.isFixed()) return token.defaultArgb();
        ThemeRole role = token.role();
        if (role == null) role = nearest.computeIfAbsent(token, this::nearestRole);
        int now = colourOf(role);
        if (now == base.colour(role)) return token.defaultArgb();
        int alpha = token.defaultArgb() >>> 24;
        if (role == ThemeRole.HOVER && alpha == 0xFF) return opaqueHover(token);
        if ((role == ThemeRole.HOVER || role == ThemeRole.SELECTED) && alpha <= WASH_MAX_ALPHA)
            alpha = washAlpha(alpha, now & 0xFFFFFF);
        return (alpha << 24) | (now & 0xFFFFFF);
    }

    /** A wash with more alpha than this is a highlight with no text on it (the scroll thumb), left as it is. */
    private static final int WASH_MAX_ALPHA = 0x80;

    /**
     * The alpha of a translucent hover or selection wash of colour {@code rgb}: the token's own, lowered until the theme's text still
     * reads on the wash over the field, the row and the background (a custom accent can be any colour).
     */
    private int washAlpha(int alpha, int rgb) {
        int text = colourOf(ThemeRole.TEXT) & 0xFFFFFF;
        int[] under = {
            colourOf(ThemeRole.BG) & 0xFFFFFF, colourOf(ThemeRole.FIELD) & 0xFFFFFF, colourOf(ThemeRole.ROW) & 0xFFFFFF
        };
        return washAlpha(alpha, rgb, under, text);
    }

    static int washAlpha(int alpha, int rgb, int[] under, int text) {
        int a = alpha;
        while (a > 0x08 && !readsOnAll(a, rgb, under, text)) a -= 0x04;
        return a;
    }

    /** The contrast the text must keep on a wash over {@code under}: {@link #HOVER_CONTRAST}, or what the fill itself has, if lower. */
    static double needed(int text, int under) {
        return Math.min(HOVER_CONTRAST, TextTheme.contrast(text, under) - 0.6);
    }

    private static boolean readsOnAll(int alpha, int rgb, int[] under, int text) {
        for (int u : under)
            if (TextTheme.contrast(text, TextTheme.mix(u, rgb, alpha / 255.0)) < needed(text, u)) return false;
        return true;
    }

    /** The contrast the label drawn on a hover fill must keep. */
    static final double HOVER_CONTRAST = 4.5;

    /**
     * An opaque hover fill (a hovered button): a modest step from the nearest of the field and row fills toward the accent, kept
     * so the theme's text still reads on it (the step shrinks until it does). The hover wash role is a translucent colour of the
     * text, which as an opaque fill would be the text colour itself.
     */
    private int opaqueHover(ColourToken token) {
        ThemeRole from = nearestOf(token.defaultArgb(), ThemeRole.FIELD, ThemeRole.ROW);
        int text = colourOf(ThemeRole.TEXT) & 0xFFFFFF;
        int toward = colourOf(ThemeRole.ACCENT) & 0xFFFFFF;
        int out = hoverFill(colourOf(from) & 0xFFFFFF, toward, text);
        if (TextTheme.contrast(text, out) < HOVER_CONTRAST)
            out = hoverFill(colourOf(ThemeRole.FIELD) & 0xFFFFFF, toward, text);
        return ALPHA_MASK | out;
    }

    /** {@code fill} stepped toward {@code toward} by up to 30% while {@code text} keeps {@link #HOVER_CONTRAST} on it. */
    static int hoverFill(int fill, int toward, int text) {
        for (double t = 0.30; t > 0.01; t -= 0.05) {
            int c = TextTheme.mix(fill, toward, t);
            if (TextTheme.contrast(text, c) >= HOVER_CONTRAST) return c;
        }
        return fill;
    }

    private ThemeRole nearestOf(int c, ThemeRole... candidates) {
        ThemeRole best = candidates[0];
        long bestDistance = Long.MAX_VALUE;
        for (ThemeRole r : candidates) {
            int k = base.colour(r);
            long dr = ((c >> 16) & 0xFF) - ((k >> 16) & 0xFF);
            long dg = ((c >> 8) & 0xFF) - ((k >> 8) & 0xFF);
            long db = (c & 0xFF) - (k & 0xFF);
            long d = dr * dr + dg * dg + db * db;
            if (d < bestDistance) {
                bestDistance = d;
                best = r;
            }
        }
        return best;
    }

    /** Roles of the HUD's panels and frames: they come from the dark pair of a light theme. */
    private static final List<ThemeRole> WORLD_SURFACES = List.of(
            ThemeRole.BG,
            ThemeRole.BG_POPUP,
            ThemeRole.PANE,
            ThemeRole.FIELD,
            ThemeRole.ROW,
            ThemeRole.EDGE,
            ThemeRole.HOVER,
            ThemeRole.OFF);

    /** Roles whose colour over the game stays DRT Classic's: text, and the status colours the bars and values use. */
    private static final List<ThemeRole> WORLD_FIXED = List.of(
            ThemeRole.TEXT,
            ThemeRole.TEXT_DIM,
            ThemeRole.TEXT_FAINT,
            ThemeRole.ON,
            ThemeRole.SUCCESS,
            ThemeRole.WARNING,
            ThemeRole.DANGER);

    /**
     * The theme the HUD over the game draws with: {@code active}'s accent (and per-token overrides) on its own panels (a dark
     * theme) or on its {@code hudPair}'s (a light theme, so white text stays readable), with DRT Classic's text and status colours.
     */
    static ThemeDef worldDef(ThemeDef base, ThemeDef active, @Nullable ThemeDef pair) {
        ThemeDef surfaces = !active.dark() && pair != null && pair.dark() ? pair : active;
        EnumMap<ThemeRole, Integer> roles = new EnumMap<>(ThemeRole.class);
        roles.putAll(active.roles());
        for (ThemeRole r : WORLD_SURFACES) roles.put(r, surfaces.colour(r));
        for (ThemeRole r : WORLD_FIXED) roles.put(r, base.colour(r));
        return new ThemeDef(active.id(), active.name(), true, roles, active.tokens(), active.hudPair());
    }

    private int colourOf(ThemeRole role) {
        // The text on an accent fill keeps its colour: TextTheme would turn an exact white or black into the theme's
        // text colour.
        return role == ThemeRole.ACCENT_TEXT ? TextTheme.unmapped(roleColour(role)) : roleColour(role);
    }

    private int roleColour(ThemeRole role) {
        int a = accent;
        if (a != 0) {
            if (role == ThemeRole.ACCENT) return a;
            if (role == ThemeRole.SELECTED) return accentSelected;
            if (role == ThemeRole.ACCENT_TEXT) return accentText;
        }
        return active.colour(role);
    }

    private void accent(int rgb) {
        int opaque = ALPHA_MASK | (rgb & 0xFFFFFF);
        int bg = active.colour(ThemeRole.BG) & 0xFFFFFF;
        accentSelected = (active.colour(ThemeRole.SELECTED) & ALPHA_MASK) | (rgb & 0xFFFFFF);
        int best = bg;
        for (int c : new int[] {0xFFFFFF, 0x000000})
            if (TextTheme.contrast(rgb & 0xFFFFFF, c) > TextTheme.contrast(rgb & 0xFFFFFF, best)) best = c;
        accentText = ALPHA_MASK | best;
        accent = opaque;
    }

    private ThemeRole nearestRole(ColourToken token) {
        int c = token.defaultArgb();
        ThemeRole best = NEAREST_CANDIDATES.get(0);
        long bestDistance = Long.MAX_VALUE;
        for (ThemeRole r : NEAREST_CANDIDATES) {
            int k = base.colour(r);
            long dr = ((c >> 16) & 0xFF) - ((k >> 16) & 0xFF);
            long dg = ((c >> 8) & 0xFF) - ((k >> 8) & 0xFF);
            long db = (c & 0xFF) - (k & 0xFF);
            long d = dr * dr + dg * dg + db * db;
            if (d < bestDistance) {
                bestDistance = d;
                best = r;
            }
        }
        return best;
    }

    /**
     * Builds the catalogue from {@code sources} (the first is DRT Classic; a broken or duplicate file is skipped with one
     * warning through {@code warn}) and installs the resolver for {@code activeId}. A missing or broken DRT Classic leaves
     * the tokens at their defaults.
     */
    public static synchronized void install(List<ThemeSource> sources, String activeId, Consumer<String> warn) {
        Map<String, ThemeDef> all = new LinkedHashMap<>();
        ThemeDef base = null;
        for (ThemeSource s : sources) {
            ThemeDef def;
            try {
                def = ThemeParser.parse(s.text());
            } catch (IllegalArgumentException e) {
                warn.accept("Theme file " + s.origin() + " skipped: " + e.getMessage());
                continue;
            }
            if (all.containsKey(def.id())) {
                warn.accept("Theme file " + s.origin() + " skipped: the id '" + def.id() + "' is already taken");
                continue;
            }
            if (base == null) {
                if (!CLASSIC_ID.equals(def.id()) || def.filled(def).isEmpty()) {
                    warn.accept("Theme file " + s.origin() + " is not a complete DRT Classic; themes are off");
                    ColourToken.installResolver(null);
                    ColourToken.installWorldResolver(null);
                    TextTheme.reset();
                    current = null;
                    classic = null;
                    catalog = Map.of();
                    return;
                }
                base = def.filled(def).orElseThrow();
                all.put(base.id(), base);
                continue;
            }
            ThemeDef full = def.filled(base).orElseThrow();
            all.put(full.id(), full);
        }
        classic = base;
        catalog = Collections.unmodifiableMap(all);
        activate(activeId, warn);
    }

    /** As {@link #install(List, String, Consumer)}, warnings to the mod's log. */
    public static void install(List<ThemeSource> sources, String activeId) {
        install(sources, activeId, m -> ModInfo.LOGGER.warn(LogTag.THEME + m));
    }

    /** Makes the theme {@code id} the active one (DRT Classic when there is no such theme) and redraws every token. */
    public static void activate(String id) {
        activate(id, m -> ModInfo.LOGGER.warn(LogTag.THEME + m));
    }

    private static synchronized void activate(String id, Consumer<String> warn) {
        ThemeDef base = classic;
        if (base == null) return;
        ThemeDef def = catalog.get(id);
        if (def == null) {
            warn.accept("Theme '" + id + "' not found; DRT Classic is used");
            def = base;
        }
        activeId = def.id();
        TextTheme.install(base, def);
        ThemeEngine engine = new ThemeEngine(base, def);
        ThemeDef pair = def.hudPair().isEmpty() ? null : catalog.get(def.hudPair());
        ThemeEngine worldEngine = new ThemeEngine(base, worldDef(base, def, pair));
        engine.world = worldEngine;
        current = engine;
        engine.applyAccent(System.nanoTime());
        ColourToken.installWorldResolver(worldEngine);
        ColourToken.installResolver(engine);
    }

    /**
     * Sets the custom accent: {@code #RRGGBB} replaces the accent of every theme (and what derives from it); anything else
     * (empty, not a colour) uses the theme's own. Redraws every token.
     */
    public static synchronized void setAccent(@Nullable String hex) {
        customAccent = parseHex(hex);
        refreshAccent();
    }

    /** Turns the chroma accent (a hue that cycles, about {@value #CHROMA_SECONDS} s a cycle) on or off. */
    public static synchronized void setChroma(boolean on) {
        chroma = on;
        refreshAccent();
    }

    /**
     * Advances the chroma accent; the client calls it once per tick. Does nothing (and allocates nothing) while chroma is off;
     * otherwise it moves the hue and redraws the tokens once.
     */
    public static void tickChroma(long nanos) {
        if (!chroma) return;
        ThemeEngine e = current;
        if (e != null && e.applyAccent(nanos)) ColourToken.themeChanged();
    }

    private static void refreshAccent() {
        ThemeEngine e = current;
        if (e == null) return;
        e.applyAccent(System.nanoTime());
        ColourToken.themeChanged();
    }

    /** Sets the engine's accent from the custom accent and chroma; whether it changed. */
    private boolean applyAccent(long nanos) {
        ThemeEngine w = world;
        boolean changed = applyOwnAccent(nanos);
        if (w != null) changed |= w.applyOwnAccent(nanos);
        return changed;
    }

    private boolean applyOwnAccent(long nanos) {
        int rgb = customAccent;
        if (!chroma && rgb == 0) {
            boolean had = accent != 0;
            accent = 0;
            return had;
        }
        if (rgb == 0) rgb = active.colour(ThemeRole.ACCENT) & 0xFFFFFF;
        if (chroma) rgb = chromaColour(rgb, nanos);
        if (accent == (ALPHA_MASK | rgb)) return false;
        accent(rgb);
        return true;
    }

    /** {@code rgb} with its hue moved to where the cycle is at {@code nanos} (saturation and brightness kept readable). */
    static int chromaColour(int rgb, long nanos) {
        float r = ((rgb >> 16) & 0xFF) / 255F;
        float g = ((rgb >> 8) & 0xFF) / 255F;
        float b = (rgb & 0xFF) / 255F;
        float max = Math.max(r, Math.max(g, b));
        float min = Math.min(r, Math.min(g, b));
        float sat = Math.max(max == 0 ? 0 : (max - min) / max, 0.55F);
        float val = Math.min(Math.max(max, 0.75F), 1F);
        double cycle = CHROMA_SECONDS * 1_000_000_000.0;
        double hue = Math.floor((nanos % (long) cycle) / cycle * 360.0); // whole degrees: a change only when one passes
        double h = hue / 60.0;
        int sector = (int) h % 6;
        float f = (float) (h - Math.floor(h));
        float p = val * (1 - sat);
        float q = val * (1 - sat * f);
        float t = val * (1 - sat * (1 - f));
        float[] c = switch (sector) {
            case 0 -> new float[] {val, t, p};
            case 1 -> new float[] {q, val, p};
            case 2 -> new float[] {p, val, t};
            case 3 -> new float[] {p, q, val};
            case 4 -> new float[] {t, p, val};
            default -> new float[] {val, p, q};
        };
        return (Math.round(c[0] * 255) << 16) | (Math.round(c[1] * 255) << 8) | Math.round(c[2] * 255);
    }

    /** A {@code #RRGGBB} (the {@code #} is optional) as an RGB int; 0 for anything else (and for black). */
    public static int parseHex(@Nullable String hex) {
        if (hex == null) return 0;
        String h = hex.strip();
        if (h.startsWith("#")) h = h.substring(1);
        if (h.length() != 6) return 0;
        try {
            return Integer.parseInt(h, 16) & 0xFFFFFF;
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** The themes that can be chosen for the settings page, DRT Classic first. */
    public static List<ThemeInfo> themes() {
        List<ThemeInfo> out = new ArrayList<>();
        for (ThemeDef d : catalog.values()) out.add(new ThemeInfo(d.id(), d.name(), d.dark(), d.roles()));
        return out;
    }

    /** The id of the active theme. */
    public static String activeId() {
        return activeId;
    }

    /** The themes that can be chosen, DRT Classic first. */
    public static Collection<ThemeDef> available() {
        return new ArrayList<>(catalog.values());
    }
}
