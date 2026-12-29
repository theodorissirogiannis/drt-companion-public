package com.drtheory.companion.feature.map.waypoints;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.api.v0.HudPhase;
import com.drtheory.companion.api.v0.ui.DataPalettes;
import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.api.v0.ui.UiAnchor;
import com.drtheory.companion.api.v0.ui.UiContribution;
import com.drtheory.companion.api.v0.ui.UiNode;
import com.drtheory.companion.api.v0.ui.UiSurface;
import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.core.domain.Tier;
import com.drtheory.companion.core.domain.world.WorldCatalog;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.core.io.AtomicFiles;
import com.drtheory.companion.core.io.DataDirs;
import com.drtheory.companion.core.io.DataLayout;
import com.drtheory.companion.feature.map.MapModule;
import com.drtheory.companion.feature.map.MapSettings;
import com.drtheory.companion.feature.map.MapTokens;
import com.drtheory.companion.platform.session.Session;
import com.drtheory.companion.ui.CoreTokens;
import com.drtheory.companion.ui.Theme;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/**
 * Wiki waypoints, minimap-style: a diamond in the place's tier colour drawn on the HUD where the place is, with its
 * name, coordinates and distance; pinned to the screen edge (pointing towards it) while it is off-screen or behind you.
 * Places without a known height (regions, sub-regions) are drawn level with your eyes. Removed automatically within
 * 32 blocks unless pinned (horizontal distance when the height isn't known; the death waypoint only after the player has been farther away once, and never while a spectator), or from the wiki. Kept across relogs
 * (drt-companion/waypoints.json); hidden (and kept) while the Wiki module is off. Off-screen ones sit on the screen
 * edge by bearing: ahead = top, behind = bottom. The death waypoint ({@link DeathWaypoint}) is one of them, drawn with a
 * skeleton skull, and it shows and is removed on reaching it whether or not the Wiki module is on.
 */
public final class WaypointBook {

    public static final int REACHED = 32;
    private static final List<WorldCatalog.Place> ACTIVE = new ArrayList<>();
    private static boolean loaded = false;
    /** Death waypoints the player has been more than {@link #REACHED} blocks away from since the death: only these are removed on reaching them. Kept per launch, not saved (the first tick far away arms it again). */
    private static final java.util.Set<String> ARMED = new java.util.HashSet<>();

    /**
     * Waypoints the mod sets itself (the active beacons of a conquest): drawn like the others but never saved, never listed in the
     * waypoint panel, never removed on reaching them and never mixed with the player's own. Replaced as a whole by {@link #setAuto}.
     */
    private static volatile List<WorldCatalog.Place> AUTO = List.of();

    public static void setAuto(List<WorldCatalog.Place> places) {
        AUTO = List.copyOf(places);
    }

    /** Places other modules want drawn (the marked shops): asked every frame, drawn like the mod's own, never saved or listed, whatever the Wiki module says. */
    private static volatile java.util.function.Supplier<List<WorldCatalog.Place>> EXTRA = List::of;

    public static void extra(java.util.function.Supplier<List<WorldCatalog.Place>> source) {
        EXTRA = source;
    }

    /** What the owner of the extra places does to take one off ({@link #removeExtra}), and how it says so on the map's menu. */
    private static volatile java.util.function.Consumer<WorldCatalog.Place> extraRemover = p -> {};

    private static volatile java.util.function.Function<WorldCatalog.Place, String> extraLabel = p -> "Remove";

    public static void extraRemover(
            java.util.function.Consumer<WorldCatalog.Place> remover,
            java.util.function.Function<WorldCatalog.Place, String> label) {
        extraRemover = remover;
        extraLabel = label;
    }

    /** Takes an extra place off (a marked shop is unmarked). */
    public static void removeExtra(WorldCatalog.Place p) {
        extraRemover.accept(p);
    }

    /** The row of the map's menu that takes an extra place off. */
    public static String removeLabel(WorldCatalog.Place p) {
        return extraLabel.apply(p);
    }

