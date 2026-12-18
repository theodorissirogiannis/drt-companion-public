package com.drtheory.companion.feature.map.view;

import com.drtheory.companion.feature.map.BlockTextures;
import com.drtheory.companion.feature.map.Captures;
import com.drtheory.companion.feature.map.ChunkBlockCache;
import com.drtheory.companion.feature.map.ChunkBlocks;
import com.drtheory.companion.feature.map.ChunkScanner;
import com.drtheory.companion.feature.map.MapLayers;
import com.drtheory.companion.feature.map.MapModule;
import com.drtheory.companion.feature.map.MapPerf;
import com.drtheory.companion.feature.map.MapSource;
import com.drtheory.companion.feature.map.MapTexture;
import com.drtheory.companion.feature.map.MapTile;
import com.drtheory.companion.feature.map.PackStore;
import com.drtheory.companion.feature.map.TileCoords;
import com.drtheory.companion.feature.map.TileKey;
import com.drtheory.companion.feature.map.TileSource;
import com.drtheory.companion.feature.map.TileStore;
import com.drtheory.companion.feature.map.TileTextures;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;

/**
 * Draws a map of one world and layer into a screen rectangle: the tiles of the three sources (capture over pack over live,
 * bottom first, a transparent pixel falls through to the source below, see {@link MapSource}), the close-zoom block
 * sprites over them, and the player arrow. It is what the fullscreen map ({@link GuiMap}) and the minimap
 * ({@code hud.MiniMap}) share, so both show the same ground by the same rules. One renderer per user: it keeps the
 * "which tiles exist on disk" sets of its world / layer ({@link #refresh}, re-listed every {@code refreshMs}) and the
 * source list (rebuilt only when a store changes), so a frame allocates next to nothing. Where the picture sits is a
 * {@link Viewport}; budgets (tiles, sprites) are arguments, because the minimap needs far fewer than the full screen.
 * Draw from the render thread only. Overlays and chrome are not here.
 */
public final class MapRenderer {

    /** Most block sprites and most tiles the fullscreen map draws in one frame. */
    public static final int MAX_SPRITES = 8192, MAX_TILES = 64;

    /** One place tiles come from: its id, tiles, textures and a cheap "has this tile" test. */
    public record Src(MapSource id, TileSource store, TileTextures textures, Predicate<TileKey> has) {}

    /**
     * Where the world is on screen: the block at the centre of the rectangle ({@code cx}, {@code cz}), the zoom in screen
     * pixels per block, the screen point of that centre ({@code vcx}, {@code vcz}) and the rectangle (GUI pixels). Mutable
     * so a caller keeps one and fills it every frame.
     */
    public static final class Viewport {
        public double cx, cz, zoom = 1, vcx, vcz;
        public int x, y, w, h;
        /** Opacity of what is drawn, 0..255 (255 = opaque; the fullscreen map always is). */
        public int alpha = 255;

        public Viewport set(double cx, double cz, double zoom, double vcx, double vcz, int x, int y, int w, int h) {
            this.cx = cx;
            this.cz = cz;
            this.zoom = zoom;
            this.vcx = vcx;
            this.vcz = vcz;
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
            return this;
        }

        public double screenX(double wx) {
            return vcx + (wx - cx) * zoom;
        }

        public double screenZ(double wz) {
            return vcz + (wz - cz) * zoom;
        }

        public double worldX(double sx) {
            return cx + (sx - vcx) / zoom;
        }

        public double worldZ(double sz) {
            return cz + (sz - vcz) / zoom;
        }
    }

    private final long refreshMs;
    private String world, layer;
    private Set<Long> onDisk = Set.of(), capTiles = Set.of();
    private long refreshedAt;
    // Source list, rebuilt when the world / a store changes (never per frame).
    private List<Src> srcs = List.of();
    private String srcWorld;
    private TileStore srcLive, srcCap;
    private PackStore srcPack;
    private final List<long[]> wanted = new ArrayList<>();

    /** @param refreshMs how often the on-disk tile lists are read again (a directory listing per store) */
    public MapRenderer(long refreshMs) {
        this.refreshMs = refreshMs;
    }

    // ------------------------------------------------------------------ state

