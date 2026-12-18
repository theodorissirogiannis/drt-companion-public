package com.drtheory.companion.feature.map.view;

import com.drtheory.companion.core.domain.Tier;
import com.drtheory.companion.feature.map.MapIconKeys;
import com.drtheory.companion.feature.map.markers.MarkerGroup;
import com.drtheory.companion.feature.map.obs.Chest;
import com.drtheory.companion.feature.map.obs.OreTypes;
import com.drtheory.companion.feature.map.obs.Pending;
import com.drtheory.companion.platform.item.ItemIcons;
import com.drtheory.companion.ui.Theme;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/**
 * Draws the map's icons, for the fullscreen map and the minimap alike: the mob heads (crops of the game's entity textures) and the
 * marker items named by {@link MapIconKeys}, the native Minecraft block item of each DR ore, and the tier outline / glow around them. The one place that knows how an
 * icon looks, so no overlay draws its own.
 * <ul>
 * <li><b>Normal mob</b>: head on a dark plate with a 1-px outline in the tier colour ({@link MapIconKeys#tierGlow}).</li>
 * <li><b>Elite</b>: a head {@value #ELITE_NUM}/{@value #ELITE_DEN} times bigger, the same solid outline plus three soft
 *     translucent rings that slowly pulse: the glowing border.</li>
 * <li><b>Static marker with a tier</b>: the picture with the 3-px style glow in its tier colour; no tier: no glow.</li>
 * </ul>
 */
public final class MapIcons {

    /** Elites are drawn at 26 px against 18 px for normal mobs. */
    static final int ELITE_NUM = 26, ELITE_DEN = 18;

    private static final int PLATE = 0xD0101318;

    private static final Map<String, Identifier> IDS = new HashMap<>();

    /** Size of an elite's head for a normal head of {@code size} px. */
    public static int eliteSize(int size) {
        return Math.round(size * (float) ELITE_NUM / ELITE_DEN);
    }

    /** A translucent copy of an RGB colour. */
    private static int argb(int rgb, int alpha) {
        return (Math.max(0, Math.min(255, alpha)) << 24) | (rgb & 0xFFFFFF);
    }

    /** 0.7 .. 1.0, a slow pulse of the elite glow (about 2.5 s a cycle). */
    static float pulse(long ms) {
        return 0.85F + 0.15F * (float) Math.sin(ms / 400.0);
    }

    // ------------------------------------------------------------------ textures

    private static Identifier id(MapIconKeys.Tex t) {
        return IDS.computeIfAbsent(t.path(), k -> Identifier.withDefaultNamespace(t.path()));
    }

    /** The icon scaled to fit a {@code size} x {@code size} box, centred on (cx, cy), keeping its aspect ratio. */
    public static void tex(GuiGraphicsExtractor g, MapIconKeys.Icon icon, int cx, int cy, int size) {
        tex(g, icon, cx, cy, size, 0xFFFFFFFF);
    }

    /**
     * As above, tinted: {@code 0x80FFFFFF} is half transparent (what a pending icon uses). An item is always drawn untinted (the game
     * draws items opaque); callers that need an item dimmed lay a plate over it.
     */
    public static void tex(GuiGraphicsExtractor g, MapIconKeys.Icon icon, int cx, int cy, int size, int tint) {
        switch (icon) {
            case MapIconKeys.Item i -> item(g, i.id(), cx, cy, size);
            case MapIconKeys.Tex t -> crop(g, t, cx, cy, size, tint);
            case MapIconKeys.Layers l -> layers(g, l, cx, cy, size, tint);
            case MapIconKeys.Fish f -> FishModels.draw(g, f, cx, cy, size);
        }
    }

    /** A game item scaled to a {@code size} px box centred on (cx, cy). */
    private static void item(GuiGraphicsExtractor g, String itemId, int cx, int cy, int size) {
        g.pose().pushMatrix();
        g.pose().translate(cx - size / 2F, cy - size / 2F);
        g.pose().scale(size / 16F, size / 16F);
        g.item(ItemIcons.of(itemId), 0, 0);
        g.pose().popMatrix();
    }

    /**
     * Layered crops scaled to fit the box, keeping the aspect ratio. Every layer's edges are rounded on the same grid, so the pieces meet
     * without gaps and the pixels stay crisp; {@code tint} multiplies each layer.
     */
    private static void layers(GuiGraphicsExtractor g, MapIconKeys.Layers l, int cx, int cy, int size, int tint) {
        double s = (double) size / Math.max(l.w(), l.h());
        int ox = cx - (int) Math.round(l.w() * s) / 2, oy = cy - (int) Math.round(l.h() * s) / 2;
        for (MapIconKeys.Layer ly : l.layers()) {
            MapIconKeys.Tex t = ly.tex();
            int x0 = ox + (int) Math.round(ly.dx() * s), x1 = ox + (int) Math.round((ly.dx() + t.w()) * s);
            int y0 = oy + (int) Math.round(ly.dy() * s), y1 = oy + (int) Math.round((ly.dy() + t.h()) * s);
            if (x1 <= x0 || y1 <= y0) continue;
            g.blit(
                    RenderPipelines.GUI_TEXTURED,
                    id(t),
                    x0,
                    y0,
                    (float) t.u(),
                    (float) t.v(),
                    x1 - x0,
                    y1 - y0,
                    t.w(),
                    t.h(),
                    t.texW(),
                    t.texH(),
                    tint);
        }
    }

