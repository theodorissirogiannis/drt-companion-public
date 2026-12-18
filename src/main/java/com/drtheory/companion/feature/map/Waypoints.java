package com.drtheory.companion.feature.map;

import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.core.domain.Tier;
import com.drtheory.companion.core.io.AtomicFiles;
import com.drtheory.companion.feature.hud.HudPos;
import com.drtheory.companion.feature.wiki.WikiData;
import com.drtheory.companion.platform.session.Session;
import com.drtheory.companion.ui.Theme;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/**
 * Wiki waypoints, minimap-style: a diamond in the place's tier colour drawn on the HUD where the place is, with its
 * name, coordinates and distance; pinned to the screen edge (pointing towards it) while it is off-screen or behind you.
 * Places without a known height (regions, sub-regions) are drawn level with your eyes. Removed automatically within
 * 32 blocks unless pinned (horizontal distance when the height isn't known; the death waypoint only after the player has been farther away once, and never while a spectator), or from the wiki. Kept across relogs
 * (drt-companion/waypoints.json); hidden (and kept) while the Wiki module is off. Off-screen ones sit on the screen
 * edge by bearing: ahead = top, behind = bottom. The death waypoint ({@link DeathWaypoint}) is one of them, drawn with a
 * skeleton skull, and it shows and is removed on reaching it whether or not the Wiki module is on.
 */
public final class Waypoints {

    public static final int REACHED = 32;
    private static final List<WikiData.Place> ACTIVE = new ArrayList<>();
    private static boolean loaded = false;
    /** Death waypoints the player has been more than {@link #REACHED} blocks away from since the death: only these are removed on reaching them. Kept per launch, not saved (the first tick far away arms it again). */
    private static final java.util.Set<String> ARMED = new java.util.HashSet<>();

    /**
     * Waypoints the mod sets itself (the active beacons of a conquest): drawn like the others but never saved, never listed in the
     * waypoint panel, never removed on reaching them and never mixed with the player's own. Replaced as a whole by {@link #setAuto}.
     */
    private static volatile List<WikiData.Place> AUTO = List.of();

    public static void setAuto(List<WikiData.Place> places) {
        AUTO = List.copyOf(places);
    }

    /** Places other modules want drawn (the marked shops): asked every frame, drawn like the mod's own, never saved or listed, whatever the Wiki module says. */
    private static volatile java.util.function.Supplier<List<WikiData.Place>> EXTRA = List::of;

    public static void extra(java.util.function.Supplier<List<WikiData.Place>> source) {
        EXTRA = source;
    }

    /** What the owner of the extra places does to take one off ({@link #removeExtra}), and how it says so on the map's menu. */
    private static volatile java.util.function.Consumer<WikiData.Place> extraRemover = p -> {};

    private static volatile java.util.function.Function<WikiData.Place, String> extraLabel = p -> "Remove";

    public static void extraRemover(
            java.util.function.Consumer<WikiData.Place> remover,
            java.util.function.Function<WikiData.Place, String> label) {
        extraRemover = remover;
        extraLabel = label;
    }

    /** Takes an extra place off (a marked shop is unmarked). */
    public static void removeExtra(WikiData.Place p) {
        extraRemover.accept(p);
    }

    /** The row of the map's menu that takes an extra place off. */
    public static String removeLabel(WikiData.Place p) {
        return extraLabel.apply(p);
    }

    /**
     * The extra place of a map world nearest to the screen point ({@code sx}, {@code sy}) within {@code reach} pixels, or null;
     * {@code toX} / {@code toZ} map a block coordinate (its middle) to the screen. The place is the one on show: the Wiki module's
     * setting does not hide it.
     */
    public static WikiData.Place extraNear(
            String world,
            java.util.function.DoubleToLongFunction toX,
            java.util.function.DoubleToLongFunction toZ,
            int sx,
            int sy,
            int reach) {
        WikiData.Place best = null;
        long bestD = (long) reach * reach + 1;
        for (WikiData.Place p : EXTRA.get()) {
            if (!p.shownIn(world)) continue;
            long dx = toX.applyAsLong(p.x()) - sx, dy = toZ.applyAsLong(p.z()) - sy, d = dx * dx + dy * dy;
            if (d < bestD) {
                bestD = d;
                best = p;
            }
        }
        return best;
    }

    public static List<WikiData.Place> active() {
        load();
        return Collections.unmodifiableList(ACTIVE);
    }

