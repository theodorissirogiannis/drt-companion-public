package com.drtheory.companion.api.v0.ui;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.core.id.Id;
import java.util.List;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * What a {@link UiNode.Canvas} draws with: local coordinates (0,0 is the canvas' top-left corner, x right, y down), clipped to
 * the canvas, timed under the owner's profiler zone. There is no raw renderer and no integer colour: colours are
 * {@link ColourToken}s, and the only tint a texture takes is one too. Experimental (API v0).
 */
public interface Painter {

    /** Fills the rectangle. */
    void fill(int x, int y, int w, int h, ColourToken colour);

    /** Draws a one-pixel outline inside the rectangle. */
    void outline(int x, int y, int w, int h, ColourToken colour);

    /** Draws a one-pixel line (horizontal, vertical or diagonal) from one point to the other. */
    void line(int x1, int y1, int x2, int y2, ColourToken colour);

    /** Draws {@code text} with its top-left corner at the point. */
    void text(Component text, int x, int y, ColourToken colour);

    /**
     * As {@link #text(Component, int, int, ColourToken)} with the game's text shadow when {@code shadow} is set (the HUD's
     * panel text uses it). A painter without shadows draws the plain text.
     */
    default void text(Component text, int x, int y, ColourToken colour, boolean shadow) {
        text(text, x, y, colour);
    }

    /** The width of {@code text} in pixels. */
    int width(Component text);

    /** The height of one line of text in pixels. */
    int lineHeight();

    /** Draws the item {@code item} (a registry id such as {@code minecraft:diamond}) at 16x16. */
    void item(Id item, int x, int y);

    /**
     * Draws the stack {@code stack} at 16x16 as the game would (its item model and components, so a server's custom models
     * show). A painter that cannot draw a stack draws the plain item of its type.
     */
    default void stack(ItemStack stack, int x, int y) {
        if (stack == null || stack.isEmpty()) return;
        item(Id.parse(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString()), x, y);
    }

    /**
     * Draws the region {@code (u, v, regionW, regionH)} of the texture {@code texture} (a texture id such as
     * {@code drtcompanion:textures/gui/x.png}, whose size is {@code textureW x textureH}) into the rectangle, tinted by
     * {@code tint} when given. The tint is a token, so a theme can change it; no raw ARGB is accepted.
     * An id is a texture the host registered, except that a path under {@code textures/} names the PNG file packed in a mod's assets
     * ({@code drtcompanion:textures/hud/arrow_right} is {@code assets/drtcompanion/textures/hud/arrow_right.png}; an id has no dot).
     */
    void texture(
            Id texture,
            int x,
            int y,
            int w,
            int h,
            int u,
            int v,
            int regionW,
            int regionH,
            int textureW,
            int textureH,
            @Nullable ColourToken tint);

    /** Restricts what follows to the rectangle (intersected with the current clip) until {@link #popClip}. */
    void pushClip(int x, int y, int w, int h);

    /** Ends the clip the last {@link #pushClip} started. */
    void popClip();

    /**
     * A painter for the rectangle: its (0,0) is the rectangle's top-left corner and it clips to it. A host gives a
     * canvas this painter; drawing outside the rectangle shows nothing.
     */
    Painter region(int x, int y, int w, int h);

    /**
     * Like {@link #region} but without the rectangle's own clip: its (0,0) is the rectangle's corner and drawing may
     * reach beside it (a HUD element's text next to its box). An enclosing clip still holds.
     */
    default Painter regionUnclipped(int x, int y, int w, int h) {
        return region(x, y, w, h);
    }

    /**
     * Scales what follows by {@code scale} around the point {@code (x, y)} (this painter's coordinates) until {@link #popScale}.
     * A painter that cannot scale draws at normal size.
     */
    default void pushScale(int x, int y, float scale) {}

    /** Ends the matching {@link #pushScale}. */
    default void popScale() {}

    /**
     * Draws what follows at {@code alpha} / 255 of its opacity (tiles, icons, lines and text fade together) until {@link #popAlpha}.
     * Items are not drawn while faded. A painter that cannot fade draws at full opacity.
     */
    default void pushAlpha(int alpha) {}

    /** Ends the matching {@link #pushAlpha}. */
    default void popAlpha() {}

    /** Saves the pose (offset and scale) until {@link #popPose}: what {@code translate} and {@code scale} change is undone there. */
    default void pushPose() {}

    /** Restores the pose saved by the matching {@link #pushPose}. */
    default void popPose() {}

    /** Moves what follows by {@code (x, y)} (this painter's coordinates) until the matching {@link #popPose}. */
    default void translate(float x, float y) {}

    /** Scales what follows around this painter's current origin until the matching {@link #popPose}. */
    default void scale(float sx, float sy) {}

    /**
     * Rotates what follows by {@code radians} (clockwise on screen) around the point {@code (cx, cy)} in this painter's
     * coordinates until the matching {@link #popPose}.
     */
    default void rotate(int cx, int cy, float radians) {}

    /** Width of the frame this painter draws into (the screen's GUI-scaled width), 0 for a painter that only measures. */
    default int frameWidth() {
        return 0;
    }

    /** Height of the frame this painter draws into (the screen's GUI-scaled height), 0 for a painter that only measures. */
    default int frameHeight() {
        return 0;
    }

    /**
     * Projects a world point (block coordinates) onto the frame: {@code {x, y}} in this painter's coordinates, or null when it is
     * behind the camera, no camera is active or this painter has no world (a measuring or recording painter).
     */
    default double @Nullable [] project(double x, double y, double z) {
        return null;
    }

    /** The count and durability bar of {@code stack} at {@code (x, y)}, drawn over the item. */
    /**
     * Draws {@code lines} as an item tooltip (a box and its text) with its top-left at {@code (x, y)}, in the tooltip style
     * {@code style} (a resource id; null for the default). Nothing is drawn by a painter that cannot.
     */
    default void tooltip(List<Component> lines, int x, int y, @Nullable Id style) {}

    /**
     * A hover tooltip at the pointer: the game draws it after everything else (a clip around the caller does not cut it), places
     * it as it does its own and keeps the first one set in a frame. Nothing is drawn by a painter that cannot.
     */
    default void hoverTooltip(List<Component> lines, int x, int y) {}

    /**
     * Shows the full item tooltip of {@code stack} (name, lore, stats) with its corner at {@code (x, y)} in this painter's
     * coordinates. The game draws it after everything else, so a clip around the caller does not cut it. Nothing is drawn by a
     * painter that cannot.
     */
    default void stackTooltip(ItemStack stack, int x, int y) {}

    /** The width {@link #tooltip} gives {@code lines}, without its padding; 0 where a painter cannot measure. */
    default int tooltipWidth(List<Component> lines) {
        return 0;
    }

    /** The height {@link #tooltip} gives {@code lines}, without its padding; 0 where a painter cannot measure. */
    default int tooltipHeight(List<Component> lines) {
        return 0;
    }

    default void itemDecorations(ItemStack stack, int x, int y) {}

    /**
     * Draws a region of one of the game's own textures by its resource path ({@code textures/entity/x.png}, in the game's
     * namespace; an {@link Id} cannot name a file). Arguments as {@link #texture}. Nothing is drawn by a painter that cannot.
     */
    default void gameTexture(
            String path,
            int x,
            int y,
            int w,
            int h,
            int u,
            int v,
            int regionW,
            int regionH,
            int textureW,
            int textureH,
            @Nullable ColourToken tint) {}

    /** A GUI sprite (the game's sprite atlas) stretched to {@code w x h} at {@code (x, y)}. */
    default void sprite(Id sprite, int x, int y, int w, int h) {}

    /**
     * A sprite of the game's block atlas stretched to {@code w x h} at {@code (x, y)}, multiplied by {@code tint} (a block's biome
     * colour; its alpha is the opacity). The map draws its close-zoom ground with it. Nothing is drawn by a painter that cannot.
     */
    default void blockSprite(TextureAtlasSprite sprite, int x, int y, int w, int h, ColourToken tint) {}

    /**
     * A picture of a mob in the {@code size} px box centred on (cx, cy), drawn by the game's own entity renderer (no entity needed):
     * {@code type} names the entity ({@code minecraft:tropical_fish}) and {@code variant} picks one look of it (for the fish, the game's
     * common variant index). A type the painter does not know, or a painter that cannot, draws nothing.
     */
    default void entity(Id type, int variant, int cx, int cy, int size) {}

    /** A player's face (head and hat layer) from a skin, {@code size} px square at {@code (x, y)}. Nothing is drawn by a painter that cannot. */
    default void playerFace(PlayerSkin skin, int x, int y, int size) {}
}
