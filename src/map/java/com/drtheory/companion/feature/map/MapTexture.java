package com.drtheory.companion.feature.map;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.core.config.ModInfo;
import com.drtheory.companion.core.id.Id;
import com.mojang.blaze3d.platform.NativeImage;
import java.nio.IntBuffer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryUtil;

/**
 * A CPU-drawn image shown on screen: a {@link NativeImage} in a {@link DynamicTexture} registered with the
 * TextureManager as {@code drtcompanion:map/<name>}. Write pixels with {@link #setPixels}, push them to the GPU with
 * {@link #upload()}, draw with {@link #draw}, and {@link #close()} to free both (and unregister). The map module's tiles
 * are built on this. Main (render) thread only.
 */
public final class MapTexture implements AutoCloseable {

    public final Identifier id;
    private final Id texId;
    public final int width, height;
    private final DynamicTexture texture;
    private boolean closed;

    /**
     * The id path of a texture name: {@link Id} allows only lower-case letters, digits and {@code _} in a segment, so
     * {@code .} becomes {@code _} and {@code -} becomes {@code m} ({@code r.-1.0} is {@code r_m1_0}). Registering and drawing
     * both go through this, so a tile always draws with the id it was registered under.
     */
    public static String idPath(String name) {
        StringBuilder b = new StringBuilder("map/");
        for (char c : name.toLowerCase(java.util.Locale.ROOT).toCharArray())
            b.append(
                    c == '.'
                            ? '_'
                            : c == '-'
                                    ? 'm'
                                    : c == '/' || c == '_' || Character.isDigit(c) || (c >= 'a' && c <= 'z') ? c : '_');
        return b.toString();
    }

    /** @param name path under drtcompanion:map/ (lower-case letters, digits, _ - . /; see {@link #idPath}) */
    public MapTexture(String name, int width, int height) {
        this.width = width;
        this.height = height;
        this.id = Identifier.fromNamespaceAndPath(ModInfo.MODID, idPath(name));
        this.texId = new Id(ModInfo.MODID, idPath(name));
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
     * Draws the texel region (u, v, uw x vh) into the rectangle (x, y, w, h) of the painter: used to show only the visible part
     * of a tile that is far bigger than the screen when zoomed in. {@code tint} multiplies the colours (white with an alpha = a
     * see-through map), null for none.
     */
    public void drawRegion(
            Painter g, int x, int y, int w, int h, int u, int v, int uw, int vh, @Nullable ColourToken tint) {
        if (closed || w <= 0 || h <= 0) return;
        g.texture(texId, x, y, w, h, u, v, uw, vh, width, height, tint);
    }

    @Override
    public void close() {
        if (closed) return;
        closed = true;
        Minecraft.getInstance().getTextureManager().release(id); // closes the DynamicTexture and its image
    }
}