    /** Whether the on-disk lists are older than the refresh period. */
    public boolean due(long now) {
        return now - refreshedAt > refreshMs;
    }

    /** Points the renderer at a world / layer and re-reads which tiles exist on disk for it. */
    public void refresh(String world, String layer) {
        this.world = world;
        this.layer = layer;
        refreshedAt = System.currentTimeMillis();
        TileStore store = MapModule.live();
        if (store == null) return;
        onDisk = store.tilesOnDisk(world, layer);
        TileStore cap = Captures.displayStore(world);
        capTiles = cap == null ? Set.of() : cap.tilesOnDisk(world, layer);
    }

    /** {@link #refresh} when the target changed or the lists are due. */
    public void retarget(String world, String layer, long now) {
        if (!Objects.equals(world, this.world) || !Objects.equals(layer, this.layer) || due(now)) refresh(world, layer);
    }

    /** The layers that exist for a world: live, pack and capture, sorted, surface always first when absent. */
    public static List<String> layersOf(TileStore store, String w) {
        List<String> l = store == null ? new ArrayList<>() : new ArrayList<>(store.layers(w));
        PackStore pack = MapModule.pack();
        if (pack != null) for (String pl : pack.layers(w)) if (!l.contains(pl)) l.add(pl);
        TileStore cap = Captures.displayStore(w);
        if (cap != null) for (String cl : cap.layers(w)) if (!l.contains(cl)) l.add(cl);
        Collections.sort(l);
        if (!l.contains(ChunkScanner.LAYER_SURFACE)) l.add(0, ChunkScanner.LAYER_SURFACE);
        return l;
    }

    /**
     * The sources that exist for the world, bottom first ({@link MapSource#drawOrder()}). The list is cached and only
     * rebuilt when the world or one of the stores changed (a capture started / finished, the pack loaded).
     */
    public List<Src> sources(TileStore live) {
        TileStore cap = Captures.displayStore(world);
        PackStore pack = MapModule.pack();
        if (live == srcLive && cap == srcCap && pack == srcPack && Objects.equals(world, srcWorld)) return srcs;
        List<Src> out = new ArrayList<>(3);
        for (MapSource id : MapSource.drawOrder()) {
            switch (id) {
                case LIVE ->
                    out.add(new Src(
                            id,
                            live,
                            MapModule.liveTextures(),
                            k -> onDisk.contains(TileCoords.packChunk(k.rx(), k.rz())) || live.peek(k) != null));
                case PACK -> {
                    if (pack != null) out.add(new Src(id, pack, MapModule.packTextures(), pack::has));
                }
                case CAPTURE -> {
                    if (cap != null)
                        out.add(new Src(
                                id,
                                cap,
                                MapModule.captureTextures(),
                                k -> capTiles.contains(TileCoords.packChunk(k.rx(), k.rz())) || cap.peek(k) != null));
                }
            }
        }
        srcs = out;
        srcLive = live;
        srcCap = cap;
        srcPack = pack;
        srcWorld = world;
        return out;
    }

    // ------------------------------------------------------------------ drawing

    /** "Show sources": a thin mark per source that has the tile (top source bright), at the tile's visible top-left corner. */
    private static void drawMarks(GuiGraphicsExtractor g, List<Src> srcs, TileKey key, int x0, int y0) {
        int x = x0 + 2;
        boolean first = true;
        for (MapSource id : MapSource.values()) {
            for (Src s : srcs) {
                if (s.id != id || !s.has.test(key)) continue;
                g.fill(x, y0 + 2, x + 8, y0 + 5, ((first ? 0xFF : 0x70) << 24) | id.rgb);
                x += 10;
                first = false;
            }
        }
    }

    /**
     * Draws the visible tiles (nearest the centre first, at most {@code maxTiles}); returns how many were drawn. Only
     * the part of each tile inside the rectangle is drawn. Starts the textures' per-frame upload budgets, so call it
     * once per frame.
     *
     * @param marks draw the "show sources" marks on tiles at least 24 px wide
     */
    public int drawTiles(GuiGraphicsExtractor g, TileStore store, Viewport vp, int maxTiles, boolean marks) {
        long perfT = MapPerf.start();
        try {
            return drawTiles0(g, store, vp, maxTiles, marks);
        } finally {
            MapPerf.end(MapPerf.Sub.TILES_DRAW, perfT);
        }
    }

