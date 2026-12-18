package com.drtheory.companion.platform;

import com.drtheory.companion.core.text.Argb;
import com.drtheory.companion.platform.mixin.GuiGraphicsExtractorAccessor;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/**
 * A graphics object that draws into the same frame as its parent with every colour's opacity scaled: the parked full map draws
 * through it as the HUD's small map while the player moves, so tiles, icons, lines and text all fade together. Items ({@code item}, {@code fakeItem}) have
 * no colour in this game version (they are drawn from the item atlas), so they are not drawn at all while faded; tooltips set on it
 * are never shown. It keeps its own pose and scissor stacks.
 */
public final class FadedGraphics extends GuiGraphicsExtractor {

    private final int alpha;
    /** Above 0 while a call of this class runs a call of its parent that may reach an overridden method: those must not scale again. */
    private int depth;

    private FadedGraphics(Minecraft mc, GuiGraphicsExtractor parent, int mouseX, int mouseY, int alpha) {
        super(mc, ((GuiGraphicsExtractorAccessor) parent).drt$state(), mouseX, mouseY);
        this.alpha = alpha;
    }

    /** A graphics object drawing into the frame of {@code parent} at {@code alpha} / 255 of every colour's opacity. */
    public static FadedGraphics of(GuiGraphicsExtractor parent, int mouseX, int mouseY, int alpha) {
        return new FadedGraphics(Minecraft.getInstance(), parent, mouseX, mouseY, alpha);
    }

    /** {@code argb} with its opacity scaled; unchanged inside a nested call. */
    private int c(int argb) {
        return depth > 0 ? argb : Argb.scale(argb, alpha, false);
    }

    /** As {@link #c} for text, where an opacity of 0 means opaque. */
    private int t(int argb) {
        return depth > 0 ? argb : Argb.scale(argb, alpha, true);
    }

    private void nested(Runnable r) {
        depth++;
        try {
            r.run();
        } finally {
            depth--;
        }
    }

    // ------------------------------------------------------------------ rectangles and lines

    @Override
    public void fill(int x0, int y0, int x1, int y1, int col) {
        int s = c(col);
        nested(() -> super.fill(x0, y0, x1, y1, s));
    }

    @Override
    public void fill(RenderPipeline pipeline, int x0, int y0, int x1, int y1, int col) {
        int s = c(col);
        nested(() -> super.fill(pipeline, x0, y0, x1, y1, s));
    }

    @Override
    public void fillGradient(int x0, int y0, int x1, int y1, int col1, int col2) {
        int a = c(col1), b = c(col2);
        nested(() -> super.fillGradient(x0, y0, x1, y1, a, b));
    }

    @Override
    public void outline(int x, int y, int width, int height, int color) {
        int s = c(color);
        nested(() -> super.outline(x, y, width, height, s));
    }

    @Override
    public void horizontalLine(int x0, int x1, int y, int col) {
        int s = c(col);
        nested(() -> super.horizontalLine(x0, x1, y, s));
    }

    @Override
    public void verticalLine(int x, int y0, int y1, int col) {
        int s = c(col);
        nested(() -> super.verticalLine(x, y0, y1, s));
    }

    // ------------------------------------------------------------------ text

    @Override
    public void text(Font font, String str, int x, int y, int color) {
        int s = t(color);
        nested(() -> super.text(font, str, x, y, s));
    }

    @Override
    public void text(Font font, String str, int x, int y, int color, boolean dropShadow) {
        int s = t(color);
        nested(() -> super.text(font, str, x, y, s, dropShadow));
    }

    @Override
    public void text(Font font, FormattedCharSequence str, int x, int y, int color) {
        int s = t(color);
        nested(() -> super.text(font, str, x, y, s));
    }

    @Override
    public void text(Font font, FormattedCharSequence str, int x, int y, int color, boolean dropShadow) {
        int s = t(color);
        nested(() -> super.text(font, str, x, y, s, dropShadow));
    }

    @Override
    public void text(Font font, Component str, int x, int y, int color) {
        int s = t(color);
        nested(() -> super.text(font, str, x, y, s));
    }

    @Override
    public void text(Font font, Component str, int x, int y, int color, boolean dropShadow) {
        int s = t(color);
        nested(() -> super.text(font, str, x, y, s, dropShadow));
    }

    @Override
    public void centeredText(Font font, String str, int x, int y, int color) {
        int s = t(color);
        nested(() -> super.centeredText(font, str, x, y, s));
    }

    @Override
    public void centeredText(Font font, Component str, int x, int y, int color) {
        int s = t(color);
        nested(() -> super.centeredText(font, str, x, y, s));
    }

    @Override
    public void centeredText(Font font, FormattedCharSequence str, int x, int y, int color) {
        int s = t(color);
        nested(() -> super.centeredText(font, str, x, y, s));
    }

