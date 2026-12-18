package com.drtheory.companion.feature.map;

import com.drtheory.companion.core.config.ModInfo;
import com.mojang.blaze3d.platform.NativeImage;
import java.nio.IntBuffer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import org.lwjgl.system.MemoryUtil;

/**
 * A CPU-drawn image shown on screen: a {@link NativeImage} in a {@link DynamicTexture} registered with the
 * TextureManager as {@code drtcompanion:map/<name>}. Write pixels with {@link #setPixels}, push them to the GPU with
 * {@link #upload()}, draw with {@link #draw}, and {@link #close()} to free both (and unregister). The map module's tiles
 * are built on this. Main (render) thread only.
 */
public final class MapTexture implements AutoCloseable {

    public final Identifier id;
    public final int width, height;
    private final DynamicTexture texture;
    private boolean closed;

    /** @param name path under drtcompanion:map/ (lower-case letters, digits, _ - . /) */
    public MapTexture(String name, int width, int height) {
        this.width = width;
        this.height = height;
        this.id = Identifier.fromNamespaceAndPath(ModInfo.MODID, "map/" + name);
        NativeImage image = new NativeImage(width, height, true); // zeroed = transparent
        this.texture = new DynamicTexture(() -> "drtcompanion map " + name, image);
        Minecraft.getInstance().getTextureManager().register(id, texture);
    }

    /** Replaces the whole image from {@code width * height} ARGB ints (row-major); call {@link #upload()} afterwards. */
    public void setPixels(int[] argb) {
        if (closed || argb.length != width * height) return;
        NativeImage img = texture.getPixels();
        // One pass straight into the image's memory (ARGB -> the image's ABGR) instead of width * height setPixel
        // calls.
        IntBuffer dst = MemoryUtil.memIntBuffer(img.getPointer(), width * height);
        for (int i = 0; i < argb.length; i++) {
            int c = argb[i];
            dst.put(i, (c & 0xFF00FF00) | ((c >> 16) & 0xFF) | ((c & 0xFF) << 16));
        }
    }

    /** Sends the pixels written so far to the GPU. */
    public void upload() {
        if (!closed) texture.upload();
    }

    /**
     * Draws the texel region (u, v, uw x vh) into the screen rectangle (x, y, w, h): used to show only the visible part of a
     * tile that is far bigger than the screen when zoomed in.
     */
    public void drawRegion(GuiGraphicsExtractor g, int x, int y, int w, int h, int u, int v, int uw, int vh) {
        if (closed || w <= 0 || h <= 0) return;
        g.blit(RenderPipelines.GUI_TEXTURED, id, x, y, (float) u, (float) v, w, h, uw, vh, width, height);
    }

    /** As {@link #drawRegion} multiplied by a colour (white with an alpha = a see-through map). */
    public void drawRegion(GuiGraphicsExtractor g, int x, int y, int w, int h, int u, int v, int uw, int vh, int argb) {
        if (closed || w <= 0 || h <= 0) return;
        g.blit(RenderPipelines.GUI_TEXTURED, id, x, y, (float) u, (float) v, w, h, uw, vh, width, height, argb);
    }

    @Override
    public void close() {
        if (closed) return;
        closed = true;
        Minecraft.getInstance().getTextureManager().release(id); // closes the DynamicTexture and its image
    }
}
