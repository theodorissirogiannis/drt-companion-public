package com.drtheory.companion.feature.hud.nameplates;

import com.drtheory.companion.api.v0.ServiceRef;
import com.drtheory.companion.core.domain.party.PartyDirection;
import com.drtheory.companion.core.domain.party.PartyTriangulation;
import com.drtheory.companion.core.domain.world.NamedPlace;
import com.drtheory.companion.platform.hudtext.parse.DrPanels;
import com.drtheory.companion.platform.map.PlaceNames;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import org.jspecify.annotations.Nullable;

/**
 * What the party frame says about where a member is: the direction its arrow turns to and the place line under its name. A member
 * whose player entity is loaded is placed exactly (and a near one, with no distance, at the viewer's spot), at most once a second;
 * a far one is located from DR's distance and arrow glyph over looks from several places or a turn on the spot
 * ({@link PartyTriangulation}; teleports inside the world keep the looks) and shows nothing until they settle on one point, then
 * changes its name at most every {@link PlaceHold#HOLD_MS}. The place line
 * comes from the map module's {@link PlaceNames} service (nothing is drawn while it is absent).
 */
public final class PartyPlace {

    /** How long an exactly placed member's place line stands before it is worked out again, in milliseconds. */
    static final long REFRESH_MS = 1000;

    /** The line the Move HUD preview shows. */
    public static final String PREVIEW_LINE = "Dreadwood Swamp · Blayshan's Tree";

    private static @Nullable ServiceRef<PlaceNames> names;

    /** What is kept for one member: the samples, the shown name and when an exact one was last worked out. */
    private static final class State {
        final PartyTriangulation tri = new PartyTriangulation(ORDER);
        final PlaceHold hold = new PlaceHold();
        long exactAt = Long.MIN_VALUE;
        String dimension = "";
    }

    private static final PartyTriangulation.Order ORDER = new PartyTriangulation.Order();

    private static final Map<String, State> STATES = new HashMap<>();

    private PartyPlace() {}

    /** Where the place names come from; the HUD module hands it over at registration. */
    public static void bind(ServiceRef<PlaceNames> ref) {
        names = ref;
    }

    /** On disconnect: forgets the lines. */
    public static void reset() {
        STATES.clear();
        ORDER.reset();
    }

    /** The line for the names: "Region · Place", the region alone when there is no place (or it is the region's own name), else null. */
    static @Nullable String pick(@Nullable NamedPlace n) {
        if (n == null) return null;
        String r = n.region(), p = n.place();
        if (r == null || r.isBlank()) return p == null || p.isBlank() ? null : p;
        if (p == null || p.isBlank() || p.equalsIgnoreCase(r)) return r;
        return r + " · " + p;
    }

    /** The member's player entity when it is loaded in the viewer's world, else null. */
    private static @Nullable AbstractClientPlayer loaded(Minecraft mc, String name) {
        if (mc.level == null || name.isEmpty()) return null;
        for (AbstractClientPlayer p : mc.level.players())
            if (p != mc.player && p.getName().getString().equalsIgnoreCase(name)) return p;
        return null;
    }

    private static double cameraYaw(Minecraft mc) {
        Camera cam = mc.gameRenderer.mainCamera();
        return cam != null && cam.isInitialized() ? cam.yRot() : mc.player.getYRot();
    }

    /**
     * Degrees clockwise from straight ahead to the member, or NaN when there is no direction to show: the entity's exact bearing while it
     * is loaded, else DR's arrow glyph.
     */
    public static double angle(Minecraft mc, DrPanels.Member m) {
        if (mc.player == null) return Double.NaN;
        AbstractClientPlayer e = loaded(mc, m.name);
        if (e != null)
            return PartyDirection.relative(
                    PartyDirection.yawTo(mc.player.getX(), mc.player.getZ(), e.getX(), e.getZ()), cameraYaw(mc));
        return PartyDirection.glyphAngle(m.arrow);
    }

    /** "In Bandit Lives Matter" when DR says the member is inside an instance (it gives no distance or arrow there), else null. */
    static @Nullable String instanceLine(DrPanels.Member m) {
        return m.instance.isEmpty() ? null : m.instance;
    }

    /** The member's place line, or null (another world, no map data, no names service, a far member not yet triangulated). */
    public static @Nullable String line(Minecraft mc, DrPanels.Member m, long now) {
        String inside = instanceLine(m);
        if (inside != null) { // DR's own words: a dungeon has no spot on the map
            STATES.remove(m.name);
            return inside;
        }
        PlaceNames service = names == null ? null : names.find();
        if (service == null || mc.player == null || mc.level == null) return null;
        AbstractClientPlayer e = loaded(mc, m.name);
        if (!PartyDirection.sameWorld(e != null, m.distance, m.fraction() >= 0)) {
            STATES.remove(m.name);
            return null;
        }
        State st = STATES.computeIfAbsent(m.name, k -> new State());
        double meX = mc.player.getX(), meZ = mc.player.getZ();
        String dimension = mc.level.dimension().identifier().toString();
        if (!dimension.equals(st.dimension)) { // another dimension: the looks measured there say nothing here
            st.tri.clear();
            st.dimension = dimension;
        }
        if (e != null || m.distance < 0) { // exact: its entity, or no distance (it is at the viewer's spot)
            if (now - st.exactAt >= REFRESH_MS || now < st.exactAt) {
                st.exactAt = now;
                st.tri.clear();
                double[] at = e != null ? new double[] {e.getX(), e.getZ()} : new double[] {meX, meZ};
                return st.hold.exact(now, pick(service.at(at[0], at[1])));
            }
            return st.hold.shown();
        }
        st.exactAt = Long.MIN_VALUE;
        if (st.tri.add(new PartyTriangulation.Sample(meX, meZ, cameraYaw(mc), m.arrow, m.distance, now)))
            st.hold.clear(); // the member (or the viewer) jumped: the old place goes at once
        if (!st.hold.due(now)) return st.hold.shown();
        PartyTriangulation.Estimate est = st.tri.estimate();
        return st.hold.update(now, est == null ? null : pick(service.at(est.x(), est.z())));
    }
}
