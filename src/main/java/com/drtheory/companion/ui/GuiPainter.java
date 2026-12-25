package com.drtheory.companion.ui;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.platform.FadedGraphics;
import com.drtheory.companion.platform.item.ItemIcons;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3x2f;
import org.joml.Matrix4f;
import org.joml.Vector2i;
import org.joml.Vector4f;
import org.jspecify.annotations.Nullable;

/**
 * The {@link Painter} the core gives a UI host: it draws into a {@link GuiGraphicsExtractor} with an origin and an optional
 * clip, so a host never touches the game's renderer. With no graphics it only measures (the input path lays a contribution
 * out without drawing). A {@link #region} is a painter whose (0,0) is the rectangle's corner and which clips to it.
 */
public final class GuiPainter implements Painter {

    private @Nullable GuiGraphicsExtractor g;
    private final java.util.ArrayDeque<GuiGraphicsExtractor> faded = new java.util.ArrayDeque<>();
    private final Font font;
    private final int ox;
    private final int oy;
    private final int @Nullable [] clip; // x, y, w, h of the region in the pose it was made under, or null for none
    private final @Nullable Matrix3x2f clipPose; // that pose; the clip stays fixed under it whatever the caller pushes

    public GuiPainter(@Nullable GuiGraphicsExtractor g, Font font) {
        this(g, font, 0, 0, null, null);
    }

    private GuiPainter(
            @Nullable GuiGraphicsExtractor g,
            Font font,
            int ox,
            int oy,
            int @Nullable [] clip,
            @Nullable Matrix3x2f clipPose) {
        this.g = g;
        this.font = font;
        this.ox = ox;
        this.oy = oy;
        this.clip = clip;
        this.clipPose = clipPose;
    }

    /**
     * Clips to the region. {@code enableScissor} transforms its rectangle by the current pose, so a canvas that
     * translates or scales (a nameplate above a head) would move the clip with it; the rectangle is therefore enabled
     * under the pose the region was made in, then the caller's pose is back.
     */
    private void begin() {
        if (g == null || clip == null) return;
        var pose = g.pose();
        if (clipPose == null) {
            g.enableScissor(clip[0], clip[1], clip[0] + clip[2], clip[1] + clip[3]);
            return;
        }
        pose.pushMatrix();
        pose.set(clipPose);
        g.enableScissor(clip[0], clip[1], clip[0] + clip[2], clip[1] + clip[3]);
        pose.popMatrix();
    }

    private void end() {
        if (g != null && clip != null) g.disableScissor();
    }

    @Override
    public void fill(int x, int y, int w, int h, ColourToken colour) {
        if (g == null || w <= 0 || h <= 0) return;
        begin();
        g.fill(ox + x, oy + y, ox + x + w, oy + y + h, colour.argb());
        end();
    }

    @Override
    public void outline(int x, int y, int w, int h, ColourToken colour) {
        if (g == null || w <= 0 || h <= 0) return;
        begin();
        g.outline(ox + x, oy + y, w, h, colour.argb());
        end();
    }

    @Override
    public void line(int x1, int y1, int x2, int y2, ColourToken colour) {
        if (g == null) return;
        int dx = Math.abs(x2 - x1);
        int dy = Math.abs(y2 - y1);
        int sx = x1 < x2 ? 1 : -1;
        int sy = y1 < y2 ? 1 : -1;
        int err = dx - dy;
        int x = x1;
        int y = y1;
        begin();
        while (true) {
            g.fill(ox + x, oy + y, ox + x + 1, oy + y + 1, colour.argb());
            if (x == x2 && y == y2) break;
            int e2 = 2 * err;
            if (e2 > -dy) {
                err -= dy;
                x += sx;
            }
            if (e2 < dx) {
                err += dx;
                y += sy;
            }
        }
        end();
    }

    @Override
    public void text(Component text, int x, int y, ColourToken colour) {
        if (g == null) return;
        begin();
        ModText.text(g, font, text, ox + x, oy + y, colour.argb(), false);
        end();
    }

    @Override
    public void text(Component text, int x, int y, ColourToken colour, boolean shadow) {
        if (g == null) return;
        begin();
        ModText.text(g, font, text, ox + x, oy + y, colour.argb(), shadow);
        end();
    }