    /**
     * The extra place of a map world nearest to the screen point ({@code sx}, {@code sy}) within {@code reach} pixels, or null;
     * {@code toX} / {@code toZ} map a block coordinate (its middle) to the screen. The place is the one on show: the Wiki module's
     * setting does not hide it.
     */
    public static WorldCatalog.Place extraNear(
            String world,
            java.util.function.DoubleToLongFunction toX,
            java.util.function.DoubleToLongFunction toZ,
            int sx,
            int sy,
            int reach) {
        WorldCatalog.Place best = null;
        long bestD = (long) reach * reach + 1;
        for (WorldCatalog.Place p : EXTRA.get()) {
            if (!p.shownIn(world)) continue;
            long dx = toX.applyAsLong(p.x()) - sx, dy = toZ.applyAsLong(p.z()) - sy, d = dx * dx + dy * dy;
            if (d < bestD) {
                bestD = d;
                best = p;
            }
        }
        return best;
    }

    public static List<WorldCatalog.Place> active() {
        load();
        return Collections.unmodifiableList(ACTIVE);
    }

    /** The waypoints that show in a map world (those of another world, e.g. a dungeon's points of interest, stay stored but hidden). */
    public static List<WorldCatalog.Place> activeIn(String world) {
        List<WorldCatalog.Place> out = new ArrayList<>();
        for (WorldCatalog.Place p : shown()) if (p.shownIn(world)) out.add(p);
        return out;
    }

    /** What is drawn: the waypoints and the mod's own while the Wiki module is on, else the death waypoint alone. */
    private static List<WorldCatalog.Place> shown() {
        load();
        boolean wiki = Settings.MODULE_WIKI.get();
        List<WorldCatalog.Place> out = new ArrayList<>();
        for (WorldCatalog.Place p : ACTIVE) if ((wiki || p.isDeath()) && !p.hidden()) out.add(p);
        if (wiki) {
            out.addAll(AUTO);
            out.addAll(EventWaypoints.places(
                    MapSettings.RIFT_WAYPOINTS.get(),
                    MapSettings.GATEWAY_WAYPOINTS.get(),
                    MapSettings.eventMinTier(),
                    System.currentTimeMillis()));
        }
        out.addAll(EXTRA.get());
        return out;
    }

    /** The player's waypoints that are listed now (the panel's rows): all of them with the Wiki module on, else the death waypoint. A hidden one is listed but not drawn. */
    public static List<WorldCatalog.Place> listed() {
        load();
        boolean wiki = Settings.MODULE_WIKI.get();
        List<WorldCatalog.Place> out = new ArrayList<>();
        for (WorldCatalog.Place p : ACTIVE) if (wiki || p.isDeath()) out.add(p);
        return out;
    }

    /** {@link #listed()} plus the rift and gateway waypoints of live events: the waypoint panel's rows, each one removable on its own. */
    public static List<WorldCatalog.Place> listedWithEvents() {
        List<WorldCatalog.Place> out = listed();
        if (Settings.MODULE_WIKI.get())
            out.addAll(EventWaypoints.places(
                    MapSettings.RIFT_WAYPOINTS.get(),
                    MapSettings.GATEWAY_WAYPOINTS.get(),
                    MapSettings.eventMinTier(),
                    System.currentTimeMillis()));
        return out;
    }

    /** Removes a waypoint of the panel: an event's is dismissed for the rest of the event, any other is deleted. */
    public static void removeListed(WorldCatalog.Place p) {
        if (EventWaypoints.PLACE_KIND.equals(p.kind())) EventWaypoints.dismiss(p);
        else remove(p);
    }

    /** Removes every waypoint of the panel, the events' included. */
    public static void clearListed() {
        for (WorldCatalog.Place p : listedWithEvents())
            if (EventWaypoints.PLACE_KIND.equals(p.kind())) EventWaypoints.dismiss(p);
        clear();
    }

