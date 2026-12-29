package com.drtheory.companion.feature.map;

import com.drtheory.companion.core.domain.world.MapWorld;
import com.drtheory.companion.core.io.AtomicFiles;
import com.drtheory.companion.feature.map.obs.api.PackLayer;
import com.drtheory.companion.feature.map.packs.api.MapPack;
import com.drtheory.companion.feature.map.packs.api.MapPacks;
import com.drtheory.companion.platform.session.Session;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The dungeon, conquest and guild village maps that exist: every {@code dungeon-*} / {@code conquest-*} / {@code village-*} folder under {@code map/live}, {@code map/observations} or the map pack. The world
 * pickers (map screen, export) take their list from here instead of a hard-coded pair. The dungeon's real name ("Mayel's Lair"; a village's guild name) is kept in
 * {@code map/observations/<key>/name.txt} so menus show it; without that file the key is shown in words ({@link MapWorld#label}).
 */
public final class DungeonWorlds {

    private static final Map<String, String> NAMES = new ConcurrentHashMap<>();
    private static final TreeSet<String> SEEN = new TreeSet<>();

    /** The dungeon keys found under the given folders (either may be null / missing), plus {@code extra}, sorted. */
    public static List<String> scan(Path liveRoot, Path obsRoot, Collection<String> extra) {
        TreeSet<String> out = new TreeSet<>();
        for (Path root : new Path[] {liveRoot, obsRoot}) {
            if (root == null || !Files.isDirectory(root)) continue;
            try (DirectoryStream<Path> ds = Files.newDirectoryStream(
                    root,
                    "{" + MapWorld.DUNGEON_PREFIX + "*," + MapWorld.CONQUEST_PREFIX + "*," + MapWorld.VILLAGE_PREFIX
                            + "*}")) {
                for (Path p : ds)
                    if (Files.isDirectory(p)) out.add(p.getFileName().toString());
            } catch (IOException ignored) {
                // an unreadable folder lists nothing
            }
        }
        if (extra != null) for (String w : extra) if (MapWorld.isInstance(w)) out.add(w);
        return new ArrayList<>(out);
    }

    /** Every world the map can show: Weferi Island, Andalucia, Avalon City, then each dungeon seen (live folders, pack, or entered this session). */
    public static synchronized List<String> worlds() {
        Path base = Session.baseDir().toPath().resolve("map");
        MapPack pack = MapPacks.pack();
        Set<String> packWorlds = new HashSet<>();
        if (pack != null) {
            packWorlds.addAll(pack.worlds());
            packWorlds.addAll(pack.observationWorlds());
        }
        SEEN.addAll(scan(base.resolve("live"), base.resolve("observations"), packWorlds));
        List<String> out = new ArrayList<>(List.of(MapWorld.WEFERI, MapWorld.ANDALUCIA, MapWorld.AVALON));
        out.addAll(SEEN);
        return out;
    }

    /** The dungeon, conquest and village keys (the instance maps). */
    public static List<String> dungeons() {
        List<String> w = worlds();
        return new ArrayList<>(w.subList(3, w.size()));
    }

    /** The worlds a map pack may hold: {@link #worlds()} without the guild villages ({@link MapWorld#isExportable}). */
    public static List<String> exportable() {
        return worlds().stream().filter(MapWorld::isExportable).toList();
    }

    /** A dungeon, conquest or village was entered: its map exists from now on (before any tile is written). */
    public static synchronized void seen(String key, String name) {
        if (!MapWorld.isInstance(key)) return;
        SEEN.add(key);
        if (name == null || name.isBlank() || name.equals(NAMES.get(key))) return;
        NAMES.put(key, name);
        AtomicFiles.tryWrite(new File(Session.baseDir(), "map/observations/" + key + "/name.txt"), name + "\n");
    }

    private static final Set<String> NO_NAME = ConcurrentHashMap.newKeySet();
    private static long noNameGen = -1;

    /** Readable name: the saved one (this install's {@code name.txt}, else the pack's), else {@link MapWorld#label}. */
    public static String label(String world) {
        if (!MapWorld.isInstance(world)) return MapWorld.label(world);
        String n = NAMES.get(world);
        if (n == null) n = readName(world);
        return n.isEmpty() ? MapWorld.label(world) : n.replaceFirst("^(?i)the\\s+", "");
    }

    private static String readName(String world) {
        long gen = PackLayer.generation();
        if (gen != noNameGen) {
            NO_NAME.clear();
            noNameGen = gen;
        } // a new pack may carry the name
        if (NO_NAME.contains(world)) return "";
        String n = "";
        try {
            File f = new File(Session.baseDir(), "map/observations/" + world + "/name.txt");
            if (f.isFile())
                n = Files.readString(f.toPath(), StandardCharsets.UTF_8).trim();
            else {
                MapPack pack = MapPacks.pack();
                String t = pack == null ? null : pack.observation(world, "name.txt");
                if (t != null) n = t.trim();
            }
        } catch (IOException | RuntimeException ignored) {
            // no name
        }
        if (n.isEmpty()) NO_NAME.add(world);
        else NAMES.put(world, n);
        return n;
    }

    private DungeonWorlds() {}
}