    @Override
    public void stack(ItemStack stack, int x, int y) {
        if (g == null || stack == null || stack.isEmpty()) return;
        begin();
        g.item(stack, ox + x, oy + y);
        end();
    }

    @Override
    public int width(Component text) {
        return font.width(text);
    }

    @Override
    public int lineHeight() {
        return font.lineHeight;
    }

    @Override
    public void item(Id item, int x, int y) {
        if (g == null) return;
        begin();
        g.item(ItemIcons.of(item.toString()), ox + x, oy + y);
        end();
    }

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
            @Nullable ColourToken tint) {
        if (g == null) return;
        // a path under textures/ is a packed PNG (an id has no dot); any other id is a texture the host registered
        String path = texture.path().startsWith("textures/") ? texture.path() + ".png" : texture.path();
        Identifier id = Identifier.fromNamespaceAndPath(texture.namespace(), path);
        begin();
        g.blit(
                RenderPipelines.GUI_TEXTURED,
                id,
                ox + x,
                oy + y,
                u,
                v,
                w,
                h,
                regionW,
                regionH,
                textureW,
                textureH,
                (tint == null ? CoreTokens.WHITE : tint).argb());
        end();
    }

    @Override
    public void gameTexture(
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
            @Nullable ColourToken tint) {
        if (g == null) return;
        begin();
        g.blit(
                RenderPipelines.GUI_TEXTURED,
                Identifier.withDefaultNamespace(path),
                ox + x,
                oy + y,
                u,
                v,
                w,
                h,
                regionW,
                regionH,
                textureW,
                textureH,
                (tint == null ? CoreTokens.WHITE : tint).argb());
        end();
    }

    @Override
    public void pushClip(int x, int y, int w, int h) {
        if (g != null) g.enableScissor(ox + x, oy + y, ox + x + Math.max(0, w), oy + y + Math.max(0, h));
    }

    @Override
    public void popClip() {
        if (g != null) g.disableScissor();
    }

    @Override
    public Painter region(int x, int y, int w, int h) {
        int ax = ox + x;
        int ay = oy + y;
        int[] c = {ax, ay, Math.max(0, w), Math.max(0, h)};
        Matrix3x2f pose = g == null ? null : new Matrix3x2f(g.pose());
        // a parent clip only intersects when it was made under the same pose; else the new rectangle stands alone
        if (clip != null && (pose == null || pose.equals(clipPose))) {
            int x1 = Math.max(clip[0], c[0]);
            int y1 = Math.max(clip[1], c[1]);
            int x2 = Math.min(clip[0] + clip[2], c[0] + c[2]);
            int y2 = Math.min(clip[1] + clip[3], c[1] + c[3]);
            c = new int[] {x1, y1, Math.max(0, x2 - x1), Math.max(0, y2 - y1)};
        }
        return new GuiPainter(g, font, ax, ay, c, pose);
    }

    @Override
    public Painter regionUnclipped(int x, int y, int w, int h) {
        return new GuiPainter(g, font, ox + x, oy + y, clip, clipPose);
    }

    @Override
    public void pushScale(int x, int y, float scale) {
        if (g == null) return;
        g.pose().pushMatrix();
        g.pose().translate(ox + x, oy + y);
        g.pose().scale(scale, scale);
        g.pose().translate(-(ox + x), -(oy + y));
    }

    @Override
    public void popScale() {
        if (g != null) g.pose().popMatrix();
    }

    @Override
    public void pushAlpha(int alpha) {
        if (g == null) return;
        faded.push(g);
        g = FadedGraphics.of(g, -10000, -10000, alpha);
    }

    @Override
    public void popAlpha() {
        if (!faded.isEmpty()) g = faded.pop();
    }

    @Override
    public void pushPose() {
        if (g != null) g.pose().pushMatrix();
    }

    @Override
    public void popPose() {
        if (g != null) g.pose().popMatrix();
    }

    @Override
    public void translate(float x, float y) {
        if (g != null) g.pose().translate(x, y);
    }

    @Override
    public void scale(float sx, float sy) {
        if (g == null) return;
        // Around this painter's origin (ox, oy), not the screen's: a region's content keeps its place when it scales.
        g.pose().translate(ox, oy);
        g.pose().scale(sx, sy);
        g.pose().translate(-ox, -oy);
    }

    @Override
    public void rotate(int cx, int cy, float radians) {
        if (g == null) return;
        g.pose().translate(ox + cx, oy + cy);
        g.pose().rotate(radians);
        g.pose().translate(-(ox + cx), -(oy + cy));
    }

    @Override
    public double @Nullable [] project(double x, double y, double z) {
        Minecraft mc = Minecraft.getInstance();
        Camera cam = mc.gameRenderer.mainCamera();
        if (g == null || cam == null || !cam.isInitialized()) return null;
        Vec3 cp = cam.position();
        Vector4f v = new Vector4f((float) (x - cp.x), (float) (y - cp.y), (float) (z - cp.z), 1F);
        cam.getViewRotationProjectionMatrix(new Matrix4f()).transform(v);
        if (v.w <= 0.05F) return null;
        return new double[] {(v.x / v.w + 1F) * 0.5F * g.guiWidth() - ox, (1F - v.y / v.w) * 0.5F * g.guiHeight() - oy};
    }

    @Override
    public int frameWidth() {
        return g == null ? 0 : g.guiWidth();
    }

    @Override
    public int frameHeight() {
        return g == null ? 0 : g.guiHeight();
    }

    @Override
    public void tooltip(List<Component> lines, int x, int y, @Nullable Id style) {
        if (g == null || lines.isEmpty()) return;
        Identifier resource = style == null ? null : Identifier.fromNamespaceAndPath(style.namespace(), style.path());
        int px = ox + x;
        int py = oy + y;
        g.tooltip(
                font,
                components(lines),
                px,
                py,
                (screenW, screenH, tx, ty, tw, th) -> new Vector2i(tx, ty),
                resource,
                false);
    }

    @Override
    public void hoverTooltip(List<Component> lines, int x, int y) {
        if (g == null || lines.isEmpty()) return;
        g.setComponentTooltipForNextFrame(font, lines, ox + x, oy + y);
    }

    @Override
    public void stackTooltip(ItemStack stack, int x, int y) {
        if (g == null || stack == null || stack.isEmpty()) return;
        g.setTooltipForNextFrame(font, stack, ox + x, oy + y); // deferred: drawn after the clips are gone
    }

    @Override
    public int tooltipWidth(List<Component> lines) {
        int w = 0;
        for (ClientTooltipComponent c : components(lines)) w = Math.max(w, c.getWidth(font));
        return w;
    }

    /** Vanilla's height of a tooltip: the lines' heights, a single line 2 shorter. */
    @Override
    public int tooltipHeight(List<Component> lines) {
        int h = lines.size() == 1 ? -2 : 0;
        for (ClientTooltipComponent c : components(lines)) h += c.getHeight(font);
        return h;
    }

    private static List<ClientTooltipComponent> components(List<Component> lines) {
        List<ClientTooltipComponent> out = new ArrayList<>();
        for (Component c : lines) out.add(ClientTooltipComponent.create(c.getVisualOrderText()));
        return out;
    }

    @Override
    public void itemDecorations(ItemStack stack, int x, int y) {
        if (g == null || stack == null || stack.isEmpty()) return;
        begin();
        g.itemDecorations(font, stack, ox + x, oy + y);
        end();
    }

    @Override
    public void sprite(Id sprite, int x, int y, int w, int h) {
        if (g == null) return;
        begin();
        g.blitSprite(
                RenderPipelines.GUI_TEXTURED,
                Identifier.fromNamespaceAndPath(sprite.namespace(), sprite.path()),
                ox + x,
                oy + y,
                w,
                h);
        end();
    }

    @Override
    public void blockSprite(TextureAtlasSprite sprite, int x, int y, int w, int h, ColourToken tint) {
        if (g == null || w <= 0 || h <= 0) return;
        begin();
        g.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, ox + x, oy + y, w, h, tint.argb());
        end();
    }

    @Override
    public void entity(Id type, int variant, int cx, int cy, int size) {
        if (g == null || size <= 0 || !EntityPictures.TROPICAL_FISH.equals(type.toString())) return;
        begin();
        EntityPictures.fish(g, variant, ox + cx, oy + cy, size);
        end();
    }

    @Override
    public void playerFace(PlayerSkin skin, int x, int y, int size) {
        if (g == null || skin == null || size <= 0) return;
        begin();
        PlayerFaceExtractor.extractRenderState(g, skin, ox + x, oy + y, size);
        end();
    }
}
