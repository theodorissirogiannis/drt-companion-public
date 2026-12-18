package com.drtheory.companion.feature.map;

import com.drtheory.companion.core.io.Failures;
import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Per-BlockState top-face lookup for the map. For a state it finds the model's UP quad (BlockStateModelSet ->
 * BlockStateModel.collectParts -> BlockStateModelPart.getQuads(Direction.UP)), keeps that quad's sprite and tint index
 * (falling back to the model's particle sprite, then to the block's MapColor when the model is missing), and averages
 * the sprite's texture once ({@link TextureColor#average}). Tinted faces (grass, leaves, water ...) are multiplied by the
 * game's own tint ({@code BlockColors} tint source, biome-aware) per column.
 * <p>
 * Pixel access: the stitched atlas lives on the GPU and {@code SpriteContents}' CPU image is private, so the averaging
 * reads the sprite's PNG from the ResourceManager ({@code <ns>:textures/<sprite name>.png} via
 * {@code SpriteContents.name()}) with {@code NativeImage.read} — once per sprite, a few KB, resource-pack aware.
 * Animated strips (water) are averaged over all frames. The cache is dropped when the model set object changes (a
 * resource reload builds a new one). {@link #topSprite} is the per-state lookup the map's close zoom draws sprites from.
 * Main thread only.
 */
public final class BlockTextures {

    /** The top face of a state: its sprite (null = none), averaged colour (-1 = unknown) and tint index (-1 = untinted). */
    public record Top(TextureAtlasSprite sprite, int rgb, int tintIndex) {}

    private static final Top NONE = new Top(null, -1, -1);
    private static final int DEFAULT_WATER = 0x3F76E4;
    private static final Map<BlockState, Top> CACHE = new HashMap<>();
    private static final Map<Identifier, Integer> AVERAGES = new HashMap<>();
    private static Object cachedFor;

    /** The top face of {@code state}; {@link #NONE}-like (sprite null, rgb -1) when it can't be found. */
    public static Top top(BlockState state) {
        BlockStateModelSet set = Minecraft.getInstance().getModelManager().getBlockStateModelSet();
        if (set != cachedFor) {
            CACHE.clear();
            AVERAGES.clear();
            cachedFor = set;
        }
        Top t = CACHE.get(state);
        if (t == null) {
            t = find(set, state);
            CACHE.put(state, t);
        }
        return t;
    }

    /** The sprite drawn on the top of this state, or null (reusable for a block-level zoom). */
    public static TextureAtlasSprite topSprite(BlockState state) {
        return top(state).sprite();
    }

    private static Top find(BlockStateModelSet set, BlockState state) {
        try {
            BlockStateModel model = set.get(state);
            if (model == null || model == set.missingModel()) return NONE;
            List<BlockStateModelPart> parts = new ArrayList<>();
            model.collectParts(RandomSource.create(42L), parts);
            TextureAtlasSprite sprite = null;
            int tint = -1;
            for (BlockStateModelPart p : parts) {
                var quads = p.getQuads(Direction.UP);
                if (!quads.isEmpty()) {
                    var info = quads.get(0).materialInfo();
                    sprite = info.sprite();
                    tint = info.isTinted() ? info.tintIndex() : -1;
                    break;
                }
            }
            if (sprite == null) sprite = model.particleMaterial().sprite();
            int rgb = average(sprite.contents().name());
            return rgb < 0 ? NONE : new Top(sprite, rgb, tint);
        } catch (Throwable e) {
            return NONE;
        }
    }

    /** Average colour of a sprite's PNG (-1 if unreadable); cached per sprite. */
    private static int average(Identifier spriteName) {
        Integer c = AVERAGES.get(spriteName);
        if (c != null) return c;
        int rgb = -1;
        Identifier file = spriteName.withPath(p -> "textures/" + p + ".png");
        try {
            Optional<Resource> res =
                    Minecraft.getInstance().getResourceManager().getResource(file);
            if (res.isPresent()) {
                try (InputStream in = res.get().open();
                        NativeImage img = NativeImage.read(in)) {
                    int[] px = new int[img.getWidth() * img.getHeight()];
                    for (int y = 0; y < img.getHeight(); y++)
                        for (int x = 0; x < img.getWidth(); x++) px[y * img.getWidth() + x] = img.getPixel(x, y);
                    rgb = TextureColor.average(px);
                }
            }
        } catch (IOException | RuntimeException e) {
            Failures.skipped("BlockTextures: a sprite could not be read, its colour stays unknown", e);
        }
        AVERAGES.put(spriteName, rgb);
        return rgb;
    }

    /**
     * The map colour of a block's top face (0xRRGGBB): averaged texture times the game's tint at {@code pos}; falls back
     * to {@code fallbackRgb} (the block's MapColor) when no texture colour is known.
     */
    public static int color(BlockState state, ClientLevel level, BlockPos pos, int fallbackRgb) {
        Top t = top(state);
        return colorFor(t, tintMultiplier(t, state, level, pos), fallbackRgb);
    }

    /** The game's tint multiplier (0xRRGGBB, 0xFFFFFF = none) for {@code t}'s face of {@code state} at {@code pos}. */
    public static int tintMultiplier(Top t, BlockState state, ClientLevel level, BlockPos pos) {
        return t.tintIndex() >= 0 ? tint(state, t.tintIndex(), level, pos) : 0xFFFFFF;
    }

    /** Averaged texture colour times a tint multiplier, or {@code fallbackRgb} when no texture colour is known. */
    public static int colorFor(Top t, int tintMul, int fallbackRgb) {
        if (t.rgb() < 0) return fallbackRgb;
        return tintMul == 0xFFFFFF ? t.rgb() : TextureColor.multiply(t.rgb(), tintMul);
    }

    /** Water's colour at {@code pos}: the still-water texture average times the biome water tint. */
    public static int waterColor(ClientLevel level, BlockPos pos) {
        BlockState water = Blocks.WATER.defaultBlockState();
        Top t = top(water);
        int base = t.rgb() >= 0 ? t.rgb() : 0xFFFFFF;
        int tint = tint(water, 0, level, pos);
        return TextureColor.multiply(base, tint == 0xFFFFFF ? DEFAULT_WATER : tint);
    }

    private static int tint(BlockState state, int index, ClientLevel level, BlockPos pos) {
        try {
            BlockTintSource src = Minecraft.getInstance().getBlockColors().getTintSource(state, index);
            return src == null ? 0xFFFFFF : src.colorInWorld(state, level, pos) & 0xFFFFFF;
        } catch (Throwable e) {
            return 0xFFFFFF;
        }
    }

    private BlockTextures() {}
}
