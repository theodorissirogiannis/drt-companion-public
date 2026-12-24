package com.drtheory.companion.api.v0;

import com.drtheory.companion.api.v0.ui.ThemeRole;
import com.drtheory.companion.core.id.Id;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.jspecify.annotations.Nullable;

/**
 * A named UI colour: the id {@code <namespace>:<module>/<name>} (for the mod's own tokens {@code drtcompanion:core/accent},
 * {@code drtcompanion:hud/panel}) and its default ARGB value. Code draws with {@link #argb()}, never with a literal, so the
 * active theme can supply another value. A token belongs to a {@link ThemeRole} (or is fixed: only a theme's per-token
 * override changes it); data colours (tier, rarity, map palette) are fixed. Experimental (API v0).
 *
 * @param id the token id
 * @param defaultArgb the value of the default theme (DRT Classic)
 */
public record ColourToken(Id id, int defaultArgb) {

    /** Resolves a base token's colour under the active theme; the core installs it. */
    @FunctionalInterface
    public interface Resolver {

        /** The colour of {@code base} (never a derived token) under the active theme. */
        int resolve(ColourToken base);
    }

    /** What a token is: a base token (role or fixed) or a derived one (a recipe over its sources). */
    private abstract static class Meta {
        /** The theme generation of {@link #cache} in the high 32 bits, the colour in the low 32. */
        volatile long cache = pack(-1, 0);
        /** As {@link #cache}, for the world context ({@link #world}). */
        volatile long worldCache = pack(-1, 0);

        abstract int compute(ColourToken self);
    }

    private static final class Base extends Meta {
        final @Nullable ThemeRole role;
        final boolean fixed;

        Base(@Nullable ThemeRole role, boolean fixed) {
            this.role = role;
            this.fixed = fixed;
        }

        @Override
        int compute(ColourToken self) {
            Resolver r = world && worldResolver != null ? worldResolver : resolver;
            return r == null ? self.defaultArgb : r.resolve(self);
        }
    }

    private static final class Scaled extends Meta {
        final ColourToken source;
        final float factor;

        Scaled(ColourToken source, float factor) {
            this.source = source;
            this.factor = factor;
        }

        @Override
        int compute(ColourToken self) {
            int c = source.argb();
            int a = Math.round(((c >>> 24) & 0xFF) * factor);
            return (a << 24) | (c & 0xFFFFFF);
        }
    }

    private static final class Replaced extends Meta {
        final ColourToken source;
        final int alpha;

        Replaced(ColourToken source, int alpha) {
            this.source = source;
            this.alpha = alpha;
        }

        @Override
        int compute(ColourToken self) {
            return (alpha << 24) | (source.argb() & 0xFFFFFF);
        }
    }

    private static final class Mixed extends Meta {
        final ColourToken from;
        final ColourToken to;
        final float t;

        Mixed(ColourToken from, ColourToken to, float t) {
            this.from = from;
            this.to = to;
            this.t = t;
        }

        @Override
        int compute(ColourToken self) {
            return blend(from.argb(), to.argb(), t);
        }
    }

    /** Every token (base and derived), with what it is; keyed by the whole record, as two derived tokens may share an id. */
    private static final ConcurrentHashMap<ColourToken, Meta> METAS = new ConcurrentHashMap<>();

    /** The base tokens, by id (the ones a theme can name). */
    private static final ConcurrentHashMap<Id, ColourToken> BASES = new ConcurrentHashMap<>();

    private static final AtomicInteger GENERATION = new AtomicInteger();
    private static volatile @Nullable Resolver resolver;
    private static volatile @Nullable Resolver worldResolver;
    /** Whether tokens resolve for the world context (HUD drawn over the game); set by the render thread only. */
    private static boolean world;

    /** The fixed token {@code name} of {@code owner}'s module: no role, so only a theme's per-token override changes it. */
    public static ColourToken fixed(Id owner, String name, int defaultArgb) {
        return base(owner, name, defaultArgb, null, true);
    }

    /**
     * The token {@code name} ({@code [a-z0-9_]+}) of {@code owner}'s module, with {@code defaultArgb} as its value. It has
     * no role: the active theme gives it the colour of the role whose DRT Classic colour is nearest to {@code defaultArgb}.
     */
    public static ColourToken of(Id owner, String name, int defaultArgb) {
        return base(owner, name, defaultArgb, null, false);
    }

    /** As {@link #of(Id, String, int)}, in {@code role}: the active theme's colour for the role replaces the default. */
    public static ColourToken of(Id owner, String name, int defaultArgb, ThemeRole role) {
        return base(owner, name, defaultArgb, role, false);
    }

