package com.drtheory.companion.feature.map.view;

import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.core.domain.world.MapLayers;
import com.drtheory.companion.core.domain.world.MapView;
import com.drtheory.companion.feature.map.MapSource;
import com.drtheory.companion.feature.map.MapTips;
import com.drtheory.companion.feature.map.WorldOptions;
import com.drtheory.companion.feature.map.atlas.RegionMode;
import com.drtheory.companion.feature.map.model.MapFrame;
import com.drtheory.companion.feature.map.model.ReadoutText;
import com.drtheory.companion.feature.map.obs.RegionDev;
import com.drtheory.companion.feature.map.obs.RegionDevHover;
import com.drtheory.companion.feature.map.obs.RegionDevStore;
import com.drtheory.companion.feature.map.obs.RegionLookup;
import com.drtheory.companion.feature.map.obs.RegionMerge;
import com.drtheory.companion.feature.map.obs.RegionPaint;
import com.drtheory.companion.feature.map.obs.RegionRangeFeed;
import com.drtheory.companion.ui.CoreTokens;
import com.drtheory.companion.ui.ScaledText;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;

/** The map screen's cursor readout line, its "(i)" controls tip and the development view's hover tooltip. */
final class MapReadoutView {

    static final int TIPS_W = 22;
    private static final int REGION_RADIUS = 8;

    /** Data the readout asks the screen for. */
    interface Lookups {
        Integer surfaceY(int bx, int bz);

        MapSource sourceAt(int bx, int bz);
    }

    /** The screen state the readout shows. */
    record Ctx(MapFrame f, MapView view, String world, String layer, String layerText, boolean menuOpen) {}

    private MapReadoutView() {}

    static void draw(Painter g, Ctx c, Lookups lk, MapScreenTools paint, MapOverlayView ov, int mx, int my) {
        MapFrame f = c.f();
        int y = f.readoutY();
        MapDraw.rect(g, f.px() + 6, y - 2, f.px() + f.pw() - 6, y + 10, CoreTokens.PANE);
        if (paint.on()) {
            ScaledText.text(
                    g,
                    paint.readout(ov, f.inMap(mx, my) && !paint.onPanel(mx, my)),
                    f.px() + 10,
                    y,
                    CoreTokens.VALUE,
                    false);
            return;
        }
        drawTipsIcon(g, f, y, mx, my);
        int tx = f.px() + 10 + TIPS_W;
        if (!f.inMap(mx, my)) {
            ScaledText.text(g, "§7" + c.layerText(), tx, y, CoreTokens.FAINT, false);
            return;
        }
        int bx = (int) Math.floor(c.view().worldX(mx, f.vcx())),
                bz = (int) Math.floor(c.view().worldZ(my, f.vcz()));
        StringBuilder sb = new StringBuilder(ReadoutText.head(bx, bz, lk.surfaceY(bx, bz)));
        Integer ry = bandMinY(c.layer());
        String world = c.world();
        if (WorldOptions.regionsButton(world) && MapAtlasState.mode() == RegionMode.DEV) {
            RegionPaint.Entry de = RegionDevStore.get(world).paint().lookup(bx >> 4, bz >> 4, null);
            List<RegionPaint.Entry> des = RegionDevStore.get(world).paint().lookupAll(bx >> 4, bz >> 4, null);
            String lv = de == null || des.size() > 1 ? "" : RegionRangeFeed.text(world, de.area(), de.subregion());
            sb.append(ReadoutText.devRegion(de == null ? null : RegionDevHover.names(des), lv));
        } else {
            RegionMerge.Resolved rk = RegionLookup.at(world, bx, bz, ry, REGION_RADIUS);
            sb.append(ReadoutText.region(
                    rk.source() == RegionMerge.Source.NONE ? null : rk.label(),
                    rk.source() == RegionMerge.Source.PAINTED));
        }
        sb.append("  §8|  §7").append(c.layerText());
        if (MapToolsHook.showSources()) {
            MapSource src = lk.sourceAt(bx, bz);
            sb.append("  §8|  §7from §f").append(src == null ? "nothing" : src.label);
        }
        ScaledText.text(g, sb.toString(), tx, y, CoreTokens.VALUE, false);
    }

    private static Integer bandMinY(String layer) {
        return MapLayers.bandNumber(layer) == null ? null : MapLayers.bandMinY(MapLayers.bandNumber(layer));
    }

    /**
     * The development view's hover (plan region-dev-view D9): in the Dev state of the Regions button, and in paint mode on the Dev view target, a
     * tooltip lists every region, sub-region and landmark under the cursor with its kind, layer, alignment and level ranges, so overlapping
     * sub-regions show together.
     */
    static void drawDevTooltip(Painter g, Ctx c, MapScreenTools paint, int mx, int my) {
        MapFrame f = c.f();
        String world = c.world();
        if (world == null || !f.inMap(mx, my) || c.menuOpen()) return;
        boolean devMode = paint.on()
                ? MapToolsHook.devTarget() && !paint.onPanel(mx, my)
                : WorldOptions.regionsButton(world) && MapAtlasState.mode() == RegionMode.DEV;
        if (!devMode) return;
        int bx = (int) Math.floor(c.view().worldX(mx, f.vcx())),
                bz = (int) Math.floor(c.view().worldZ(my, f.vcz()));
        RegionDev dev = RegionDevStore.get(world);
        List<RegionPaint.Entry> es = dev.paint().lookupAll(bx >> 4, bz >> 4, bandMinY(c.layer()));
        if (es.isEmpty()) return;
        List<String> lines = RegionDevHover.lines(es, dev, RegionRangeFeed.live(world));
        List<Component> tip = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) {
            int col = ReadoutText.devLineColour(i);
            final boolean title = i % 3 == 0;
            tip.add(Component.literal(lines.get(i))
                    .withStyle(st -> st.withColor(col).withBold(title)));
        }
        g.hoverTooltip(tip, mx, my);
    }

    /** The "(i)" at the left of the readout line: hovering it shows the controls tips, one per line. */
    private static void drawTipsIcon(Painter g, MapFrame f, int y, int mx, int my) {
        int x = f.px() + 10, w = MapDraw.width(g, "(i)");
        boolean hov = mx >= x - 2 && mx < x + w + 2 && my >= y - 2 && my < y + 10;
        if (hov) MapDraw.rect(g, x - 2, y - 2, x + w + 2, y + 10, CoreTokens.HOVER_STRONG);
        MapDraw.text(g, "(i)", x, y, hov ? CoreTokens.WHITE : CoreTokens.ACCENT, false);
        if (hov) {
            List<Component> tip = new ArrayList<>();
            for (String line : MapTips.lines(MapToolsHook.paintEnabled())) tip.add(Component.literal(line));
            g.hoverTooltip(tip, mx, my);
        }
    }
}
