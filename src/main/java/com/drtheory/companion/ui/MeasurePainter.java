package com.drtheory.companion.ui;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.core.id.Id;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * A painter that draws nothing: an element whose size depends on what it draws (a row of counters, a stack of bars) runs its
 * draw once into this to learn the size its canvas needs, before the host lays the canvas out.
 */
public final class MeasurePainter implements Painter {

    public static final MeasurePainter INSTANCE = new MeasurePainter();

    @Override
    public void fill(int x, int y, int w, int h, ColourToken colour) {}

    @Override
    public void outline(int x, int y, int w, int h, ColourToken colour) {}

    @Override
    public void line(int x1, int y1, int x2, int y2, ColourToken colour) {}

    @Override
    public void text(Component text, int x, int y, ColourToken colour) {}

    @Override
    public int width(Component text) {
        return Minecraft.getInstance().font.width(text);
    }

    @Override
    public int lineHeight() {
        return Minecraft.getInstance().font.lineHeight;
    }

    @Override
    public void item(Id item, int x, int y) {}

    @Override
    public void texture(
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
            @Nullable ColourToken tint) {}

    @Override
    public void pushClip(int x, int y, int w, int h) {}

    @Override
    public void popClip() {}

    @Override
    public Painter region(int x, int y, int w, int h) {
        return this;
    }

    private MeasurePainter() {}
}