    /** The waypoints that show in a map world (those of another world, e.g. a dungeon's points of interest, stay stored but hidden). */
    public static List<WikiData.Place> activeIn(String world) {
        List<WikiData.Place> out = new ArrayList<>();
        for (WikiData.Place p : shown()) if (p.shownIn(world)) out.add(p);
        return out;
    }

    /** What is drawn: the waypoints and the mod's own while the Wiki module is on, else the death waypoint alone. */
    private static List<WikiData.Place> shown() {
        load();
        boolean wiki = Settings.MODULE_WIKI.get();
        List<WikiData.Place> out = new ArrayList<>();
        for (WikiData.Place p : ACTIVE) if ((wiki || p.isDeath()) && !p.hidden()) out.add(p);
        if (wiki) {
            out.addAll(AUTO);
            out.addAll(EventWaypoints.places(
                    Settings.RIFT_WAYPOINTS.get(),
                    Settings.GATEWAY_WAYPOINTS.get(),
                    Settings.EVENT_MIN_TIER.get(),
                    System.currentTimeMillis()));
        }
        out.addAll(EXTRA.get());
        return out;
    }

    /** The player's waypoints that are listed now (the panel's rows): all of them with the Wiki module on, else the death waypoint. A hidden one is listed but not drawn. */
    public static List<WikiData.Place> listed() {
        load();
        boolean wiki = Settings.MODULE_WIKI.get();
        List<WikiData.Place> out = new ArrayList<>();
        for (WikiData.Place p : ACTIVE) if (wiki || p.isDeath()) out.add(p);
        return out;
    }

    /** {@link #listed()} plus the rift and gateway waypoints of live events: the waypoint panel's rows, each one removable on its own. */
    public static List<WikiData.Place> listedWithEvents() {
        List<WikiData.Place> out = listed();
        if (Settings.MODULE_WIKI.get())
            out.addAll(EventWaypoints.places(
                    Settings.RIFT_WAYPOINTS.get(),
                    Settings.GATEWAY_WAYPOINTS.get(),
                    Settings.EVENT_MIN_TIER.get(),
                    System.currentTimeMillis()));
        return out;
    }

    /** Removes a waypoint of the panel: an event's is dismissed for the rest of the event, any other is deleted. */
    public static void removeListed(WikiData.Place p) {
        if (EventWaypoints.PLACE_KIND.equals(p.kind())) EventWaypoints.dismiss(p);
        else remove(p);
    }

    /** Removes every waypoint of the panel, the events' included. */
    public static void clearListed() {
        for (WikiData.Place p : listedWithEvents())
            if (EventWaypoints.PLACE_KIND.equals(p.kind())) EventWaypoints.dismiss(p);
        clear();
    }

    /** The death waypoint, or null. */
    public static WikiData.Place death() {
        load();
        for (WikiData.Place p : ACTIVE) if (p.isDeath()) return p;
        return null;
    }

    /** Sets the waypoint of a death at this spot (the earlier one goes) when the setting and the place allow it; returns whether one was made. */
    public static synchronized boolean setDeath(double x, double y, double z, String dimension) {
        DeathWaypoint.Decision d = DeathWaypoint.decide(
                Settings.DEATH_WAYPOINT.get(), MapModule.world(), MapModule.drawWorld(), dimension);
        if (!d.create()) return false;
        load();
        ARMED.clear();
        List<WikiData.Place> next = DeathWaypoint.replacing(ACTIVE, DeathWaypoint.at(x, y, z, d.world()));
        ACTIVE.clear();
        ACTIVE.addAll(next);
        save();
        return true;
    }

    public static boolean isActive(WikiData.Place p) {
        return indexOf(p) >= 0;
    }

    /** Adds the waypoint, or removes it when it is already set. */
    public static void toggle(WikiData.Place p) {
        load();
        int i = indexOf(p);
        if (i >= 0) ACTIVE.remove(i);
        else ACTIVE.add(p);
        save();
    }

    /** Hides a pinned waypoint (not drawn on the HUD, the minimap or the map; still listed and kept) or shows it again. */
    public static void setHidden(WikiData.Place p, boolean hidden) {
        load();
        int i = indexOf(p);
        if (i < 0) return;
        WikiData.Place now = WaypointFile.hidden(ACTIVE.get(i), hidden); // only a pinned waypoint can be hidden
        if (now.equals(ACTIVE.get(i))) return;
        ACTIVE.set(i, now);
        save();
    }