    @Override
    public int textWithWordWrap(Font font, FormattedText string, int x, int y, int width, int col) {
        int s = t(col);
        depth++;
        try {
            return super.textWithWordWrap(font, string, x, y, width, s);
        } finally {
            depth--;
        }
    }

    @Override
    public int textWithWordWrap(Font font, FormattedText string, int x, int y, int width, int col, boolean dropShadow) {
        int s = t(col);
        depth++;
        try {
            return super.textWithWordWrap(font, string, x, y, width, s, dropShadow);
        } finally {
            depth--;
        }
    }

    // ------------------------------------------------------------------ textures

    @Override
    public void blit(
            RenderPipeline pipeline,
            Identifier texture,
            int x,
            int y,
            float u,
            float v,
            int width,
            int height,
            int textureWidth,
            int textureHeight) {
        int s = c(0xFFFFFFFF);
        nested(() -> super.blit(pipeline, texture, x, y, u, v, width, height, textureWidth, textureHeight, s));
    }

    @Override
    public void blit(
            RenderPipeline pipeline,
            Identifier texture,
            int x,
            int y,
            float u,
            float v,
            int width,
            int height,
            int textureWidth,
            int textureHeight,
            int color) {
        int s = c(color);
        nested(() -> super.blit(pipeline, texture, x, y, u, v, width, height, textureWidth, textureHeight, s));
    }

    @Override
    public void blit(
            RenderPipeline pipeline,
            Identifier texture,
            int x,
            int y,
            float u,
            float v,
            int width,
            int height,
            int srcWidth,
            int srcHeight,
            int textureWidth,
            int textureHeight) {
        int s = c(0xFFFFFFFF);
        nested(() -> super.blit(
                pipeline, texture, x, y, u, v, width, height, srcWidth, srcHeight, textureWidth, textureHeight, s));
    }

    @Override
    public void blit(
            RenderPipeline pipeline,
            Identifier texture,
            int x,
            int y,
            float u,
            float v,
            int width,
            int height,
            int srcWidth,
            int srcHeight,
            int textureWidth,
            int textureHeight,
            int color) {
        int s = c(color);
        nested(() -> super.blit(
                pipeline, texture, x, y, u, v, width, height, srcWidth, srcHeight, textureWidth, textureHeight, s));
    }

    @Override
    public void blitSprite(RenderPipeline pipeline, Identifier location, int x, int y, int width, int height) {
        int s = c(0xFFFFFFFF);
        nested(() -> super.blitSprite(pipeline, location, x, y, width, height, s));
    }

    @Override
    public void blitSprite(RenderPipeline pipeline, Identifier location, int x, int y, int width, int height, float a) {
        float s = depth > 0 ? a : a * alpha / 255F;
        nested(() -> super.blitSprite(pipeline, location, x, y, width, height, s));
    }

    @Override
    public void blitSprite(
            RenderPipeline pipeline, Identifier location, int x, int y, int width, int height, int color) {
        int s = c(color);
        nested(() -> super.blitSprite(pipeline, location, x, y, width, height, s));
    }

    @Override
    public void blitSprite(
            RenderPipeline pipeline,
            Identifier location,
            int spriteWidth,
            int spriteHeight,
            int textureX,
            int textureY,
            int x,
            int y,
            int width,
            int height) {
        int s = c(0xFFFFFFFF);
        nested(() -> super.blitSprite(
                pipeline, location, spriteWidth, spriteHeight, textureX, textureY, x, y, width, height, s));
    }

    @Override
    public void blitSprite(
            RenderPipeline pipeline,
            Identifier location,
            int spriteWidth,
            int spriteHeight,
            int textureX,
            int textureY,
            int x,
            int y,
            int width,
            int height,
            int color) {
        int s = c(color);
        nested(() -> super.blitSprite(
                pipeline, location, spriteWidth, spriteHeight, textureX, textureY, x, y, width, height, s));
    }

    @Override
    public void blitSprite(RenderPipeline pipeline, TextureAtlasSprite sprite, int x, int y, int width, int height) {
        int s = c(0xFFFFFFFF);
        nested(() -> super.blitSprite(pipeline, sprite, x, y, width, height, s));
    }

    @Override
    public void blitSprite(
            RenderPipeline pipeline, TextureAtlasSprite sprite, int x, int y, int width, int height, int color) {
        int s = c(color);
        nested(() -> super.blitSprite(pipeline, sprite, x, y, width, height, s));
    }

    // ------------------------------------------------------------------ items (no colour: not drawn)

    @Override
    public void item(ItemStack stack, int x, int y) {}

    @Override
    public void item(ItemStack stack, int x, int y, int seed) {}

    @Override
    public void item(LivingEntity owner, ItemStack stack, int x, int y, int seed) {}

    @Override
    public void fakeItem(ItemStack stack, int x, int y) {}

    @Override
    public void fakeItem(ItemStack stack, int x, int y, int seed) {}
}
