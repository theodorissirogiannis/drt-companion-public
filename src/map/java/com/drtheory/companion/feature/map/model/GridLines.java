package com.drtheory.companion.feature.map.model;

import com.drtheory.companion.core.domain.world.MapView;
import com.drtheory.companion.feature.map.TileCoords;
import java.util.ArrayList;
import java.util.List;

/** Screen positions of the map's chunk and tile borders: tile borders from 1/4 px per block, chunk borders from 2 px per block. */
public record GridLines(List<Integer> chunkX, List<Integer> chunkY, List<Integer> tileX, List<Integer> tileY) {

    public static GridLines of(MapView view, MapFrame f) {
        double z = view.zoom(), vcx = f.vcx(), vcz = f.vcz();
        int bx0 = (int) Math.floor(view.worldX(f.vx(), vcx)), bx1 = (int) Math.ceil(view.worldX(f.vx() + f.vw(), vcx));
        int bz0 = (int) Math.floor(view.worldZ(f.vy(), vcz)), bz1 = (int) Math.ceil(view.worldZ(f.vy() + f.vh(), vcz));
        List<Integer> cx = new ArrayList<>(), cy = new ArrayList<>(), tx = new ArrayList<>(), ty = new ArrayList<>();
        if (z >= 2) {
            for (int c = Math.floorDiv(bx0, 16); c <= Math.floorDiv(bx1, 16); c++) {
                if (c * 16 % TileCoords.TILE == 0) continue;
                cx.add((int) Math.round(view.screenX(c * 16, vcx)));
            }
            for (int c = Math.floorDiv(bz0, 16); c <= Math.floorDiv(bz1, 16); c++) {
                if (c * 16 % TileCoords.TILE == 0) continue;
                cy.add((int) Math.round(view.screenZ(c * 16, vcz)));
            }
        }
        if (z >= 0.25) {
            for (int t = TileCoords.tile(bx0); t <= TileCoords.tile(bx1); t++)
                tx.add((int) Math.round(view.screenX(TileCoords.tileOrigin(t), vcx)));
            for (int t = TileCoords.tile(bz0); t <= TileCoords.tile(bz1); t++)
                ty.add((int) Math.round(view.screenZ(TileCoords.tileOrigin(t), vcz)));
        }
        return new GridLines(cx, cy, tx, ty);
    }
}