    private static ColourToken base(Id owner, String name, int defaultArgb, @Nullable ThemeRole role, boolean fixed) {
        ColourToken t = new ColourToken(new Id(owner.namespace(), owner.module() + "/" + name), defaultArgb);
        METAS.put(t, new Base(role, fixed));
        BASES.put(t.id, t);
        return t;
    }

    /** Whether this is a fixed token ({@link #fixed}): only a theme's per-token override changes it. */
    public boolean isFixed() {
        return METAS.get(this) instanceof Base b && b.fixed;
    }

    /** The role this base token was declared with; null for a fixed, an unassigned or a derived token. */
    public @Nullable ThemeRole role() {
        return METAS.get(this) instanceof Base b ? b.role : null;
    }

    /** Whether this token is derived ({@link #withAlpha}, {@link #withAlphaByte}, {@link #mix}) from other tokens. */
    public boolean isDerived() {
        return METAS.get(this) instanceof Meta m && !(m instanceof Base);
    }

    /** Every base token created so far (a copy), for a theme editor and the tests. */
    public static List<ColourToken> registered() {
        return new ArrayList<>(BASES.values());
    }

    /** Installs the resolver of the active theme (the core does, once) and starts a new generation. */
    public static void installResolver(@Nullable Resolver r) {
        resolver = r;
        themeChanged();
    }

    /** Installs the resolver of the world context (the HUD drawn over the game); null resolves it like a screen. */
    public static void installWorldResolver(@Nullable Resolver r) {
        worldResolver = r;
        themeChanged();
    }

    /** Switches the token context: {@code true} while the HUD draws over the game. Returns the previous value. */
    public static boolean world(boolean on) {
        boolean was = world;
        world = on;
        return was;
    }

    /** The active theme changed: every token resolves again on its next {@link #argb()}. */
    public static void themeChanged() {
        GENERATION.incrementAndGet();
    }

    /**
     * The colour to draw with: the active theme's value (resolved once per theme change), or {@link #defaultArgb()} when
     * no theme is installed. A derived token follows its sources.
     */
    public int argb() {
        Meta m = METAS.get(this);
        if (m == null) return defaultArgb;
        boolean w = world;
        long c = w ? m.worldCache : m.cache;
        int gen = GENERATION.get();
        if ((int) (c >>> 32) == gen) return (int) c;
        int v = m.compute(this);
        if (w) m.worldCache = pack(gen, v);
        else m.cache = pack(gen, v);
        return v;
    }

    private static long pack(int gen, int value) {
        return ((long) gen << 32) | (value & 0xFFFFFFFFL);
    }

    /**
     * This token with its alpha scaled by {@code factor} (0 to 1): a token derived from a themeable one, so it follows the
     * theme (not a raw colour).
     */
    public ColourToken withAlpha(float factor) {
        float f = Math.max(0F, Math.min(1F, factor));
        int a = Math.round(((defaultArgb >>> 24) & 0xFF) * f);
        ColourToken t =
                new ColourToken(new Id(id.namespace(), id.path() + "_a" + a), (a << 24) | (defaultArgb & 0xFFFFFF));
        METAS.putIfAbsent(t, new Scaled(this, f));
        return t;
    }

    /** This token with its alpha replaced by {@code alpha} (0 to 255). */
    public ColourToken withAlphaByte(int alpha) {
        int a = Math.max(0, Math.min(255, alpha));
        ColourToken t =
                new ColourToken(new Id(id.namespace(), id.path() + "_b" + a), (a << 24) | (defaultArgb & 0xFFFFFF));
        METAS.putIfAbsent(t, new Replaced(this, a));
        return t;
    }

    /** The blend of {@code from} and {@code to} ({@code t} 0 gives {@code from}, 1 gives {@code to}), per channel. */
    public static ColourToken mix(ColourToken from, ColourToken to, float t) {
        float k = Math.max(0F, Math.min(1F, t));
        ColourToken out = new ColourToken(
                new Id(from.id.namespace(), from.id.path() + "_mix" + Math.round(k * 100)),
                blend(from.defaultArgb, to.defaultArgb, k));
        METAS.putIfAbsent(out, new Mixed(from, to, k));
        return out;
    }

    private static int blend(int from, int to, float k) {
        int out = 0;
        for (int shift = 24; shift >= 0; shift -= 8) {
            int a = (from >>> shift) & 0xFF;
            int b = (to >>> shift) & 0xFF;
            out |= Math.round(a + (b - a) * k) << shift;
        }
        return out;
    }
}
