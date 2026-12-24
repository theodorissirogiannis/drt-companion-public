package com.drtheory.companion.feature.map;

import java.nio.file.Path;
import java.util.regex.Pattern;

/**
 * Identity of one map tile: world id (e.g. "andalucia"), layer (e.g. "surface"), and tile coordinates (rx, rz) where
 * rx = floor(blockX / 512). World and layer are path segments, so only [a-z0-9_+-] is accepted (no traversal).
 */
public record TileKey(String world, String layer, int rx, int rz) {

    private static final Pattern SEGMENT = Pattern.compile("[a-z0-9_+-]{1,40}"),
            WORLD = Pattern.compile("[a-z0-9_+-]{1,80}"); // a dungeon / conquest key is "dungeon-" + a name

    public TileKey {
        if (world == null || !WORLD.matcher(world).matches())
            throw new IllegalArgumentException("bad world id: " + world);
        if (layer == null || !SEGMENT.matcher(layer).matches())
            throw new IllegalArgumentException("bad layer: " + layer);
    }

    /** {@code <root>/<world>/<layer>/r.<rx>.<rz>.png} */
    public Path file(Path root) {
        return root.resolve(world).resolve(layer).resolve("r." + rx + "." + rz + ".png");
    }

    /** Unique texture-name fragment (lower-case, digits, - _ . / only; the '+' of band layers becomes 'p'). */
    public String textureName() {
        return world + "/" + layer.replace('+', 'p') + "/r." + rx + "." + rz;
    }
}
