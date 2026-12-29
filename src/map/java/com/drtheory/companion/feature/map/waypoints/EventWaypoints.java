package com.drtheory.companion.feature.map.waypoints;

import com.drtheory.companion.core.domain.TextHover;
import com.drtheory.companion.core.domain.world.WorldCatalog;
import com.drtheory.companion.core.text.Strip;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * Waypoints for DR's rift and gateway broadcasts. "A level 17 Lesser Rift Tear near Cyrene Plains is active for 27m." carries, on the
 * underlined place name, a {@code show_text} hover with the exact spot ("-936, 72, 736"); a line without that hover is skipped. One
 * waypoint per event (kind and spot): a repeated broadcast updates it. It is gone when the player reaches it, when the "has closed" line
 * comes or when its time is up. Never saved: it lives as long as the event. The parse and the state rules are pure ({@link #parse},
 * {@link #apply}); the live list is the holder at the bottom.
 */
final class EventWaypoints {

    /** Rift tears and infernal gateways. */
    public enum Kind {
        RIFT("Rift Tear", 0xA78BFA),
        GATEWAY("Infernal Gateway", 0xEF4444);

        final String title;
        final int rgb;

        Kind(String title, int rgb) {
            this.title = title;
            this.rgb = rgb;
        }
    }

    /** The marker kind of the waypoints this class makes. */
    public static final String PLACE_KIND = "event";

    /** How long an event is assumed to last when its broadcast gives no time ("has appeared"): the longest one seen is 30 minutes. */
    public static final long DEFAULT_MS = 30 * 60_000L;

    /** What a broadcast said. {@code seconds} is -1 when it names no time. */
    public record Reading(
            Kind kind, String size, int level, String place, int x, int y, int z, long seconds, boolean closed) {}

    /** One live event. */
    public record Event(
            Kind kind, String size, int level, String place, int x, int y, int z, String world, long endsAt) {
        String key() {
            return kind + "|" + x + "|" + y + "|" + z;
        }

        /** The size as a tier, 1 to 5 ({@link #tier}). */
        int tier() {
            return EventWaypoints.tier(size);
        }

        /** The waypoint for it: "Lesser Rift Tear Lv 17 · 26:30" (the time left at {@code now}). */
        public WorldCatalog.Place place(long now) {
            long left = Math.max(0, (endsAt - now + 999L) / 1000L);
            String label = size + " " + kind.title + " Lv " + level + " · " + left / 60 + ":"
                    + String.format(Locale.ROOT, "%02d", left % 60);
            return new WorldCatalog.Place(label, 0, x, y, z, world, kind.rgb, PLACE_KIND);
        }
    }

    private static final String SIZE = "(Lesser|Greater|Grand|Exceptional|Exquisite)";
    private static final String WHAT = "(Rift Tear|Infernal Gateway)";
    private static final Pattern ACTIVE = Pattern.compile(
            "A level (\\d+) " + SIZE + " " + WHAT + " near (.+?) is active for ((?:\\d+\\s*[ms]\\s*)+)\\.");
    private static final Pattern APPEARED =
            Pattern.compile("A level (\\d+) " + SIZE + " " + WHAT + " has appeared near (.+?)\\.");
    private static final Pattern CLOSED =
            Pattern.compile("The level (\\d+) " + SIZE + " " + WHAT + " near (.+?) has closed\\.");
    private static final Pattern COORDS = Pattern.compile("^\\s*(-?\\d+)\\s*,\\s*(-?\\d+)\\s*,\\s*(-?\\d+)\\s*$");
    private static final Pattern TIME_PART = Pattern.compile("(\\d+)\\s*([ms])");

    /**
     * What a chat line says about an event, or empty for any other line and for an event line without a hover that holds the place's
     * coordinates.
     *
     * @param clean the line without colour codes
     * @param hovers the line's show_text hovers
     */
    public static Optional<Reading> parse(String clean, List<TextHover> hovers) {
        if (clean == null) return Optional.empty();
        String line = clean.trim();
        Matcher m = ACTIVE.matcher(line);
        boolean closed = false;
        long seconds = -1;
        if (m.matches()) seconds = seconds(m.group(5));
        else if ((m = APPEARED.matcher(line)).matches()) seconds = -1;
        else if ((m = CLOSED.matcher(line)).matches()) closed = true;
        else return Optional.empty();
        String place = m.group(4);
        int[] c = coordinates(hovers, place);
        if (c == null) return Optional.empty();
        Kind kind = "Rift Tear".equals(m.group(3)) ? Kind.RIFT : Kind.GATEWAY;
        return Optional.of(
                new Reading(kind, m.group(2), Integer.parseInt(m.group(1)), place, c[0], c[1], c[2], seconds, closed));
    }

    /** The coordinates of the hover on the place name (else of any hover that holds three numbers), or null. */
    private static int @Nullable [] coordinates(List<TextHover> hovers, String place) {
        int[] any = null;
        for (TextHover h : hovers) {
            Matcher c = COORDS.matcher(Strip.strip(h.value()));
            if (!c.matches()) continue;
            int[] v = {Integer.parseInt(c.group(1)), Integer.parseInt(c.group(2)), Integer.parseInt(c.group(3))};
            if (Strip.strip(h.on()).trim().equals(place.trim())) return v;
            if (any == null) any = v;
        }
        return any;
    }

    /** The tier of a size: Lesser 1, Greater 2, Grand 3, Exceptional 4, Exquisite 5 (0 for a size DR may add later: it always shows). */
    public static int tier(String size) {
        return switch (size) {
            case "Lesser" -> 1;
            case "Greater" -> 2;
            case "Grand" -> 3;
            case "Exceptional" -> 4;
            case "Exquisite" -> 5;
            default -> 0;
        };
    }

    /** "18m 41s" in seconds. */
    static long seconds(String parts) {
        long total = 0;
        Matcher m = TIME_PART.matcher(parts);
        while (m.find()) total += Long.parseLong(m.group(1)) * ("m".equals(m.group(2)) ? 60 : 1);
        return total;
    }

    /**
     * Applies a reading to the live events, in {@code world} at {@code now}: a broadcast adds or updates its event, "has closed" removes
     * it, and events past their time go. A map in order of arrival.
     */
    public static void apply(Map<String, Event> live, Reading r, @Nullable String world, long now) {
        apply(live, new HashMap<>(), r, world, now);
    }

    /**
     * {@link #apply(Map, Reading, String, long)} that also keeps {@code dismissed} (event key to the time the dismissal lapses): an event
     * the player removed or reached is not made again by a repeat broadcast; "has closed" forgets the dismissal.
     */
    static void apply(
            Map<String, Event> live, Map<String, Long> dismissed, Reading r, @Nullable String world, long now) {
        live.values().removeIf(e -> e.endsAt() <= now);
        dismissed.values().removeIf(until -> until <= now);
        Event probe = new Event(r.kind(), r.size(), r.level(), r.place(), r.x(), r.y(), r.z(), world, 0);
        if (r.closed()) {
            live.remove(probe.key());
            dismissed.remove(probe.key());
            return;
        }
        if (dismissed.containsKey(probe.key())) return;
        long ends = now + (r.seconds() >= 0 ? r.seconds() * 1000L : DEFAULT_MS);
        Event old = live.get(probe.key());
        // "has appeared" names no time: it never shortens or lengthens an event whose time a broadcast already gave
        if (old != null && r.seconds() < 0) ends = old.endsAt();
        live.put(probe.key(), new Event(r.kind(), r.size(), r.level(), r.place(), r.x(), r.y(), r.z(), world, ends));
    }

    // ---- the live list (main thread)

    private static final Map<String, Event> LIVE = new LinkedHashMap<>();
    /** Events the player removed or reached, until their time is up (a repeat broadcast of the same event does not bring them back). */
    private static final Map<String, Long> DISMISSED = new HashMap<>();

    /** One chat line; {@code rifts} / {@code gateways} are the settings. Returns whether it was an event line that changed the list. */
    public static boolean onChat(
            String clean, List<TextHover> hovers, boolean rifts, boolean gateways, @Nullable String world, long now) {
        Optional<Reading> r = parse(clean, hovers);
        if (r.isEmpty()) return false;
        boolean on = r.get().kind() == Kind.RIFT ? rifts : gateways;
        if (!on || world == null) return false;
        apply(LIVE, DISMISSED, r.get(), world, now);
        return true;
    }

    /** {@link #places(boolean, boolean, int, long)} with no minimum tier. */
    public static List<WorldCatalog.Place> places(boolean rifts, boolean gateways, long now) {
        return places(rifts, gateways, 1, now);
    }

    /**
     * The waypoints to draw now (events past their time are dropped first); only the kinds that are switched on and the events of
     * {@code minTier} or higher (the Map setting; the live list keeps the smaller ones, so lowering it brings them back).
     */
    public static List<WorldCatalog.Place> places(boolean rifts, boolean gateways, int minTier, long now) {
        LIVE.values().removeIf(e -> e.endsAt() <= now);
        List<WorldCatalog.Place> out = new ArrayList<>();
        for (Event e : LIVE.values())
            if ((e.kind() == Kind.RIFT ? rifts : gateways) && e.tier() >= minTier) out.add(e.place(now));
        return out;
    }

    /** Removes the events the player has reached (within {@code reach} blocks, in the event's world) and returns their waypoints. */
    public static List<WorldCatalog.Place> removeReached(
            double px, double py, double pz, @Nullable String world, double reach, long now) {
        List<WorldCatalog.Place> out = new ArrayList<>();
        LIVE.values().removeIf(e -> {
            WorldCatalog.Place p = e.place(now);
            if (!p.shownIn(world) || DeathWaypoint.distance(px, py, pz, p) > reach) return false;
            out.add(p);
            DISMISSED.put(e.key(), e.endsAt());
            return true;
        });
        return out;
    }

    /** Removes the event that {@code place} (one of {@link #places}) shows, and keeps repeat broadcasts of it from bringing it back. */
    public static void dismiss(WorldCatalog.Place place) {
        LIVE.values().removeIf(e -> {
            if (e.x() != place.x()
                    || !Objects.equals(e.y(), place.y())
                    || e.z() != place.z()
                    || e.kind().rgb != (place.rgb() & 0xFFFFFF)) return false;
            DISMISSED.put(e.key(), e.endsAt());
            return true;
        });
    }

    /** On disconnect. */
    public static void reset() {
        LIVE.clear();
        DISMISSED.clear();
    }

    private EventWaypoints() {}
}
