package com.drtheory.companion.feature.map.view;

import com.drtheory.companion.feature.map.BuildingLabels;
import com.drtheory.companion.feature.map.LabelLayout;
import com.drtheory.companion.feature.map.MapModule;
import com.drtheory.companion.feature.map.MapWorld;
import com.drtheory.companion.feature.map.obs.VillageBuildingStore.Building;
import com.drtheory.companion.feature.map.obs.VillageBuildings;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/**
 * The building names of a guild village map (the fullscreen map and the minimap, through {@link MapOverlayView}): DR's name of each building
 * the key NPCs placed ({@link VillageBuildings}), in gold on a dark chip with a gold edge (the region names are plain text), next to the
 * building's NPC. The chip goes above its NPC, and where that spot is taken (by another chip or by the player's arrow) at the nearest free
 * one ({@link BuildingLabels}); a name with no free spot close to its building is left out (zoomed out the buildings are closer than their
 * names are wide), never drawn far away on a long line, and its marker's tooltip names it. The minimap draws the chips smaller. Hover on
 * the big map: name, the NPC that placed it, coordinates, distance.
 */
public final class MapVillageOverlay {

    /** The minimap's chip scale: the names stay legible at its 1/2 pixel per block and 72 to 140 px squares. */
    static final float MINI_SCALE = 0.75F;

    private static final int GOLD = 0xFFFBBF24, EDGE = 0xFFB45309, CHIP = 0xD00D1017, PAD = 2, PIP = 2;
    /** Half side of the box kept free for the player's arrow (the minimap's arrow is smaller). */
    private static final int ARROW = 9, MINI_ARROW = 6;

    private static final LabelLayout LAYOUT = new LabelLayout(2);

    public static void draw(GuiGraphicsExtractor g, Font font, MapOverlayView v) {
        if (!MapWorld.isVillage(v.world())) return;
        boolean fullscreen = v.mouseX() > Integer.MIN_VALUE / 4;
        List<Building> all = VillageBuildings.list(v.world());
        if (all.isEmpty()) return;
        float sc = fullscreen ? 1F : MINI_SCALE;
        boolean hoverOk = fullscreen && v.mouseInside() && !MapLayerToggles.over(v.mouseX(), v.mouseY());
        Building hovered = null;
        LAYOUT.clear();
        reserveArrow(v, fullscreen ? ARROW : MINI_ARROW);
        for (Building b : all) {
            if (!v.showsHeight(b.y())) continue;
            int sx = (int) Math.round(v.screenX(b.x())), sy = (int) Math.round(v.screenY(b.z()));
            int w = font.width(b.name()) + 2 * PAD, h = 9 + 2 * PAD;
            int sw = Math.round(w * sc), sh = Math.round(h * sc);
            if (!v.overlaps(sx - sw - 4, sy - 2 * sh - 4, sx + sw + 4, sy + 2 * sh + 4)) continue;
            int[] at = BuildingLabels.place(LAYOUT, sx, sy, sw, sh, PIP);
            if (at != null) {
                int x0 = at[0], y0 = at[1];
                if (y0 + sh < sy - PIP - 1 || y0 > sy + PIP + 1 || x0 > sx + PIP || x0 + sw < sx - PIP)
                    leader(g, sx, sy, at, sw, sh);
                g.pose().pushMatrix();
                g.pose().translate(x0, y0);
                g.pose().scale(sc, sc);
                g.fill(-1, -1, w + 1, h + 1, EDGE);
                g.fill(0, 0, w, h, CHIP);
                g.text(font, b.name(), PAD, PAD, GOLD, false);
                g.pose().popMatrix();
                if (hoverOk
                        && v.contains(sx, sy)
                        && v.mouseX() >= x0 - 1
                        && v.mouseX() <= x0 + sw + 1
                        && v.mouseY() >= y0 - 1
                        && v.mouseY() <= y0 + sh + 1) hovered = b;
            }
            g.fill(sx - PIP, sy - PIP, sx + PIP, sy + PIP, EDGE);
            g.fill(sx - PIP + 1, sy - PIP + 1, sx + PIP - 1, sy + PIP - 1, GOLD);
            // a name left out for lack of room is still on its marker's tooltip
            if (at == null && hoverOk && Math.abs(v.mouseX() - sx) <= PIP + 2 && Math.abs(v.mouseY() - sy) <= PIP + 2)
                hovered = b;
        }
        if (hovered != null) g.setComponentTooltipForNextFrame(font, tooltip(hovered), v.mouseX(), v.mouseY());
    }

    /** Keeps the player's arrow clear of the chips (when the viewed map is the one the player is in). */
    private static void reserveArrow(MapOverlayView v, int half) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !v.world().equals(MapModule.drawWorld())) return;
        int ax = (int) Math.round(v.screenX(mc.player.getX())), ay = (int) Math.round(v.screenY(mc.player.getZ()));
        LAYOUT.add(ax - half, ay - half, ax + half, ay + half);
    }

    /** A thin line from the chip that moved to its NPC's marker. */
    private static void leader(GuiGraphicsExtractor g, int sx, int sy, int[] at, int sw, int sh) {
        double tx = Math.max(at[0], Math.min(sx, at[0] + sw)), ty = Math.max(at[1], Math.min(sy, at[1] + sh));
        int n = (int) Math.max(Math.abs(tx - sx), Math.abs(ty - sy));
        for (int i = 0; i <= n; i++) {
            int x = (int) Math.round(sx + (tx - sx) * i / Math.max(1, n)),
                    y = (int) Math.round(sy + (ty - sy) * i / Math.max(1, n));
            g.fill(x, y, x + 1, y + 1, EDGE);
        }
    }

    static List<Component> tooltip(Building b) {
        List<Component> l = new ArrayList<>();
        l.add(Component.literal(b.name()).withStyle(s -> s.withColor(0xFBBF24).withBold(true)));
        if (!b.npc().isEmpty()) l.add(Component.literal("Placed by " + b.npc()).withStyle(s -> s.withColor(0x9CA3AF)));
        l.add(Component.literal(Math.round(b.x()) + ", " + Math.round(b.y()) + ", " + Math.round(b.z()) + "  ·  "
                        + MapLiveOverlay.distance(b.x(), b.z()))
                .withStyle(s -> s.withColor(0x6B7280)));
        return l;
    }

    private MapVillageOverlay() {}
}