    /** Whether the waypoint is set and hidden. */
    public static boolean isHidden(WikiData.Place p) {
        load();
        int i = indexOf(p);
        return i >= 0 && ACTIVE.get(i).hidden();
    }

    public static final int MAX_NAME = WaypointFile.MAX_NAME;

    /**
     * Gives a pinned waypoint another name (trimmed, cut to {@value #MAX_NAME}); a blank name or the same one changes nothing. Returns the
     * waypoint as it is now (what the panel keeps pointing at), or null when none was renamed.
     */
    public static WikiData.Place rename(WikiData.Place p, String typed) {
        load();
        int i = indexOf(p);
        WikiData.Place renamed = i < 0 ? null : WaypointFile.renamed(ACTIVE.get(i), typed);
        if (renamed == null) return null;
        ACTIVE.set(i, renamed);
        save();
        return renamed;
    }

    /**
     * The pinned, drawn waypoint of a map world nearest to the screen point ({@code sx}, {@code sy}) within {@code reach} pixels, or null
     * ({@code toX} / {@code toZ} map a block coordinate's middle to the screen): what a right-click on a permanent waypoint opens its menu on.
     */
    public static WikiData.Place keptNear(
            String world,
            java.util.function.DoubleToLongFunction toX,
            java.util.function.DoubleToLongFunction toZ,
            int sx,
            int sy,
            int reach) {
        WikiData.Place best = null;
        long bestD = (long) reach * reach + 1;
        for (WikiData.Place p : activeIn(world)) {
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
    public static void setKeep(WikiData.Place p, boolean keep) {
        load();
        int i = indexOf(p);
        if (i >= 0) ACTIVE.set(i, ACTIVE.get(i).withKeep(keep));
        else ACTIVE.add(p.withKeep(keep));
        save();
    }

    /** Whether the waypoint is set and pinned. */
    public static boolean isKept(WikiData.Place p) {
        load();
        int i = indexOf(p);
        return i >= 0 && ACTIVE.get(i).keep();
    }

    public static void remove(WikiData.Place p) {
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

    private static int indexOf(WikiData.Place p) {
        load();
        for (int i = 0; i < ACTIVE.size(); i++) {
            WikiData.Place a = ACTIVE.get(i);
            if (a.name().equals(p.name()) && a.x() == p.x() && a.z() == p.z() && Objects.equals(a.world(), p.world()))
                return i;
        }
        return -1;
    }

    /** Distance from the player to a place (horizontal when its height isn't known), or -1 without a player. */
    public static double distance(WikiData.Place p) {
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
            for (WikiData.Place p : EventWaypoints.removeReached(px, py, pz, world, REACHED, now))
                Session.chat("Reached " + eventTitle(p.name()) + " §r— waypoint removed");
        }
        if (ACTIVE.isEmpty()) return;
        List<WikiData.Place> candidates = new ArrayList<>();
        for (WikiData.Place p : ACTIVE) if (wiki || p.isDeath()) candidates.add(p);
        List<WikiData.Place> reached =
                DeathWaypoint.removable(candidates, px, py, pz, world, REACHED, spectator, ARMED);
        if (reached.isEmpty()) return;
        for (WikiData.Place p : reached) {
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

    public static String coords(WikiData.Place p) {
        return p.x() + ", " + (p.y() == null ? "" : p.y() + ", ") + p.z();
    }

    public static void render(GuiGraphicsExtractor g, DeltaTracker dt) {
        Minecraft mc = Minecraft.getInstance();
        load();
        List<WikiData.Place> all = shown();
        if (all.isEmpty() || mc.player == null || mc.level == null || HudPos.hiddenByScreen(mc)) return;
        Camera cam = mc.gameRenderer.mainCamera();
        if (cam == null || !cam.isInitialized()) return;
        Matrix4f m = cam.getViewRotationProjectionMatrix(new Matrix4f());
        Vec3 cp = cam.position();
        int w = g.guiWidth(), h = g.guiHeight();
        String here = MapModule.drawWorld();
        for (WikiData.Place p : all) {
            if (!p.shownIn(here)) continue;
            double ty = p.y() == null ? cp.y : p.y() + 1.0;
            Vector4f v =
                    new Vector4f((float) (p.x() + 0.5 - cp.x), (float) (ty - cp.y), (float) (p.z() + 0.5 - cp.z), 1F);
            m.transform(v);
            float nx = v.w > 0.05F ? v.x / v.w : 0F, ny = v.w > 0.05F ? v.y / v.w : 0F;
            boolean off = v.w <= 0.05F || nx < -0.95F || nx > 0.95F || ny < -0.9F || ny > 0.9F;
            int sx, sy;
            if (!off) {
                sx = Math.round((nx + 1F) * 0.5F * w);
                sy = Math.round((1F - ny) * 0.5F * h);
            } else {
                // Off-screen: pin to the edge by the horizontal bearing from where you face (ahead = top, behind =
                // bottom, sides = left / right). The projection's direction flips when the place is behind the camera,
                // which put it in the sky while looking away and down.
                double yaw = Math.toRadians(mc.player.getYRot(dt.getGameTimeDeltaPartialTick(true)));
                double dx = p.x() + 0.5 - cp.x, dz = p.z() + 0.5 - cp.z;
                double fwd = dx * -Math.sin(yaw) + dz * Math.cos(yaw);
                double side =
                        dx * -Math.cos(yaw) + dz * -Math.sin(yaw); // to your right (at yaw 0 you face +Z, right is -X)
                double ang = Math.atan2(side, fwd);
                double ux = Math.sin(ang), uy = -Math.cos(ang);
                double hw = w / 2.0 - 40, hh = h / 2.0 - 30;
                double t = Math.min(
                        Math.abs(ux) > 1e-6 ? hw / Math.abs(ux) : Double.MAX_VALUE,
                        Math.abs(uy) > 1e-6 ? hh / Math.abs(uy) : Double.MAX_VALUE);
                sx = (int) Math.round(w / 2.0 + ux * t);
                sy = (int) Math.round(h / 2.0 + uy * t);
            }
            draw(g, mc.font, p, sx, sy, off);
        }
    }

    private static void draw(GuiGraphicsExtractor g, Font font, WikiData.Place p, int sx, int sy, boolean edge) {
        int rgb = p.argb();
        if (p.isDeath()) skull(g, sx, sy, 1F);
        else {
            diamond(g, sx, sy, 6, 0xFF000000);
            diamond(g, sx, sy, 5, rgb);
            diamond(g, sx, sy, 2, 0xFF000000 | (rgb & 0xFFFFFF) / 2 & 0x7F7F7F);
        }
        double d = distance(p);
        String name = p.name();
        String sub = coords(p) + "  §7" + (d >= 1000 ? String.format("%.1fk", d / 1000) : Math.round(d) + "") + "m";
        int nw = font.width(name), swd = font.width(sub);
        int bw = Math.max(nw, swd) + 6;
        int bx = Math.max(2, Math.min(g.guiWidth() - bw - 2, sx - bw / 2));
        int by = sy + 9;
        if (by + 21 > g.guiHeight()) by = sy - 9 - 21;
        g.fill(bx, by, bx + bw, by + 21, 0x90101318);
        g.fill(bx, by, bx + 1, by + 21, rgb);
        g.text(font, name, bx + (bw - nw) / 2, by + 2, rgb, true);
        g.text(font, sub, bx + (bw - swd) / 2, by + 11, Theme.TEXT, true);
        if (edge) g.fill(sx - 1, sy - 1, sx + 2, sy + 2, 0xFFFFFFFF); // off-screen: white core = "turn this way"
    }

    private static ItemStack skull;

    /** The death waypoint's marker: a skeleton skull (the game's own item picture) centred at (cx, cy), {@code scale} 1 = 16 px. */
    public static void skull(GuiGraphicsExtractor g, int cx, int cy, float scale) {
        if (skull == null) skull = new ItemStack(Items.SKELETON_SKULL);
        g.pose().pushMatrix();
        g.pose().translate(cx - 8 * scale, cy - 8 * scale);
        g.pose().scale(scale, scale);
        g.item(skull, 0, 0);
        g.pose().popMatrix();
    }

    /** A filled diamond of radius r centred at (cx, cy), drawn as horizontal spans. */
    private static void diamond(GuiGraphicsExtractor g, int cx, int cy, int r, int argb) {
        for (int dy = -r; dy <= r; dy++) {
            int half = r - Math.abs(dy);
            g.fill(cx - half, cy + dy, cx + half + 1, cy + dy + 1, argb);
        }
    }

    // ------------------------------------------------------------------ persistence

    private static File file() {
        File dir = Session.baseDir() != null ? Session.baseDir() : new File("drt-companion");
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

    private Waypoints() {}
}