    /** A crop of a game texture scaled to fit the box, keeping its aspect ratio; the game's nearest-neighbour sampling keeps the pixels crisp. */
    private static void crop(GuiGraphicsExtractor g, MapIconKeys.Tex t, int cx, int cy, int size, int tint) {
        double s = (double) size / Math.max(t.w(), t.h());
        int w = Math.max(1, (int) Math.round(t.w() * s)), h = Math.max(1, (int) Math.round(t.h() * s));
        g.blit(
                RenderPipelines.GUI_TEXTURED,
                id(t),
                cx - w / 2,
                cy - h / 2,
                (float) t.u(),
                (float) t.v(),
                w,
                h,
                t.w(),
                t.h(),
                t.texW(),
                t.texH(),
                tint);
    }

    /** Tint of a pending (unconfirmed) icon: about half transparent. */
    public static final int PENDING_TINT = 0x80FFFFFF;

    /**
     * The "?" of a pending marker: the font's own question mark on a small dark chip at the top right of a box of
     * {@code size} px centred on (cx, cy). Scaled down on small boxes (the minimap).
     */
    public static void pendingBadge(GuiGraphicsExtractor g, Font font, int cx, int cy, int size) {
        float sc = size >= 14 ? 1F : 0.7F;
        int w = Math.round(7 * sc), h = Math.round(9 * sc);
        int x = cx + size / 2 - w + 2, y = cy - size / 2 - 2;
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, 0xE0101318);
        g.pose().pushMatrix();
        g.pose().translate(x + (w - 5 * sc) / 2F, y + (h - 8 * sc) / 2F);
        g.pose().scale(sc, sc);
        g.text(font, "?", 0, 0, 0xFFFFD34D, false);
        g.pose().popMatrix();
    }

    /**
     * A soft amber ring that breathes (about 1.4 s a cycle) round a pending item of {@code size} px centred on (cx, cy), so the "?"
     * items stand out when the map is zoomed out. Small boxes are drawn at least 12 px wide.
     */
    public static void pendingPulse(GuiGraphicsExtractor g, int cx, int cy, int size) {
        double ph = (Math.sin(System.currentTimeMillis() / 220.0) + 1) / 2;
        int half = Math.max(size, 12) / 2 + 2 + (int) Math.round(ph * 2);
        int alpha = 0x30 + (int) Math.round(ph * 0x60);
        ring(g, cx - half, cy - half, cx + half, cy + half, (alpha << 24) | 0xFFD34D);
    }

    /** A 1-px hollow rectangle without doubled corners (matters for translucent colours). */
    private static void ring(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int argb) {
        g.fill(x0, y0, x1, y0 + 1, argb);
        g.fill(x0, y1 - 1, x1, y1, argb);
        g.fill(x0, y0 + 1, x0 + 1, y1 - 1, argb);
        g.fill(x1 - 1, y0 + 1, x1, y1 - 1, argb);
    }

    /** {@code rings} translucent rings around the box, fading outwards; {@code strength} 0..1 scales the alpha. */
    private static void glow(
            GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int rgb, int rings, float strength) {
        for (int i = 1; i <= rings; i++) {
            int a = Math.round(0xA0 * strength / i);
            ring(g, x0 - i, y0 - i, x1 + i, y1 + i, argb(rgb, a));
        }
    }

    // ------------------------------------------------------------------ mobs

    /**
     * A mob head centred on (cx, cy): {@code size} px for a normal mob, {@link #eliteSize} for an elite. The outline is the
     * tier colour (neutral grey without a tier); an elite also glows. Returns the half-extent in px including the glow, so
     * callers can size hit boxes and culling.
     */
    public static int mobHead(
            GuiGraphicsExtractor g, String type, int tier, boolean elite, int cx, int cy, int size, long nowMs) {
        int s = elite ? eliteSize(size) : size;
        int x0 = cx - s / 2, y0 = cy - s / 2, x1 = x0 + s, y1 = y0 + s;
        if (elite) glow(g, x0 - 1, y0 - 1, x1 + 1, y1 + 1, Theme.tierGlow(Tier.of(tier)), 3, pulse(nowMs));
        frame(g, tier, cx, cy, s);
        tex(g, MapIconKeys.mobHead(type), cx, cy, s);
        return halfExtent(s, elite);
    }

    /** Half the side of the box {@link #mobHead} covers, glow included. */
    public static int halfExtent(int s, boolean elite) {
        return s / 2 + 1 + (elite ? 4 : 0);
    }

    // ------------------------------------------------------------------ markers

    /** A static marker picture (or native item) with the tier glow when it has a tier (3 px); centred on (cx, cy). */
    public static void marker(GuiGraphicsExtractor g, MapIconKeys.Icon t, int tier, int cx, int cy, int size) {
        tierGlow(g, tier, cx, cy, size);
        tex(g, t, cx, cy, size);
    }

    /** The 3-px tier glow of a marker box (nothing without a tier). */
    public static void tierGlow(GuiGraphicsExtractor g, int tier, int cx, int cy, int size) {
        if (tier < 1 || tier > 5) return;
        int x0 = cx - size / 2, y0 = cy - size / 2;
        glow(g, x0, y0, x0 + size, y0 + size, Theme.tierGlow(Tier.of(tier)), 3, 1F);
    }

    /** A marker group's picture; a neutral dot when the group has none. */
    public static void group(GuiGraphicsExtractor g, MarkerGroup group, int tier, int cx, int cy, int size) {
        MapIconKeys.Icon t = MapIconKeys.group(group);
        if (t == null) MapDraw.dot(g, cx, cy, Math.max(1, size / 4), 0xFF000000 | Theme.GLOW_NEUTRAL);
        else marker(g, t, tier, cx, cy, size);
    }

    /**
     * A fish pond's icon: the game's tropical fish of its tier inside a 1-px tier-coloured outline, with nothing behind the fish (a
     * transparent background).
     */
    public static void fish(GuiGraphicsExtractor g, int tier, int cx, int cy, int size) {
        int x0 = cx - size / 2,
                y0 = cy - size / 2,
                x1 = x0 + size,
                y1 = y0 + size,
                c = argb(Theme.tierGlow(Tier.of(tier)), 0xFF);
        g.fill(x0 - 1, y0 - 1, x1 + 1, y0, c);
        g.fill(x0 - 1, y1, x1 + 1, y1 + 1, c);
        g.fill(x0 - 1, y0, x0, y1, c);
        g.fill(x1, y0, x1 + 1, y1, c);
        tex(g, MapIconKeys.fish(tier), cx, cy, size);
    }

    /** The plate and the 1-px tier outline (neutral grey without a tier) of a {@code size} px box, as {@link #mobHead} draws them. */
    public static void frame(GuiGraphicsExtractor g, int tier, int cx, int cy, int size) {
        int x0 = cx - size / 2, y0 = cy - size / 2, x1 = x0 + size, y1 = y0 + size;
        g.fill(x0 - 1, y0 - 1, x1 + 1, y1 + 1, argb(Theme.tierGlow(Tier.of(tier)), 0xFF));
        g.fill(x0, y0, x1, y1, PLATE);
    }

    /**
     * An ore type's icon: the item of the exact block id, as the wiki screen draws it ({@link ItemIcons#of}; DR's resource pack
     * retextures these blocks, so deepslate_coal_ore shows as Copper), with the glow of the ore's DR tier; a neutral dot for an unknown type.
     */
    public static void ore(GuiGraphicsExtractor g, String type, int cx, int cy, int size) {
        ore(g, type, cx, cy, size, true);
    }

    /** As {@link #ore(GuiGraphicsExtractor, String, int, int, int)}; {@code glow} false draws the item alone (a filter chip frames it itself). */
    public static void ore(GuiGraphicsExtractor g, String type, int cx, int cy, int size, boolean glow) {
        if (OreTypes.of(type) == null) {
            MapDraw.dot(g, cx, cy, Math.max(1, size / 4), 0xFF000000 | Theme.GLOW_NEUTRAL);
            return;
        }
        if (glow) tierGlow(g, OreTypes.tier(type), cx, cy, size);
        item(g, OreTypes.blockId(type), cx, cy, size);
    }

    // ------------------------------------------------------------------ chests

    /**
     * A loot chest: the chest item with its type badge at the bottom right, and the
     * tier glow when the tier is known. {@code size} is the chest's size; the badge is {@value #BADGE_NUM}/{@value #BADGE_DEN} of it.
     */
    public static void chest(GuiGraphicsExtractor g, Chest c, int cx, int cy, int size) {
        boolean pending = Pending.chest(c) != null;
        tierGlow(g, c.tier, cx, cy, size);
        tex(g, MapIconKeys.CHEST, cx, cy, size, pending ? PENDING_TINT : 0xFFFFFFFF);
        MapIconKeys.Icon badge = MapIconKeys.chestBadge(c.type);
        if (badge == null) return; // a chest no particle has typed yet: the plain chest
        int b = Math.max(4, size * BADGE_NUM / BADGE_DEN);
        tex(g, badge, cx + size / 2 - b / 2, cy + size / 2 - b / 2, b);
    }

    static final int BADGE_NUM = 13, BADGE_DEN = 28;

    private MapIcons() {}
}
