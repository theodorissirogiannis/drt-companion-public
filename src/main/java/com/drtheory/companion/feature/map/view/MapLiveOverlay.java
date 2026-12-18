package com.drtheory.companion.feature.map.view;

import com.drtheory.companion.core.config.CompanionConfig;
import com.drtheory.companion.core.domain.Tier;
import com.drtheory.companion.feature.hud.BossBars;
import com.drtheory.companion.feature.hud.parse.DrPanels;
import com.drtheory.companion.feature.map.LabelLayout;
import com.drtheory.companion.feature.map.MapModule;
import com.drtheory.companion.feature.map.MapPerf;
import com.drtheory.companion.feature.map.MobVisibility;
import com.drtheory.companion.feature.map.NameChips;
import com.drtheory.companion.feature.map.NameMode;
import com.drtheory.companion.feature.map.WorldOptions;
import com.drtheory.companion.feature.map.markers.MarkerFilter;
import com.drtheory.companion.feature.map.markers.MarkerGroup;
import com.drtheory.companion.feature.map.obs.LiveEntities;
import com.drtheory.companion.feature.map.obs.LiveMob;
import com.drtheory.companion.feature.map.obs.LivePlayer;
import com.drtheory.companion.feature.map.obs.Npc;
import com.drtheory.companion.feature.map.obs.NpcObserver;
import com.drtheory.companion.feature.map.obs.NpcSet;
import com.drtheory.companion.feature.map.obs.PlayerKind;
import com.drtheory.companion.ui.Theme;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.PlayerSkin;

/**
 * Live entities on a map (plan P6): what the client tracks right now, drawn through {@link MapOverlayView} so the
 * fullscreen map and the minimap share it. Three families, each with its own switch (Layers popover / minimap setting; players are
 * on the minimap only), mobs also by tier (Markers menu):
 * <ul>
 * <li><b>Mobs</b> (elites included, the observed elite spawn areas are {@link MapSpawnOverlay}'s): the webapp's head of the mob's entity type ({@link MapIcons#mobHead}) with a 1-px outline
 * in the webapp's tier colour (no tier = grey); an elite is bigger and has a soft pulsing glow instead of the plain outline,
 * a named elite also shows its name in gold.</li>
 * <li><b>Players</b> (minimap) and <b>NPCs</b> ({@link PlayerKind}: DR's NPCs are player entities, told apart by the tab list): the
 * 8x8 face with the hat layer of the entity's skin, framed white for a player and amber for an NPC; the name shows on
 * hover (an NPC's is its DR nameplate).</li>
 * </ul>
 * Icons are small on the minimap ({@code labels} off). Every entity is drawn at its own interpolated position at the
 * frame's partial tick ({@link MapOverlayView#partialTick}, {@code LivePos}), not where the 200 ms scan saw it. Hover
 * shows name, level, tier and HP when the nameplate has it. Only the current world is drawn (the client tracks nothing
 * elsewhere). Also draws the map's menu row ({@link MapMenus}) after the entities, so {@code GuiMap} needs one draw call for it.
 */
public final class MapLiveOverlay {

    private static final int GOLD = 0xFFFFAA00, NPC_FRAME = 0xFFFBBF24, PLAYER_FRAME = 0xFFFFFFFF;
    private static final int PARTY_NAME = 0xFF86EFAC, PLAIN_NAME = 0xFFE5E7EB;
    private static final float NAME_SCALE = 0.7F;
    private static double best;
    private static List<Component> tip;

    public static void draw(GuiGraphicsExtractor g, Font font, MapOverlayView v) {
        draw(g, font, v, v, null);
    }

    /**
     * As above with the entities and the menu row on different views (a preset hides the pointer from what lies outside its area, but the menu row
     * keeps the real one; null draws no menu row), and {@code beforeMenus} run between the two (the preset mask covers the entities, never the menu row).
     */
    public static void draw(
            GuiGraphicsExtractor g, Font font, MapOverlayView v, MapOverlayView menuView, Runnable beforeMenus) {
        MapPerfLine.draw(g, font, v);
        drawEntities(
                g,
                font,
                v,
                true,
                true,
                false,
                MarkerFilter.groupOn(v.world(), MarkerGroup.NPCS),
                true,
                NameMode.OFF); // mobs by the Mobs tiers; other players show on the minimap only
        if (MarkerFilter.groupOn(v.world(), MarkerGroup.NPCS)) knownNpcs(g, font, v);
        if (beforeMenus != null) beforeMenus.run();
        if (menuView != null)
            MapMenus.draw(g, font, menuView); // on top of the entities; none while the map is the faded one
    }