    private int drawTiles0(GuiGraphicsExtractor g, TileStore store, Viewport vp, int maxTiles, boolean marks) {
        double z = vp.zoom;
        double bx0 = vp.worldX(vp.x), bx1 = vp.worldX(vp.x + vp.w);
        double bz0 = vp.worldZ(vp.y), bz1 = vp.worldZ(vp.y + vp.h);
        int tx0 = TileCoords.tile((int) Math.floor(bx0)), tx1 = TileCoords.tile((int) Math.floor(bx1));
        int tz0 = TileCoords.tile((int) Math.floor(bz0)), tz1 = TileCoords.tile((int) Math.floor(bz1));
        wanted.clear();
        for (int tz = tz0; tz <= tz1; tz++) {
            for (int tx = tx0; tx <= tx1; tx++) {
                double dx = TileCoords.tileOrigin(tx) + TileCoords.TILE / 2.0 - vp.cx,
                        dz = TileCoords.tileOrigin(tz) + TileCoords.TILE / 2.0 - vp.cz;
                wanted.add(new long[] {tx, tz, (long) (dx * dx + dz * dz)});
            }
        }
        if (wanted.size() > 1) wanted.sort((a, b) -> Long.compare(a[2], b[2]));
        MapModule.liveTextures().beginFrame();
        if (MapModule.packTextures() != null) MapModule.packTextures().beginFrame();
        MapModule.captureTextures().beginFrame();
        List<Src> srcs = sources(store);
        int drawn = 0;
        for (long[] t : wanted) {
            if (drawn >= maxTiles) break;
            int tx = (int) t[0], tz = (int) t[1];
            TileKey key = new TileKey(world, layer, tx, tz);
            double sx0 = vp.screenX(TileCoords.tileOrigin(tx)), sz0 = vp.screenZ(TileCoords.tileOrigin(tz));
            int u0 = (int) Math.max(0, Math.floor((vp.x - sx0) / z)),
                    u1 = (int) Math.min(TileCoords.TILE, Math.ceil((vp.x + vp.w - sx0) / z));
            int v0 = (int) Math.max(0, Math.floor((vp.y - sz0) / z)),
                    v1 = (int) Math.min(TileCoords.TILE, Math.ceil((vp.y + vp.h - sz0) / z));
            if (u1 <= u0 || v1 <= v0) continue;
            int x0 = (int) Math.round(sx0 + u0 * z), x1 = (int) Math.round(sx0 + u1 * z);
            int y0 = (int) Math.round(sz0 + v0 * z), y1 = (int) Math.round(sz0 + v1 * z);
            // Bottom source first: where it is transparent the next one down shows through (MapSource).
            boolean any = false;
            for (Src s : srcs) {
                if (!s.has.test(key)) continue;
                MapTile tile = s.store.get(key);
                if (!tile.isReady()) continue;
                MapTexture tex = s.textures.get(key, tile);
                if (tex == null) continue;
                if (vp.alpha >= 255) tex.drawRegion(g, x0, y0, x1 - x0, y1 - y0, u0, v0, u1 - u0, v1 - v0);
                else tex.drawRegion(g, x0, y0, x1 - x0, y1 - y0, u0, v0, u1 - u0, v1 - v0, (vp.alpha << 24) | 0xFFFFFF);
                any = true;
            }
            if (any) drawn++;
            if (any && marks && x1 - x0 >= 24) drawMarks(g, srcs, key, x0, y0);
        }
        return drawn;
    }

