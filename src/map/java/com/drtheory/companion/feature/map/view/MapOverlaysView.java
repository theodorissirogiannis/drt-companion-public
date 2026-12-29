package com.drtheory.companion.feature.map.view;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.core.domain.Tier;
import com.drtheory.companion.core.domain.world.MapView;
import com.drtheory.companion.core.domain.world.WorldCatalog;
import com.drtheory.companion.feature.map.MapModule;
import com.drtheory.companion.feature.map.MapTokens;
import com.drtheory.companion.feature.map.WorldOptions;
import com.drtheory.companion.feature.map.model.MapFrame;
import com.drtheory.companion.feature.map.model.MapNav;
import com.drtheory.companion.feature.map.obs.api.MapLayer;
import com.drtheory.companion.feature.map.waypoints.api.Waypoints;
import com.drtheory.companion.feature.map.waypoints.api.WaypointsPanel;
import com.drtheory.companion.ui.CoreTokens;
import com.drtheory.companion.ui.Theme;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;

/**
 * Draws the map's icon overlays in their fixed order: waypoints, region outlines, icons, the menu row, the waypoints panel, search and the player arrow.
 * The compact map ({@link Hooks#compact}, shown while the player moves) has no menu row, panel, search or tooltips.
 */
final class MapOverlaysView {

    /** What the screen supplies besides its state. */
    record Hooks(
            MapSearchBox search,
            int waypointsTop,
            Runnable presetMask,
            Consumer<WorldCatalog.Place> centreOnPlace,
            Runnable markCentre,
            boolean compact) {}

    private MapOverlaysView() {}

    /** Player arrow, waypoints; the hook for other players and mobs (plan P6) goes here. */
    static void draw(Painter p, MapFrame f, MapNav nav, Hooks h, double mouseX, double mouseY, float pt) {
        MapView view = nav.view();
        String world = nav.world();
        for (WorldCatalog.Place pl : Waypoints.activeIn(world)) {
            int sx = (int) Math.round(view.screenX(pl.x() + 0.5, f.vcx())),
                    sy = (int) Math.round(view.screenZ(pl.z() + 0.5, f.vcz()));
            if (sx < f.vx() - 6 || sx > f.vx() + f.vw() + 6 || sy < f.vy() - 6 || sy > f.vy() + f.vh() + 6) continue;
            if (pl.isDeath()) {
                Waypoints.skull(p, sx, sy, 0.85F);
                continue;
            }
            ColourToken rgb =
                    MapTokens.data(0xFF000000 | (pl.tier() > 0 ? Theme.tierText(Tier.of(pl.tier())) : 0xAAAAAA));
            p.fill(sx - 4, sy - 4, 9, 9, CoreTokens.BLACK);
            p.fill(sx - 3, sy - 3, 7, 7, rgb);
        }
        boolean hide = nav.outsidePreset(
                mouseX, mouseY, f.vcx(), f.vcz()); // the pointer over the hidden part of a preset's map hovers nothing
        MapOverlayView ov = view(nav, f, hide ? -10000 : (int) mouseX, hide ? -10000 : (int) mouseY, pt);
        MapOverlayView menuView = h.compact() ? null : hide ? view(nav, f, (int) mouseX, (int) mouseY, pt) : ov;
        MapGroups.beginFrame(ov);
        if (WorldOptions.regionsButton(world))
            MapAtlasOverlay.draw(
                    p,
                    ov,
                    ov.mouseInside()
                            && !h.search().active()
                            && !MapMenus.over(mouseX, mouseY)); // no region outlines on dungeon / conquest maps
        MapLayerList.drawBig(MapLayer.Slot.AREAS, p, ov, !h.compact()); // regions, ponds, ores
        MapLayerList.drawBig(MapLayer.Slot.CHESTS, p, ov, !h.compact());
        MapLayerList.drawBig(MapLayer.Slot.SPAWNS, p, ov, !h.compact());
        MapMarkerOverlay.draw(p, ov);
        MapGroups.flush(p, (int) mouseX, (int) mouseY);
        MapPerfLine.draw(p, ov);
        MapLayerList.drawBig(
                MapLayer.Slot.ENTITIES,
                p,
                ov,
                !h.compact()); // other players and mobs (tier-coloured dots), before the player arrow
        if (h.presetMask() != null) h.presetMask().run(); // the preset mask covers the entities, never the menu row
        if (menuView != null) MapMenus.draw(p, menuView); // none while the map is the faded one
        MapLayerList.drawBig(
                MapLayer.Slot.LABELS,
                p,
                ov,
                !h.compact()); // guild village maps only: the building names, above the markers and dots
        if (WorldOptions.regionsButton(world) && !h.compact())
            MapAtlasOverlay.drawTooltip(
                    p, ov); // after every icon overlay: the game keeps the first tooltip of a frame, so icons win
        if (!h.compact()) drawPanels(p, f, view, h, world, mouseX, mouseY);
        drawPlayer(p, nav, f, view, world, pt);
    }

    private static void drawPanels(
            Painter g, MapFrame f, MapView view, Hooks h, String world, double mouseX, double mouseY) {
        WaypointsPanel.draw(
                g,
                f.vx(),
                f.vy(),
                f.vw(),
                MapToolsHook.panelOffset(h.waypointsTop()),
                (int) mouseX,
                (int) mouseY,
                h.centreOnPlace(),
                h.markCentre());
        h.search().draw(g, view, f.vcx(), f.vcz(), world, f.vx(), f.vy(), (int) mouseX, (int)
                mouseY); // last, so its result list sits on top
    }

    private static void drawPlayer(Painter g, MapNav nav, MapFrame f, MapView view, String world, float pt) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && world != null && world.equals(MapModule.drawWorld())) {
            double ax = view.screenX(Mth.lerp(pt, mc.player.xo, mc.player.getX()), f.vcx()),
                    az = view.screenZ(Mth.lerp(pt, mc.player.zo, mc.player.getZ()), f.vcz());
            if (!nav.outsidePreset(ax, az, f.vcx(), f.vcz()))
                MapRenderer.drawPlayer(
                        g, ax, az, mc.player.getYRot(pt), 1.0); // under a preset only the area is drawn, the arrow too
        }
    }

    private static MapOverlayView view(MapNav nav, MapFrame f, int mx, int my, float pt) {
        return MapOverlayView.of(
                nav.view(), f.vcx(), f.vcz(), nav.world(), nav.layer(), f.vx(), f.vy(), f.vw(), f.vh(), mx, my, pt);
    }
}
