package com.drtheory.companion.feature.map.obs.routes;

import java.util.ArrayList;
import java.util.List;

/**
 * The routes the player drew on one map world (3.1.2): named lines of points, each shown or hidden. Saved as {@code routes.json}
 * ({@link RouteStore}); never part of a map pack. Every method is {@code synchronized}: the render thread edits and the saver thread
 * copies ({@link #snapshot}). Pure (no Minecraft types).
 */
public final class Routes {

    /** One point of a route: a block column. */
    public record Point(int x, int z) {}

    /** A route as the saver and the readers see it: immutable. */
    public record View(String name, boolean hidden, List<Point> points) {
        /** The length of the line in blocks (straight segments, x and z only). */
        public double length() {
            double len = 0;
            for (int i = 1; i < points.size(); i++) {
                Point a = points.get(i - 1), b = points.get(i);
                len += Math.hypot(b.x() - a.x(), b.z() - a.z());
            }
            return len;
        }
    }

    private final List<View> routes = new ArrayList<>();
    private int version;

    /** Bumped on every change: the saver and the map's caches compare it. */
    public synchronized int version() {
        return version;
    }

    public synchronized int size() {
        return routes.size();
    }

    /** The routes in the order they were made. */
    public synchronized List<View> all() {
        return List.copyOf(routes);
    }

    public synchronized View get(int i) {
        return routes.get(i);
    }

    /** Adds an empty route; a blank name becomes "Route N". Returns its index. */
    public synchronized int add(String name) {
        routes.add(new View(clean(name, "Route " + (routes.size() + 1)), false, List.of()));
        version++;
        return routes.size() - 1;
    }

    /** Adds a route read from a file (the points as they are). */
    public synchronized void addLoaded(String name, boolean hidden, List<Point> points) {
        routes.add(new View(clean(name, "Route " + (routes.size() + 1)), hidden, List.copyOf(points)));
        version++;
    }

    public synchronized void rename(int i, String name) {
        View v = routes.get(i);
        routes.set(i, new View(clean(name, v.name()), v.hidden(), v.points()));
        version++;
    }

    public synchronized void setHidden(int i, boolean hidden) {
        View v = routes.get(i);
        if (v.hidden() == hidden) return;
        routes.set(i, new View(v.name(), hidden, v.points()));
        version++;
    }

    public synchronized void delete(int i) {
        routes.remove(i);
        version++;
    }

    /** Appends a point to route {@code i}. */
    public synchronized void addPoint(int i, int x, int z) {
        View v = routes.get(i);
        List<Point> p = new ArrayList<>(v.points());
        p.add(new Point(x, z));
        routes.set(i, new View(v.name(), v.hidden(), List.copyOf(p)));
        version++;
    }

    /** Moves point {@code k} of route {@code i}. */
    public synchronized void movePoint(int i, int k, int x, int z) {
        View v = routes.get(i);
        if (k < 0 || k >= v.points().size() || v.points().get(k).equals(new Point(x, z))) return;
        List<Point> p = new ArrayList<>(v.points());
        p.set(k, new Point(x, z));
        routes.set(i, new View(v.name(), v.hidden(), List.copyOf(p)));
        version++;
    }

    /** Removes point {@code k} of route {@code i}. */
    public synchronized void removePoint(int i, int k) {
        View v = routes.get(i);
        if (k < 0 || k >= v.points().size()) return;
        List<Point> p = new ArrayList<>(v.points());
        p.remove(k);
        routes.set(i, new View(v.name(), v.hidden(), List.copyOf(p)));
        version++;
    }

    /** A copy for the saver thread. */
    public synchronized List<View> snapshot() {
        return List.copyOf(routes);
    }

    /** The trimmed name, or {@code fallback} when it is blank; at most {@value #MAX_NAME} characters. */
    public static String clean(String name, String fallback) {
        String n = name == null ? "" : name.strip();
        if (n.length() > MAX_NAME) n = n.substring(0, MAX_NAME).strip();
        return n.isEmpty() ? fallback : n;
    }

    public static final int MAX_NAME = 32;
}