    /** The death waypoint, or null. */
    public static WorldCatalog.Place death() {
        load();
        for (WorldCatalog.Place p : ACTIVE) if (p.isDeath()) return p;
        return null;
    }

    /** Sets the waypoint of a death at this spot (the earlier one goes) when the setting and the place allow it; returns whether one was made. */
    public static synchronized boolean setDeath(double x, double y, double z, String dimension) {
        DeathWaypoint.Decision d = DeathWaypoint.decide(
                MapSettings.DEATH_WAYPOINT.get(), MapModule.world(), MapModule.drawWorld(), dimension);
        if (!d.create()) return false;
        load();
        ARMED.clear();
        List<WorldCatalog.Place> next = DeathWaypoint.replacing(ACTIVE, DeathWaypoint.at(x, y, z, d.world()));
        ACTIVE.clear();
        ACTIVE.addAll(next);
        save();
        return true;
    }

    public static boolean isActive(WorldCatalog.Place p) {
        return indexOf(p) >= 0;
    }

    /** Adds the waypoint, or removes it when it is already set. */
    public static void toggle(WorldCatalog.Place p) {
        load();
        int i = indexOf(p);
        if (i >= 0) ACTIVE.remove(i);
        else ACTIVE.add(p);
        save();
    }

    /** Hides a pinned waypoint (not drawn on the HUD, the minimap or the map; still listed and kept) or shows it again. */
    public static void setHidden(WorldCatalog.Place p, boolean hidden) {
        load();
        int i = indexOf(p);
        if (i < 0) return;
        WorldCatalog.Place now = WaypointFile.hidden(ACTIVE.get(i), hidden); // only a pinned waypoint can be hidden
        if (now.equals(ACTIVE.get(i))) return;
        ACTIVE.set(i, now);
        save();
    }

    /** Whether the waypoint is set and hidden. */
    public static boolean isHidden(WorldCatalog.Place p) {
        load();
        int i = indexOf(p);
        return i >= 0 && ACTIVE.get(i).hidden();
    }

    public static final int MAX_NAME = WaypointFile.MAX_NAME;

    /**
     * Gives a pinned waypoint another name (trimmed, cut to {@value #MAX_NAME}); a blank name or the same one changes nothing. Returns the
     * waypoint as it is now (what the panel keeps pointing at), or null when none was renamed.
     */
    public static WorldCatalog.Place rename(WorldCatalog.Place p, String typed) {
        load();
        int i = indexOf(p);
        WorldCatalog.Place renamed = i < 0 ? null : WaypointFile.renamed(ACTIVE.get(i), typed);
        if (renamed == null) return null;
        ACTIVE.set(i, renamed);
        save();
        return renamed;
    }

    /**
     * The pinned, drawn waypoint of a map world nearest to the screen point ({@code sx}, {@code sy}) within {@code reach} pixels, or null
     * ({@code toX} / {@code toZ} map a block coordinate's middle to the screen): what a right-click on a permanent waypoint opens its menu on.
     */
    public static WorldCatalog.Place keptNear(
            String world,
            java.util.function.DoubleToLongFunction toX,
            java.util.function.DoubleToLongFunction toZ,
            int sx,
            int sy,
            int reach) {
        WorldCatalog.Place best = null;
        long bestD = (long) reach * reach + 1;
        for (WorldCatalog.Place p : activeIn(world)) {
            if (!p.keep() || p.isDeath() || !ACTIVE.contains(p)) continue;
            long dx = toX.applyAsLong(p.x()) - sx, dy = toZ.applyAsLong(p.z()) - sy, d = dx * dx + dy * dy;
            if (d < bestD) {
                bestD = d;
                best = p;
            }
        }
        return best;
    }

