package com.drtheory.companion.feature.map.view;

import com.drtheory.companion.core.domain.world.MapView;
import com.drtheory.companion.core.domain.world.MapWorld;
import com.drtheory.companion.feature.map.MapModule;
import com.drtheory.companion.feature.map.TileCoords;
import com.drtheory.companion.feature.map.TileStore;
import com.drtheory.companion.feature.map.model.MapNav;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;

/** The game side of {@link MapNav}: the player, the live tile store and where a world's view starts. */
final class MapNavEnv implements MapNav.Env {

    /** What the screen does with the box and with a change. */
    interface Screen {
        void fit(double minX, double minZ, double maxX, double maxZ);

        void changed();
    }

    private final Screen screen;

    MapNavEnv(Screen screen) {
        this.screen = screen;
    }

    @Override
    public String playerWorld() {
        return MapModule.drawWorld();
    }

    @Override
    public boolean underground() {
        return MapModule.underground();
    }

    @Override
    public int playerBand() {
        return MapModule.playerBand();
    }

    @Override
    public double[] playerPos() {
        Minecraft mc = Minecraft.getInstance();
        return mc == null || mc.player == null
                ? null
                : new double[] {mc.player.getX(), mc.player.getY(), mc.player.getZ()};
    }

    @Override
    public List<String> layersOf(String world) {
        return MapRenderer.layersOf(MapModule.live(), world);
    }

    @Override
    public MapView newView(String w) {
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.player != null && w.equals(MapModule.drawWorld()))
            return new MapView(mc.player.getX(), mc.player.getZ());
        if (MapWorld.AVALON.equals(w)) return new MapView(-1100, -3400);
        if (MapWorld.isInstance(w)) return dungeonView(w);
        return new MapView(0, 0);
    }

    /** A dungeon seen from afar: centred on the middle of its stored tiles (any layer), zoomed in to the walls. */
    private static MapView dungeonView(String w) {
        TileStore store = MapModule.live();
        if (store != null) {
            for (String l : store.layers(w)) {
                Set<Long> t = store.tilesOnDisk(w, l);
                if (t.isEmpty()) continue;
                double x = 0, z = 0;
                for (long c : t) {
                    x += TileCoords.chunkX(c) + 0.5;
                    z += TileCoords.chunkZ(c) + 0.5;
                }
                return new MapView(x / t.size() * TileCoords.TILE, z / t.size() * TileCoords.TILE);
            }
        }
        return new MapView(0, 0);
    }

    @Override
    public void fit(double minX, double minZ, double maxX, double maxZ) {
        screen.fit(minX, minZ, maxX, maxZ);
    }

    @Override
    public void changed() {
        screen.changed();
    }
}
