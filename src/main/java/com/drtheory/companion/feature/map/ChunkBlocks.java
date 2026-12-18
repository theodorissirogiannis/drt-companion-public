package com.drtheory.companion.feature.map;

import java.util.Arrays;
import net.minecraft.world.level.block.state.BlockState;

/**
 * What the map's close zoom needs of one scanned chunk, per column (index {@code lz * 16 + lx}): the surface block state
 * (null = nothing to draw as a sprite: no data, water, or a block whose texture is unknown, so the tile pixel shows),
 * its surface height, the colour multiplier to draw its top sprite with (opaque ARGB: the game's biome tint times the
 * hillshade, capped at 1.0 because a vertex colour can't brighten) and {@code lift}, how much white to lay over the
 * sprite for columns the hillshade brightens (0..255 alpha). The tile stores colours only, so this is where block ids
 * live. Written by {@link ChunkScanner}, read by the map screen; main thread only.
 */
public final class ChunkBlocks {

    final BlockState[] state = new BlockState[256];
    /** {@link #y} value of a column nothing was seen in. */
    public static final short NO_HEIGHT = Short.MIN_VALUE;

    public final short[] y = new short[256];
    public final int[] multiplier = new int[256];
    public final byte[] lift = new byte[256];

    public ChunkBlocks() {
        Arrays.fill(y, NO_HEIGHT);
    }

    /**
     * Records a land column. {@code light} is {@link MapPalette#lightFactor}; {@code tintRgb} the biome tint (0xFFFFFF
     * = none). Factors above 1 become a white overlay of about {@code (light - 1)}.
     */
    public void setLand(int i, BlockState st, int height, int tintRgb, double light) {
        state[i] = st;
        y[i] = (short) height;
        double f = Math.min(1.0, light);
        int r = (int) Math.round(((tintRgb >> 16) & 0xFF) * f),
                g = (int) Math.round(((tintRgb >> 8) & 0xFF) * f),
                b = (int) Math.round((tintRgb & 0xFF) * f);
        multiplier[i] = 0xFF000000 | (r << 16) | (g << 8) | b;
        lift[i] = (byte) Math.round(Math.max(0, Math.min(1.0, light - 1.0)) * 255);
    }

    /** A column with no sprite to draw (water, unknown): the height is still kept for the cursor readout. */
    public void setOther(int i, int height) {
        state[i] = null;
        y[i] = (short) height;
    }

    public BlockState[] state() {
        return state;
    }
}