    /**
     * The entities only (no Layers button): what the minimap calls, with its own choice of families. {@code labels} off
     * is the minimap: smaller icons, no named-elite names (there is no room). Elites (normal and named, with their glow) have a switch
     * of their own, so they show with the Mobs switch off.
     */
    public static void drawEntities(
            GuiGraphicsExtractor g,
            Font font,
            MapOverlayView v,
            boolean showMobs,
            boolean showElites,
            boolean showPlayers,
            boolean showNpcs,
            boolean labels,
            NameMode names) {
        long perfT = MapPerf.start();
        try {
            drawEntities0(g, font, v, showMobs, showElites, showPlayers, showNpcs, labels, names);
        } finally {
            MapPerf.end(MapPerf.Sub.OV_LIVE, perfT);
        }
    }

    private static void drawEntities0(
            GuiGraphicsExtractor g,
            Font font,
            MapOverlayView v,
            boolean showMobs,
            boolean showElites,
            boolean showPlayers,
            boolean showNpcs,
            boolean labels,
            NameMode names) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || v.world() == null || !v.world().equals(MapModule.drawWorld())) return;
        showMobs &= WorldOptions.allows(
                v.world(), MarkerGroup.MOBS); // the world's table: no mobs on a conquest map, no NPCs in a dungeon
        showElites &= WorldOptions.allows(v.world(), MarkerGroup.ELITES);
        showNpcs &= WorldOptions.allows(v.world(), MarkerGroup.NPCS);
        if (!showMobs && !showElites && !showPlayers && !showNpcs) return;
        LiveEntities.Snapshot snap = LiveEntities.snapshot(mc);
        float pt = v.partialTick();
        boolean hoverOk = v.mouseInside() && !MapLayerToggles.over(v.mouseX(), v.mouseY());
        best = Double.MAX_VALUE;
        tip = null;
        if (showMobs || showElites) {
            int size = labels ? 14 : 9;
            long now = System.currentTimeMillis();
            for (LiveMob m : snap.mobs()) {
                if (m.elite() ? !showElites : !showMobs) continue;
                boolean named = m.elite() && CompanionConfig.namedElites().containsKey(m.name());
                if (!(m.elite()
                        ? MarkerFilter.eliteOn(named ? MarkerGroup.NAMED_ELITES : MarkerGroup.ELITES, m.tier())
                        : MarkerFilter.mobOn(m.tier()))) continue;
                double my = m.yAt(pt);
                if (!(labels ? v.showsHeight(my) : MobVisibility.onMinimap(v.showsHeight(my), my, mc.player.getY())))
                    continue;
                int sx = (int) Math.round(v.screenX(m.xAt(pt))), sy = (int) Math.round(v.screenY(m.zAt(pt)));
                int reach = MapIcons.halfExtent(m.elite() ? MapIcons.eliteSize(size) : size, m.elite());
                if (!v.overlaps(sx - reach, sy - reach, sx + reach, sy + reach)) continue;
                MapIcons.mobHead(g, m.type(), m.tier(), m.elite(), sx, sy, size, now);
                if (labels && named && v.zoom() >= 0.25) {
                    g.text(font, m.name(), sx - font.width(m.name()) / 2, sy - reach - 10, GOLD, true);
                }
                if (hoverOk) consider(v, sx, sy, reach + 1, () -> mobTooltip(m, named));
            }
        }
        if (showPlayers) people(g, font, v, snap.players(), false, labels, hoverOk, names);
        if (showNpcs) people(g, font, v, snap.npcs(), true, labels, hoverOk, NameMode.OFF);
        if (tip != null) g.setComponentTooltipForNextFrame(font, tip, v.mouseX(), v.mouseY());
    }

    /**
     * The NPCs the map knows (the bundled ones and those it remembers, {@link NpcObserver}) as amber icons; one a live NPC stands
     * within 4 blocks of is left out (the live one is drawn). Fullscreen map only; the tooltip has name, role, sub-region, position.
     */
    private static void knownNpcs(GuiGraphicsExtractor g, Font font, MapOverlayView v) {
        Minecraft mc = Minecraft.getInstance();
        String world = v.world();
        if (world == null || mc.player == null) return;
        List<LivePlayer> live =
                world.equals(MapModule.drawWorld()) ? LiveEntities.snapshot(mc).npcs() : List.of();
        boolean hoverOk = v.mouseInside() && !MapLayerToggles.over(v.mouseX(), v.mouseY());
        double bestD = Double.MAX_VALUE;
        Npc hover = null;
        for (Npc n : NpcSet.withoutLive(NpcObserver.known(world), live)) {
            if (!v.showsHeight(n.y())) continue;
            int sx = (int) Math.round(v.screenX(n.x())), sy = (int) Math.round(v.screenY(n.z()));
            if (!v.overlaps(sx - 6, sy - 6, sx + 6, sy + 6)) continue;
            g.fill(sx - 4, sy - 4, sx + 4, sy + 4, 0xFF000000);
            g.fill(sx - 3, sy - 3, sx + 3, sy + 3, NPC_FRAME);
            g.fill(sx - 2, sy - 2, sx + 2, sy + 2, 0xFF2A3342);
            double d = Math.hypot(v.mouseX() - sx, v.mouseY() - sy);
            if (hoverOk && d <= 6 && d < bestD) {
                bestD = d;
                hover = n;
            }
        }
        if (hover != null) g.setComponentTooltipForNextFrame(font, knownTooltip(hover), v.mouseX(), v.mouseY());
    }

    private static List<Component> knownTooltip(Npc n) {
        List<Component> l = new ArrayList<>();
        l.add(Component.literal(n.name()).withStyle(s -> s.withColor(0xFBBF24).withBold(true)));
        l.add(Component.literal(n.role().isEmpty() ? "NPC" : n.role()).withStyle(s -> s.withColor(0x9CA3AF)));
        if (n.subRegion() != null) l.add(Component.literal(n.subRegion()));
        l.add(Component.literal(Math.round(n.x()) + ", " + Math.round(n.y()) + ", " + Math.round(n.z()) + "  ·  "
                        + distance(n.x(), n.z()))
                .withStyle(s -> s.withColor(0x6B7280)));
        return l;
    }

    /** Players or NPCs as skin faces; the name (an NPC's nameplate) is the hover tooltip. */
    private static void people(
            GuiGraphicsExtractor g,
            Font font,
            MapOverlayView v,
            List<LivePlayer> list,
            boolean npc,
            boolean labels,
            boolean hoverOk,
            NameMode names) {
        float pt = v.partialTick();
        int size = labels ? 10 : 8, frame = npc ? NPC_FRAME : PLAYER_FRAME;
        Map<String, int[]> spots = new HashMap<>();
        double eyeY = Minecraft.getInstance().player.getY();
        for (LivePlayer p : list) {
            // the minimap shows every player it has (an arrow marks one well above or below); the full map keeps its
            // layer
            boolean always = !labels && !npc;
            if (!always && !v.showsHeight(p.yAt(pt))) continue;
            int sx = (int) Math.round(v.screenX(p.xAt(pt))), sy = (int) Math.round(v.screenY(p.zAt(pt)));
            int half = size / 2 + 2;
            if (!v.overlaps(sx - half, sy - half, sx + half, sy + half)) continue;
            if (p.skin() instanceof PlayerSkin skin) {
                int x0 = sx - size / 2, y0 = sy - size / 2;
                g.fill(x0 - 1, y0 - 1, x0 + size + 1, y0 + size + 1, 0xFF000000);
                PlayerFaceExtractor.extractRenderState(g, skin, x0, y0, size);
                MapDraw.frame(g, x0 - 1, y0 - 1, x0 + size + 1, y0 + size + 1, frame);
            } else {
                MapDraw.dot(g, sx, sy, 2, 0xFF000000 | (frame & 0xFFFFFF)); // skin not known yet
            }
            if (always) heightMark(g, font, sx, sy, size, MobVisibility.heightSide(p.yAt(pt), eyeY));
            spots.put(p.name(), new int[] {sx, sy, size});
            if (hoverOk) consider(v, sx, sy, half + 1, () -> npc ? npcTooltip(p) : playerTooltip(p));
        }
        if (names != NameMode.OFF && !spots.isEmpty()) names(g, font, v, list, spots, names);
    }

    /** A small ▲ (above) or ▼ (below) beside a face, for a player more than {@link MobVisibility#SIDE_Y} blocks off your height. */
    private static void heightMark(GuiGraphicsExtractor g, Font font, int sx, int sy, int size, int side) {
        if (side == 0) return;
        String mark = side > 0 ? "▲" : "▼";
        float sc = 0.6F;
        g.pose().pushMatrix();
        g.pose().translate(sx + size / 2F + 1, sy - font.lineHeight * sc / 2F);
        g.pose().scale(sc, sc);
        g.text(font, mark, 0, 0, side > 0 ? 0xFF86EFAC : 0xFFFCA5A5, true);
        g.pose().popMatrix();
    }

    /** The party's names in DR's party frame (lower case), so a face can be told as a party member's. */
    private static Set<String> partyNames() {
        Set<String> out = new HashSet<>();
        DrPanels.Panel panel = BossBars.panel();
        if (panel != null) for (DrPanels.Member m : panel.members) out.add(m.name.toLowerCase(Locale.ROOT));
        return out;
    }

    private static final LabelLayout NAME_SLOTS = new LabelLayout(1);

    /**
     * A small name on a dark chip under each face: party members first (in colour), then the nearest, at most
     * {@link NameMode#MAX_NAMES}; a name that would cover one already placed goes to another free spot around its face ({@link NameChips}).
     */
    private static void names(
            GuiGraphicsExtractor g,
            Font font,
            MapOverlayView v,
            List<LivePlayer> list,
            Map<String, int[]> spots,
            NameMode mode) {
        Minecraft mc = Minecraft.getInstance();
        Set<String> party = partyNames();
        boolean tab = mc.options.keyPlayerList.isDown();
        List<NameMode.Cand> all = new ArrayList<>();
        for (LivePlayer p : list) {
            if (!spots.containsKey(p.name())) continue;
            all.add(new NameMode.Cand(
                    p.name(),
                    Math.hypot(p.x() - mc.player.getX(), p.z() - mc.player.getZ()),
                    party.contains(p.name().toLowerCase(Locale.ROOT))));
        }
        NAME_SLOTS.clear();
        float sc = NAME_SCALE;
        for (NameMode.Cand c : mode.pick(all, tab, NameMode.MAX_NAMES)) {
            int[] at = spots.get(c.name());
            int w = (int) Math.ceil(font.width(c.name()) * sc), h = (int) Math.ceil(font.lineHeight * sc);
            int cw = w + 2, ch = h + 1;
            int[] chip = NameChips.place(NAME_SLOTS, at[0], at[1], at[2], cw, ch);
            if (chip == null) continue;
            int x0 = chip[0], y0 = chip[1], x1 = x0 + cw, y1 = y0 + ch;
            g.fill(x0, y0, x1, y1, 0xB0101318);
            g.pose().pushMatrix();
            g.pose().translate(x0 + 1, y0 + 1);
            g.pose().scale(sc, sc);
            g.text(font, c.name(), 0, 0, c.party() ? PARTY_NAME : PLAIN_NAME, false);
            g.pose().popMatrix();
        }
    }

    /** Keeps the tooltip of the nearest entity under the mouse (built only for a new nearest). */
    private static void consider(MapOverlayView v, int sx, int sy, int radius, Supplier<List<Component>> make) {
        double d = Math.hypot(v.mouseX() - sx, v.mouseY() - sy);
        if (d <= radius && d < best) {
            best = d;
            tip = make.get();
        }
    }

    private static List<Component> mobTooltip(LiveMob m, boolean named) {
        int rgb = Theme.tierText(Tier.of(m.tier()));
        List<Component> l = new ArrayList<>();
        l.add(Component.literal(m.name())
                .withStyle(s -> s.withColor(named ? 0xFFAA00 : rgb).withBold(m.elite())));
        StringBuilder sb = new StringBuilder();
        sb.append(m.level() > 0 ? "Level " + m.level() : "Level unknown");
        sb.append(m.tier() > 0 ? "  ·  Tier " + m.tier() : "  ·  no tier");
        if (named) sb.append("  ·  Named elite");
        else if (m.elite()) sb.append("  ·  Elite");
        l.add(Component.literal(sb.toString()));
        if (m.hp() >= 0)
            l.add(Component.literal(
                    "HP " + String.format("%,d", m.hp()) + " (" + Math.round(m.hpFrac() * 100) + " % of the bar)"));
        l.add(Component.literal(distance(m.x(), m.z()) + "  ·  " + Math.round(m.x()) + ", " + Math.round(m.y()) + ", "
                        + Math.round(m.z()))
                .withStyle(s -> s.withColor(0x6B7280)));
        return l;
    }

    /** "42 blocks away" from the local player (empty when there is none). */
    static String distance(double x, double z) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return "";
        return Math.round(Math.hypot(x - mc.player.getX(), z - mc.player.getZ())) + " blocks away";
    }

    private static List<Component> npcTooltip(LivePlayer p) {
        List<Component> l = new ArrayList<>();
        l.add(Component.literal(p.name()).withStyle(s -> s.withColor(0xFBBF24).withBold(true)));
        l.add(Component.literal(p.role().isEmpty() ? "NPC" : p.role()).withStyle(s -> s.withColor(0x9CA3AF)));
        l.add(Component.literal(Math.round(p.x()) + ", " + Math.round(p.y()) + ", " + Math.round(p.z()))
                .withStyle(s -> s.withColor(0x6B7280)));
        return l;
    }

    private static List<Component> playerTooltip(LivePlayer p) {
        List<Component> l = new ArrayList<>();
        l.add(Component.literal(p.name()).withStyle(s -> s.withBold(true)));
        l.add(Component.literal("Player").withStyle(s -> s.withColor(0x9CA3AF)));
        l.add(Component.literal(Math.round(p.x()) + ", " + Math.round(p.y()) + ", " + Math.round(p.z()))
                .withStyle(s -> s.withColor(0x6B7280)));
        return l;
    }

    private MapLiveOverlay() {}
}