    /** Pins the waypoint (never removed on reaching it) or unpins it (which also shows it again); a waypoint that is not set yet is added pinned. */
    public static void setKeep(WorldCatalog.Place p, boolean keep) {
        load();
        int i = indexOf(p);
        if (i >= 0) ACTIVE.set(i, ACTIVE.get(i).withKeep(keep));
        else ACTIVE.add(p.withKeep(keep));
        save();
    }

    /** Whether the waypoint is set and pinned. */
    public static boolean isKept(WorldCatalog.Place p) {
        load();
        int i = indexOf(p);
        return i >= 0 && ACTIVE.get(i).keep();
    }

    public static void remove(WorldCatalog.Place p) {
        load();
        int i = indexOf(p);
        if (i >= 0) {
            ACTIVE.remove(i);
            save();
        }
    }

    public static void clear() {
        load();
        ACTIVE.clear();
        save();
    }

    private static int indexOf(WorldCatalog.Place p) {
        load();
        for (int i = 0; i < ACTIVE.size(); i++) {
            WorldCatalog.Place a = ACTIVE.get(i);
            if (a.name().equals(p.name()) && a.x() == p.x() && a.z() == p.z() && Objects.equals(a.world(), p.world()))
                return i;
        }
        return -1;
    }

    /** Distance from the player to a place (horizontal when its height isn't known), or -1 without a player. */
    public static double distance(WorldCatalog.Place p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return -1;
        return DeathWaypoint.distance(mc.player.getX(), mc.player.getY(), mc.player.getZ(), p);
    }

    public static void tick(Minecraft mc) {
        if (mc.player == null || mc.level == null) return;
        load();
        if (mc.level.getGameTime() % 10 != 0) return;
        tickReach(
                mc.player.getX(),
                mc.player.getY(),
                mc.player.getZ(),
                mc.player.isSpectator(),
                MapModule.drawWorld(),
                Settings.MODULE_WIKI.get(),
                System.currentTimeMillis());
    }

    /**
     * Every tenth tick: removes the event waypoints and the waypoints the player has reached. {@code world} is the map world that is drawn
     * ({@link MapModule#drawWorld}, the one the waypoints are filed and shown under), not the scan's, which stays null until a tab is seen.
     */
    static void tickReach(double px, double py, double pz, boolean spectator, String world, boolean wiki, long now) {
        if (wiki) {
            for (WorldCatalog.Place p : EventWaypoints.removeReached(px, py, pz, world, REACHED, now))
                Session.chat("Reached " + eventTitle(p.name()) + " §r— waypoint removed");
        }
        if (ACTIVE.isEmpty()) return;
        List<WorldCatalog.Place> candidates = new ArrayList<>();
        for (WorldCatalog.Place p : ACTIVE) if (wiki || p.isDeath()) candidates.add(p);
        List<WorldCatalog.Place> reached =
                DeathWaypoint.removable(candidates, px, py, pz, world, REACHED, spectator, ARMED);
        if (reached.isEmpty()) return;
        for (WorldCatalog.Place p : reached) {
            int i = indexOf(p);
            if (i >= 0) ACTIVE.remove(i);
            Session.chat(
                    p.isDeath()
                            ? "Reached your death point §r— waypoint removed"
                            : "Reached §" + Theme.tierCode(Tier.of(p.tier())) + p.name() + "§r — waypoint removed");
        }
        save();
    }

    /** An event waypoint's name without its time left ("Lesser Rift Tear Lv 17"). */
    private static String eventTitle(String name) {
        int i = name.indexOf(" \u00b7 ");
        return i < 0 ? name : name.substring(0, i);
    }