    /**
     * Close zoom: block sprites over the tile pixels. Chunks come from the cache nearest the centre first, 256 blocks at
     * a time, until {@code maxSprites} blocks are drawn. Per block: one hash lookup (sprite by state), one
     * {@code blitSprite}, and a white {@code fill} only where the hillshade brightens.
     */
    public void drawSprites(GuiGraphicsExtractor g, Viewport vp, int maxSprites) {
        boolean lazyBlocks = Minecraft.getInstance().gui.screen() instanceof GuiMap; // not for the minimap
        int bx0 = (int) Math.floor(vp.worldX(vp.x)), bx1 = (int) Math.floor(vp.worldX(vp.x + vp.w));
        int bz0 = (int) Math.floor(vp.worldZ(vp.y)), bz1 = (int) Math.floor(vp.worldZ(vp.y + vp.h));
        wanted.clear();
        for (int cz = bz0 >> 4; cz <= bz1 >> 4; cz++) {
            for (int cx = bx0 >> 4; cx <= bx1 >> 4; cx++) {
                double dx = cx * 16 + 8 - vp.cx, dz = cz * 16 + 8 - vp.cz;
                wanted.add(new long[] {cx, cz, (long) (dx * dx + dz * dz)});
            }
        }
        if (wanted.size() > 1) wanted.sort((a, b) -> Long.compare(a[2], b[2]));
        int budget = maxSprites;
        for (long[] c : wanted) {
            if (budget <= 0) break;
            int cx = (int) c[0], cz = (int) c[1];
            ChunkBlocks b = ChunkBlockCache.get(world, layer, cx, cz);
            if (b == null) {
                // Chunks the scanner skipped as done have no block detail: fill it lazily, only for the fullscreen map
                // at close zoom.
                if (lazyBlocks && MapLayers.SURFACE.equals(layer) && world != null && world.equals(MapModule.world()))
                    ChunkScanner.requestBlocks(cx, cz);
                continue;
            }
            for (int lz = 0; lz < 16; lz++) {
                int wz = cz * 16 + lz;
                if (wz < bz0 || wz > bz1) continue;
                int y0 = (int) Math.round(vp.screenZ(wz)), y1 = (int) Math.round(vp.screenZ(wz + 1));
                for (int lx = 0; lx < 16; lx++) {
                    int wx = cx * 16 + lx;
                    if (wx < bx0 || wx > bx1) continue;
                    int i = lz * 16 + lx;
                    if (b.state()[i] == null) continue;
                    TextureAtlasSprite sprite = BlockTextures.topSprite(b.state()[i]);
                    if (sprite == null) continue;
                    int x0 = (int) Math.round(vp.screenX(wx)), x1 = (int) Math.round(vp.screenX(wx + 1));
                    int mult = vp.alpha >= 255 ? b.multiplier[i] : (b.multiplier[i] & 0xFFFFFF) | (vp.alpha << 24);
                    g.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, x0, y0, x1 - x0, y1 - y0, mult);
                    int lift = (b.lift[i] & 0xFF) * vp.alpha / 255;
                    if (lift > 8) g.fill(x0, y0, x1, y1, (lift << 24) | 0xFFFFFF);
                    budget--;
                }
            }
        }
    }

    /**
     * The player as a notched white dart with a dark outline, pointing the way they face (yaw 0 faces +Z = down the screen).
     * {@code scale} 1 is the fullscreen map's size (tip 8 GUI px from the centre). It is drawn in real pixels: the pose is scaled down by
     * the GUI scale and the geometry up to match, so the edges are not whole GUI pixels.
     */
    public static void drawPlayer(GuiGraphicsExtractor g, double sx, double sy, double yawDegrees, double scale) {
        double yaw = Math.toRadians(yawDegrees);
        double dx = -Math.sin(yaw), dy = Math.cos(yaw);
        int gs = Math.max(1, Minecraft.getInstance().getWindow().getGuiScale());
        double r = PlayerArrow.TIP * scale * gs;
        // the centre on a whole real pixel
        double cx = Math.round(sx * gs), cy = Math.round(sy * gs);
        g.pose().pushMatrix();
        g.pose().translate((float) (cx / gs), (float) (cy / gs));
        g.pose().scale(1F / gs, 1F / gs);
        fill(g, PlayerArrow.spans(PlayerArrow.outline(dx, dy, r)), PlayerArrow.OUTLINE);
        fill(g, PlayerArrow.spans(PlayerArrow.dart(dx, dy, r)), PlayerArrow.BODY);
        g.pose().popMatrix();
    }

    private static void fill(GuiGraphicsExtractor g, List<PlayerArrow.Span> spans, int argb) {
        for (PlayerArrow.Span s : spans) g.fill(s.x0(), s.y(), s.x1(), s.y() + 1, argb);
    }
}
