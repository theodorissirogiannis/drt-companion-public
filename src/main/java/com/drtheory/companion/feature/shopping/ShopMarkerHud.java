package com.drtheory.companion.feature.shopping;

import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.feature.hud.HudPos;
import com.drtheory.companion.platform.item.ItemSnbt;
import com.drtheory.companion.ui.Theme;
import java.util.List;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/**
 * The mini floating HUD of found items (D2): for every marker in this dimension within {@link #RANGE} blocks, a small dark panel with
 * the hit items' icons only (no price, count or text), hanging at the marker's point and always facing you. Like the wiki waypoints it
 * is projected onto the HUD, so it is never hidden by walls and keeps one size at any distance; it hides while a screen is open.
 */
public final class ShopMarkerHud {

    public static final double RANGE = 64;
    static final int PER_ROW = 6, ICON = 12, CELL = ICON + 2, GAP = 1, PAD = 3, GOLD = 0xFFFFD34D;

    /** Columns and rows of the icon grid for {@code n} items (wraps after {@link #PER_ROW}). */
    public static int[] grid(int n) {
        int cols = Math.max(1, Math.min(n, PER_ROW));
        return new int[] {cols, Math.max(1, (n + PER_ROW - 1) / PER_ROW)};
    }

    public static void render(GuiGraphicsExtractor g, DeltaTracker dt) {
        Minecraft mc = Minecraft.getInstance();
        if (!Settings.SHOP_FRAMES.get() || mc.player == null || mc.level == null || HudPos.hiddenByScreen(mc)) return;
        List<ShopMarker> markers = ShopMarkerStore.markers();
        if (markers.isEmpty()) return;
        Camera cam = mc.gameRenderer.mainCamera();
        if (cam == null || !cam.isInitialized()) return;
        String world = ShopMarkerStore.world(mc);
        Matrix4f m = cam.getViewRotationProjectionMatrix(new Matrix4f());
        Vec3 cp = cam.position();
        int w = g.guiWidth(), h = g.guiHeight();
        for (ShopMarker mk : markers) {
            if (!mk.world().equals(world)) continue;
            double dx = mk.x() - cp.x, dy = mk.y() - cp.y, dz = mk.z() - cp.z;
            if (dx * dx + dy * dy + dz * dz > RANGE * RANGE) continue;
            Vector4f v = new Vector4f((float) dx, (float) dy, (float) dz, 1F);
            m.transform(v);
            if (v.w <= 0.05F) continue;
            float nx = v.x / v.w, ny = v.y / v.w;
            if (nx < -1.1F || nx > 1.1F || ny < -1.1F || ny > 1.1F) continue;
            draw(g, mk, Math.round((nx + 1F) * 0.5F * w), Math.round((1F - ny) * 0.5F * h));
        }
    }

    /** One panel with its bottom centre at (sx, sy): gold border, dark background, each icon on its own dark cell with a black outline. */
    private static void draw(GuiGraphicsExtractor g, ShopMarker mk, int sx, int sy) {
        if (mk.items().isEmpty() && mk.marked()) {
            drawMarked(g, mk, sx, sy);
            return;
        }
        int n = mk.items().size();
        int[] gr = grid(n);
        int pw = gr[0] * CELL + (gr[0] - 1) * GAP + 2 * PAD, ph = gr[1] * CELL + (gr[1] - 1) * GAP + 2 * PAD;
        int x = sx - pw / 2, y = sy - ph; // centred on the projected point, extra rows grow upwards
        g.fill(x, y, x + pw, y + ph, GOLD);
        g.fill(x + 1, y + 1, x + pw - 1, y + ph - 1, Theme.BG);
        for (int i = 0; i < n; i++) {
            int cx = x + PAD + (i % PER_ROW) * (CELL + GAP), cy = y + PAD + (i / PER_ROW) * (CELL + GAP);
            g.fill(cx, cy, cx + CELL, cy + CELL, 0xFF000000);
            g.fill(cx + 1, cy + 1, cx + CELL - 1, cy + CELL - 1, 0xFF232B3A);
            ItemStack st = ItemSnbt.decode(mk.items().get(i));
            if (st.isEmpty()) continue;
            g.pose().pushMatrix();
            g.pose().translate(cx + 1, cy + 1);
            g.pose().scale(ICON / 16F, ICON / 16F);
            g.item(st, 0, 0);
            g.pose().popMatrix();
        }
    }

    /** A marked shop without flagged items: the frame with a chest and the shop's name. */
    private static void drawMarked(GuiGraphicsExtractor g, ShopMarker mk, int sx, int sy) {
        Minecraft mc = Minecraft.getInstance();
        int cell = CELL + 2 * PAD, x = sx - cell / 2, y = sy - cell;
        g.fill(x, y, x + cell, y + cell, GOLD);
        g.fill(x + 1, y + 1, x + cell - 1, y + cell - 1, Theme.BG);
        g.pose().pushMatrix();
        g.pose().translate(x + PAD + 1, y + PAD + 1);
        g.pose().scale(ICON / 16F, ICON / 16F);
        g.item(new ItemStack(Items.CHEST), 0, 0);
        g.pose().popMatrix();
        String label = mk.label();
        g.text(mc.font, label, sx - mc.font.width(label) / 2, y - 10, GOLD, true);
    }

    private ShopMarkerHud() {}
}