    /**
     * The map world a rift or gateway broadcast belongs to: the world the player is in, or null when none is known or the player is in a
     * dungeon, conquest or other instance (the broadcast refers to the overworld; nothing is made there).
     */
    public static String eventWorld() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) return null;
        String dim = mc.level == null ? null : mc.level.dimension().identifier().toString();
        DeathWaypoint.Decision d = DeathWaypoint.decide(true, MapModule.world(), MapModule.drawWorld(), dim);
        return d.create() ? d.world() : null;
    }

    public static String coords(WorldCatalog.Place p) {
        return p.x() + ", " + (p.y() == null ? "" : p.y() + ", ") + p.z();
    }

    /** The contribution id: one full-frame canvas in the world layer, not a Move HUD element. */
    static final Id WAYPOINTS = Id.of("map", "waypoints");

    /** Draw position in the world layer: before the shop markers (20) and the nameplates (30). */
    static final int ORDER = 10;

    /**
     * The waypoints over their places: a fixed full-frame canvas, each place projected by the host. Ungated: it draws by its own
     * settings (the Wiki module, the death waypoint), whether or not the HUD module is on. No model while nothing is shown.
     */
    public static UiContribution contribution() {
        return UiContribution.of(
                        WAYPOINTS,
                        UiSurface.OVERLAY,
                        UiAnchor.fill(),
                        ORDER,
                        () -> shown().isEmpty()
                                ? null
                                : new UiNode.Canvas(
                                        "waypoints", UiNode.Canvas.FRAME, UiNode.Canvas.FRAME, WaypointBook::render))
                .asFixed()
                .inPhase(HudPhase.WORLD_OVERLAY);
    }

    static void render(Painter g, int w, int h, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        List<WorldCatalog.Place> all = shown();
        if (all.isEmpty() || mc.player == null || mc.level == null) return;
        Camera cam = mc.gameRenderer.mainCamera();
        if (cam == null || !cam.isInitialized()) return;
        Vec3 cp = cam.position();
        String here = MapModule.drawWorld();
        for (WorldCatalog.Place p : all) {
            if (!p.shownIn(here)) continue;
            double ty = p.y() == null ? cp.y : p.y() + 1.0;
            double[] at = g.project(p.x() + 0.5, ty, p.z() + 0.5);
            // On screen: the point is inside the frame, a margin in from its edges.
            boolean off = at == null || at[0] < 0.025 * w || at[0] > 0.975 * w || at[1] < 0.05 * h || at[1] > 0.95 * h;
            int sx, sy;
            if (!off) {
                sx = (int) Math.round(at[0]);
                sy = (int) Math.round(at[1]);
            } else {
                double yaw =
                        Math.toRadians(mc.player.getYRot(mc.getDeltaTracker().getGameTimeDeltaPartialTick(true)));
                int[] e = edgePoint(yaw, p.x() + 0.5 - cp.x, p.z() + 0.5 - cp.z, w, h);
                sx = e[0];
                sy = e[1];
            }
            draw(g, p, sx, sy, off, w, h);
        }
    }

    /**
     * Where an off-screen place sits on the frame's edge, by the horizontal bearing from where you face ({@code yaw} in radians;
     * ahead = top, behind = bottom, sides = left / right). The projection's direction flips when the place is behind the camera,
     * which put it in the sky while looking away and down. {@code dx, dz} is the place's offset from the camera.
     */
    static int[] edgePoint(double yaw, double dx, double dz, int w, int h) {
        double fwd = dx * -Math.sin(yaw) + dz * Math.cos(yaw);
        double side = dx * -Math.cos(yaw) + dz * -Math.sin(yaw); // to your right (at yaw 0 you face +Z, right is -X)
        double ang = Math.atan2(side, fwd);
        double ux = Math.sin(ang), uy = -Math.cos(ang);
        double hw = w / 2.0 - 40, hh = h / 2.0 - 30;
        double t = Math.min(
                Math.abs(ux) > 1e-6 ? hw / Math.abs(ux) : Double.MAX_VALUE,
                Math.abs(uy) > 1e-6 ? hh / Math.abs(uy) : Double.MAX_VALUE);
        return new int[] {(int) Math.round(w / 2.0 + ux * t), (int) Math.round(h / 2.0 + uy * t)};
    }

    private static void draw(Painter g, WorldCatalog.Place p, int sx, int sy, boolean edge, int fw, int fh) {
        int rgb = p.argb();
        ColourToken col = MapTokens.data(rgb);
        if (p.isDeath()) skull(g, sx, sy, 1F);
        else {
            diamond(g, sx, sy, 6, CoreTokens.BLACK);
            diamond(g, sx, sy, 5, col);
            diamond(g, sx, sy, 2, MapTokens.data(0xFF000000 | (rgb & 0xFFFFFF) / 2 & 0x7F7F7F));
        }
        double d = distance(p);
        Component name = Component.literal(p.name());
        Component coords = Component.literal(coords(p) + "  ");
        Component dist = Component.literal(
                (d >= 1000 ? String.format(Locale.ROOT, "%.1fk", d / 1000) : Math.round(d) + "") + "m");
        int nw = g.width(name), swd = g.width(coords) + g.width(dist);
        int bw = Math.max(nw, swd) + 6;
        int bx = Math.max(2, Math.min(fw - bw - 2, sx - bw / 2));
        int by = sy + 9;
        if (by + 21 > fh) by = sy - 9 - 21;
        g.fill(bx, by, bw, 21, MapTokens.LABEL_PLATE);
        g.fill(bx, by, 1, 21, col);
        g.text(name, bx + (bw - nw) / 2, by + 2, col, true);
        int sub = bx + (bw - swd) / 2;
        g.text(coords, sub, by + 11, CoreTokens.TEXT, true);
        g.text(dist, sub + g.width(coords), by + 11, DataPalettes.drText('7'), true);
        if (edge) g.fill(sx - 1, sy - 1, 3, 3, CoreTokens.WHITE); // off-screen: white core = "turn this way"
    }

    private static ItemStack skull;

    /** The death waypoint's marker: a skeleton skull (the game's own item picture) centred at (cx, cy), {@code scale} 1 = 16 px. */
    public static void skull(Painter g, int cx, int cy, float scale) {
        if (skull == null) skull = new ItemStack(Items.SKELETON_SKULL);
        g.pushPose();
        g.translate(cx - 8 * scale, cy - 8 * scale);
        g.scale(scale, scale);
        g.stack(skull, 0, 0);
        g.popPose();
    }

    /** A filled diamond of radius r centred at (cx, cy), drawn as horizontal spans. */
    private static void diamond(Painter g, int cx, int cy, int r, ColourToken colour) {
        for (int dy = -r; dy <= r; dy++) {
            int half = r - Math.abs(dy);
            g.fill(cx - half, cy + dy, 2 * half + 1, 1, colour);
        }
    }

    // ------------------------------------------------------------------ persistence

    private static File file() {
        File dir = DataDirs.of(DataLayout.MAP) != null ? DataDirs.of(DataLayout.MAP) : new File("drt-companion/map");
        return new File(dir, "waypoints.json");
    }

    private static synchronized void load() {
        if (loaded) return;
        loaded = true;
        try {
            File f = file();
            if (!f.exists()) return;
            ACTIVE.addAll(WaypointFile.read(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8)));
        } catch (Exception e) {
            AtomicFiles.quarantine(file(), e); // kept as waypoints.json.bad-<epoch> before the next save
        }
    }

    private static void save() {
        AtomicFiles.tryWrite(file(), WaypointFile.write(ACTIVE));
    }

    /** One chat line of the conquest: rift and gateway waypoints, by the settings, tracked even with capture off. */
    public static void conquestChat(String clean, java.util.List<com.drtheory.companion.core.domain.TextHover> hovers) {
        EventWaypoints.onChat(
                clean,
                hovers,
                MapSettings.RIFT_WAYPOINTS.get(),
                MapSettings.GATEWAY_WAYPOINTS.get(),
                eventWorld(),
                System.currentTimeMillis());
    }

    /** On disconnect: forgets the live rift and gateway waypoints. */
    public static void resetEvents() {
        EventWaypoints.reset();
    }

    private WaypointBook() {}
}
