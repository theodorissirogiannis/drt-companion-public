package com.drtheory.companion.feature.map.view;

import com.drtheory.companion.core.domain.Tier;
import com.drtheory.companion.feature.map.MapModule;
import com.drtheory.companion.feature.map.MapView;
import com.drtheory.companion.feature.map.Waypoints;
import com.drtheory.companion.feature.map.WorldOptions;
import com.drtheory.companion.feature.map.model.MapFrame;
import com.drtheory.companion.feature.map.model.MapNav;
import com.drtheory.companion.feature.wiki.WikiData;
import com.drtheory.companion.ui.Theme;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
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
            Consumer<WikiData.Place> centreOnPlace,
            Runnable markCentre,
            boolean compact) {}

    private MapOverlaysView() {}

    /** Player arrow, waypoints; the hook for other players and mobs (plan P6) goes here. */
    static void draw(
            GuiGraphicsExtractor g,
            Font font,
            MapFrame f,
            MapNav nav,
            Hooks h,
            double mouseX,
            double mouseY,
            float pt) {
        MapView view = nav.view();
        String world = nav.world();
        for (WikiData.Place p : Waypoints.activeIn(world)) {
            int sx = (int) Math.round(view.screenX(p.x() + 0.5, f.vcx())),
                    sy = (int) Math.round(view.screenZ(p.z() + 0.5, f.vcz()));
            if (sx < f.vx() - 6 || sx > f.vx() + f.vw() + 6 || sy < f.vy() - 6 || sy > f.vy() + f.vh() + 6) continue;
            if (p.isDeath()) {
                Waypoints.skull(g, sx, sy, 0.85F);
                continue;
            }
            int rgb = 0xFF000000 | (p.tier() > 0 ? Theme.tierText(Tier.of(p.tier())) : 0xAAAAAA);
            g.fill(sx - 4, sy - 4, sx + 5, sy + 5, 0xFF000000);
            g.fill(sx - 3, sy - 3, sx + 4, sy + 4, rgb);
        }
        boolean hide = nav.outsidePreset(
                mouseX, mouseY, f.vcx(), f.vcz()); // the pointer over the hidden part of a preset's map hovers nothing
        MapOverlayView ov = view(nav, f, hide ? -10000 : (int) mouseX, hide ? -10000 : (int) mouseY, pt);
        MapOverlayView menuView = h.compact() ? null : hide ? view(nav, f, (int) mouseX, (int) mouseY, pt) : ov;
        MapGroups.beginFrame(ov);
        if (WorldOptions.regionsButton(world))
            MapAtlasOverlay.draw(
                    g,
                    font,
                    ov,
                    ov.mouseInside()
                            && !h.search().active()
                            && !MapMenus.over(mouseX, mouseY)); // no region outlines on dungeon / conquest maps
        MapRegionOverlay.draw(g, font, ov);
        MapPondOverlay.draw(g, font, ov);
        MapOreOverlay.draw(g, font, ov);
        MapChestOverlay.draw(g, font, ov);
        MapSpawnOverlay.draw(g, font, ov);
        MapMarkerOverlay.draw(g, font, ov);
        MapGroups.flush(g, font, (int) mouseX, (int) mouseY);
        MapLiveOverlay.draw(
                g,
                font,
                ov,
                menuView,
                h.presetMask()); // other players / mobs (tier-coloured dots) and the menu row, before the player arrow
        MapVillageOverlay.draw(g, font, ov); // guild village maps only: the building names, above the markers and dots
        if (WorldOptions.regionsButton(world) && !h.compact())
            MapAtlasOverlay.drawTooltip(
                    g, font, ov); // after every icon overlay: the game keeps the first tooltip of a frame, so icons win
        if (!h.compact()) drawPanels(g, font, f, view, h, world, mouseX, mouseY);
        drawPlayer(g, nav, f, view, world, pt);
    }

    private static void drawPanels(
            GuiGraphicsExtractor g,
            Font font,
            MapFrame f,
            MapView view,
            Hooks h,
            String world,
            double mouseX,
            double mouseY) {
        MapWaypointsPanel.draw(
                g,
                font,
                f.vx(),
                f.vy(),
                f.vw(),
                PaintButtonLayout.panelOffset(h.waypointsTop(), MapRegionPaint.enabled()),
                (int) mouseX,
                (int) mouseY,
                h.centreOnPlace(),
                h.markCentre());
        h.search().draw(g, font, view, f.vcx(), f.vcz(), world, f.vx(), f.vy(), (int) mouseX, (int)
                mouseY); // last, so its result list sits on top
    }

    private static void drawPlayer(
            GuiGraphicsExtractor g, MapNav nav, MapFrame f, MapView view, String world, float pt) {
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
