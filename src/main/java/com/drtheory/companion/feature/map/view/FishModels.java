package com.drtheory.companion.feature.map.view;

import com.drtheory.companion.feature.map.MapIconKeys;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.entity.state.TropicalFishRenderState;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.fish.TropicalFish;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Draws the pond fish with the game's own tropical fish renderer, as the inventory draws the player: a {@link TropicalFishRenderState}
 * (no level and no entity needed) handed to {@code GuiGraphicsExtractor.entity}. The state of each named variant is built once, on its
 * first use, and kept; it is plain data (no GPU resource), so a resource reload or a new world does not invalidate it. The game
 * renders each fish it is given into a small picture-in-picture texture every frame, so the map draws only the ponds on screen.
 * The fish is seen from the side, facing right and turned a little towards the viewer.
 */
final class FishModels {

    /** Body rotation in degrees: 180 faces the viewer, less turns the fish towards the right of the screen. */
    static final float TURN = 105F;

    /** Tilt of the view, in radians (a little from above). */
    private static final float TILT = 0.15F;

    /** Full block and sky light, so the fish is not shaded. */
    private static final int FULL_BRIGHT = 0xF000F0;

    private static final Map<Integer, TropicalFishRenderState> STATES = new HashMap<>();

    /** Draws the fish in the {@code size} px box centred on (cx, cy). */
    static void draw(GuiGraphicsExtractor g, MapIconKeys.Fish fish, int cx, int cy, int size) {
        TropicalFishRenderState st = STATES.computeIfAbsent(fish.commonIndex(), FishModels::build);
        // Pixels per block: the small shape is 0.75 blocks long, the large one 0.9 blocks tall.
        float scale = size * (st.pattern.base() == TropicalFish.Base.SMALL ? 1.2F : 1.0F);
        Quaternionf tilt = new Quaternionf().rotateX(TILT);
        Quaternionf rotation = new Quaternionf().rotateZ((float) Math.PI).mul(tilt);
        int x0 = cx - size / 2, y0 = cy - size / 2;
        g.entity(st, scale, new Vector3f(0, st.boundingBoxHeight / 2, 0), rotation, tilt, x0, y0, x0 + size, y0 + size);
    }

    static TropicalFishRenderState build(int commonIndex) {
        TropicalFish.Variant v = TropicalFish.COMMON_VARIANTS.get(commonIndex);
        TropicalFishRenderState st = new TropicalFishRenderState();
        st.entityType = EntityTypes.TROPICAL_FISH;
        st.pattern = v.pattern();
        st.baseColor = v.baseColor().getTextureDiffuseColor();
        st.patternColor = v.patternColor().getTextureDiffuseColor();
        st.boundingBoxWidth = 0.5F;
        st.boundingBoxHeight = 0.5F;
        st.lightCoords = FULL_BRIGHT;
        st.isInWater = true;
        st.bodyRot = TURN;
        st.yRot = TURN - 180F;
        return st;
    }

    private FishModels() {}
}
