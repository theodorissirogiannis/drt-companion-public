package com.drtheory.companion.feature.map.vaultkeys;

import com.drtheory.companion.core.io.Jsonl;
import com.drtheory.companion.feature.map.obs.chests.api.Chest;
import com.drtheory.companion.feature.map.obs.spawns.api.SpawnArea;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** The vault-key files of a world: {@code vault_keys.jsonl} (raw rows) and {@code vault_keys.json} (the summary), and the inputs the statistics take from the other observation files. */
public final class VaultKeyFiles {

    public static final String ROWS = "vault_keys.jsonl", SUMMARY = "vault_keys.json";

    public record Rows(List<VaultKeyRows.Kill> kills, List<VaultKeyRows.Key> keys) {}

    /** The rows of a jsonl file (a missing or damaged file, or line, gives fewer rows; duplicates are left for {@link VaultKeyStats} to drop). */
    public static Rows read(File f) {
        List<VaultKeyRows.Kill> kills = new ArrayList<>();
        List<VaultKeyRows.Key> keys = new ArrayList<>();
        Jsonl.each(f.toPath(), line -> {
            VaultKeyRows.Kill k = VaultKeyRows.parseKill(line);
            if (k != null) {
                kills.add(k);
                return;
            }
            VaultKeyRows.Key key = VaultKeyRows.parseKey(line);
            if (key != null) keys.add(key);
        });
        return new Rows(kills, keys);
    }

    /** The vault blocks of a chest set as {@code {x, y, z}}. */
    public static List<int[]> vaults(Iterable<Chest> chests) {
        List<int[]> l = new ArrayList<>();
        for (Chest c : chests)
            if (!c.plain) l.add(new int[] {c.x, c.y, c.z}); // an ordinary trial spawner is no DR vault
        return l;
    }

    /** The areas of a spawn set as the statistics' inputs (the UUID lists are copied). */
    public static List<VaultKeyStats.Area> areas(Iterable<SpawnArea> areas) {
        List<VaultKeyStats.Area> l = new ArrayList<>();
        for (SpawnArea a : areas)
            l.add(new VaultKeyStats.Area(a.centerX(), a.centerY(), a.centerZ(), new ArrayList<>(a.uuids())));
        return l;
    }

    private VaultKeyFiles() {}
}
