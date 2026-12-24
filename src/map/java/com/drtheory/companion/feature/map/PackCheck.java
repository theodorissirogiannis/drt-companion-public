package com.drtheory.companion.feature.map;

import com.drtheory.companion.core.domain.world.MapWorld;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * What a complete map pack holds, and the text of the notice that says it is not (pure). The pack of the project carries the surface of
 * every open world: {@code andalucia/surface/}, {@code avalon-city/surface/} and {@code weferi-island/surface/}, each with at least one
 * tile, and the dungeons and the conquest it has always carried ({@link #REQUIRED_INSTANCES}: the exporter writes every instance map the
 * owner scanned, and these are the ones in every pack since the Towers of the Crystalline Void), each with a tile in any layer. A guild
 * village is never exported, and an instance scanned later is not required. {@link #missing} lists the folders the map lacks (the pack's and the player's own tiles together); {@link #notice} words the warning, naming the pack's version.
 */
public final class PackCheck {

    /** The worlds whose surface folder a complete pack has. */
    public static final List<String> REQUIRED_WORLDS = List.of(MapWorld.ANDALUCIA, MapWorld.AVALON, MapWorld.WEFERI);
    /** The layer folder each required world must have tiles in. */
    public static final String REQUIRED_LAYER = "surface";

    /** The dungeon and conquest worlds a complete pack has, each with tiles in at least one layer. */
    public static final List<String> REQUIRED_INSTANCES = List.of(
            "dungeon-bandit-trove",
            "dungeon-conjurers-chapel",
            "dungeon-infernal-abyss",
            "dungeon-towers-of-the-crystalline-void",
            "dungeon-varenglade",
            "conquest-frostspire-peak");

    /**
     * The folders the pack lacks: {@code <world>/surface} for an open world, the world's name for an instance.
     *
     * @param hasSurface whether a world has surface tiles in it
     * @param hasTiles   whether a world has tiles in any layer
     */
    public static List<String> missing(Predicate<String> hasSurface, Predicate<String> hasTiles) {
        List<String> out = new ArrayList<>();
        for (String w : REQUIRED_WORLDS) if (!hasSurface.test(w)) out.add(w + "/" + REQUIRED_LAYER);
        for (String w : REQUIRED_INSTANCES) if (!hasTiles.test(w)) out.add(w);
        return out;
    }

    /** {@link #missing(Predicate, Predicate)} for a loaded pack. */
    public static List<String> missing(PackStore pack) {
        return missing(w -> !pack.tiles(w, REQUIRED_LAYER).isEmpty(), w -> {
            for (String layer : pack.layers(w)) if (!pack.tiles(w, layer).isEmpty()) return true;
            return false;
        });
    }

    /**
     * The folders the map lacks, whatever the source: the player's own live tiles ({@code <liveRoot>/<world>/<layer>/*.png}) count
     * as well as the pack's, so a player with no zip but a complete scanned map has nothing missing. The zip itself is never required.
     *
     * @param pack the loaded pack, or null when there is none
     */
    public static List<String> missing(Path liveRoot, PackStore pack) {
        return missing(
                w -> pack != null && !pack.tiles(w, REQUIRED_LAYER).isEmpty()
                        || hasPng(liveRoot.resolve(w).resolve(REQUIRED_LAYER)),
                w -> {
                    if (pack != null)
                        for (String layer : pack.layers(w))
                            if (!pack.tiles(w, layer).isEmpty()) return true;
                    return anyLayerHasPng(liveRoot.resolve(w));
                });
    }

    private static boolean anyLayerHasPng(Path world) {
        try (var dirs = Files.list(world)) {
            return dirs.anyMatch(d -> Files.isDirectory(d) && hasPng(d));
        } catch (IOException e) {
            return false;
        }
    }

    private static boolean hasPng(Path dir) {
        try (var files = Files.list(dir)) {
            return files.anyMatch(f -> f.getFileName().toString().endsWith(".png"));
        } catch (IOException e) {
            return false;
        }
    }

    /**
     * The one-line notice, or null when there is nothing to say: the map holds every required folder (from the pack or the player's
     * own tiles; no zip is needed for that).
     *
     * @param packLoaded  whether a pack is loaded
     * @param version     the loaded pack's version ({@code ""} for a pack of an older build)
     * @param missing     the folders the loaded pack lacks
     * @param lastVersion the version last imported before the pack went missing, or null when none was ever recorded
     */
    public static String notice(boolean packLoaded, String version, List<String> missing, String lastVersion) {
        if (missing.isEmpty()) return null;
        if (!packLoaded) {
            return "No map pack found and the map is incomplete, it lacks " + String.join(", ", areaNames(missing))
                    + ". Install the DRT Companion Map from Modrinth, or put drt-map-pack.zip in the config folder."
                    + (lastVersion == null ? "" : " (Last imported: " + label(lastVersion) + ".)");
        }
        return "Map pack " + label(version) + " is incomplete, it lacks " + String.join(", ", areaNames(missing))
                + ". Install the DRT Companion Map from Modrinth, or put a complete drt-map-pack.zip in the config folder.";
    }

    /** The missing folders by their display names ("Andalucia", "Bandit Trove"), one per area, never as folder ids. */
    public static List<String> areaNames(List<String> missing) {
        List<String> out = new ArrayList<>();
        for (String m : missing) {
            String name = MapWorld.label(
                    m.endsWith("/" + REQUIRED_LAYER) ? m.substring(0, m.length() - REQUIRED_LAYER.length() - 1) : m);
            if (!out.contains(name)) out.add(name);
        }
        return out;
    }

    /** The short line of the map screen's banner (what is missing and what to do), or null when there is nothing to say. */
    public static String banner(boolean packLoaded, String version, List<String> missing) {
        if (missing.isEmpty()) return null;
        int n = areaNames(missing).size();
        String areas = n + (n == 1 ? " area" : " areas");
        if (!packLoaded)
            return "Map incomplete: " + areas
                    + " missing. Install the DRT Companion Map from Modrinth, or put drt-map-pack.zip in the config folder.";
        return "Map pack " + label(version) + " is incomplete: " + areas
                + " missing. Install the DRT Companion Map from Modrinth.";
    }

    /** The hover text of the banner: the missing areas by display name. */
    public static String bannerTip(List<String> missing) {
        return "Missing: " + String.join(", ", areaNames(missing));
    }

    /** "version 1.2", or "version unknown" for a pack made before packs carried one. */
    public static String label(String version) {
        return "version " + (version == null || version.isEmpty() ? "unknown" : version);
    }

    private PackCheck() {}
}
