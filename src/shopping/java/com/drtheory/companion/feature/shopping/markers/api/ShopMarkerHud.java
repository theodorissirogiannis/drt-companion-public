package com.drtheory.companion.feature.shopping.markers.api;

import com.drtheory.companion.api.v0.HudPhase;
import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.api.v0.ui.UiAnchor;
import com.drtheory.companion.api.v0.ui.UiContribution;
import com.drtheory.companion.api.v0.ui.UiNode;
import com.drtheory.companion.api.v0.ui.UiSurface;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.feature.shopping.ShopSettings;
import com.drtheory.companion.feature.shopping.ShoppingModule;
import com.drtheory.companion.feature.shopping.ShoppingTokens;
import com.drtheory.companion.platform.item.ItemSnbt;
import com.drtheory.companion.ui.CoreTokens;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * The mini floating HUD of found items (D2): for every marker in this dimension within {@link #RANGE} blocks, a small dark panel with
 * the hit items' icons only (no price, count or text), hanging at the marker's point and always facing you. Like the wiki waypoints it
 * is projected onto the HUD, so it is never hidden by walls and keeps one size at any distance; it hides while a screen is open.
 */
public final class ShopMarkerHud {

    public static final double RANGE = 64;
    static final int PER_ROW = 6, ICON = 12, CELL = ICON + 2, GAP = 1, PAD = 3;

    /** Columns and rows of the icon grid for {@code n} items (wraps after {@link #PER_ROW}). */
    public static int[] grid(int n) {
        int cols = Math.max(1, Math.min(n, PER_ROW));
        return new int[] {cols, Math.max(1, (n + PER_ROW - 1) / PER_ROW)};
    }

    /** The contribution id: one full-frame canvas in the world layer, not a Move HUD element. */
    static final Id MARKERS = Id.of("shopping", "markers");

    /** Draw position in the world layer (before the nameplate cards). */
    static final int ORDER = 20;

    /** The panels over the marked shops: a fixed full-frame canvas, each marker projected by the host. */
    public static UiContribution contribution() {
        return UiContribution.of(
                        MARKERS,
                        UiSurface.OVERLAY,
                        UiAnchor.fill(),
                        ORDER,
                        () -> ShoppingModule.enabled()
                                ? new UiNode.Canvas(
                                        "markers", UiNode.Canvas.FRAME, UiNode.Canvas.FRAME, ShopMarkerHud::render)
                                : null)
                .asFixed()
                .inPhase(HudPhase.WORLD_OVERLAY);
    }

    static void render(Painter g, int fw, int fh, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        if (!ShoppingModule.enabled() || !ShopSettings.FRAMES.get() || mc.player == null || mc.level == null) return;
        List<ShopMarker> markers = ShopMarkerStore.markers();
        if (markers.isEmpty()) return;
        String world = ShopMarkerStore.world(mc);
        for (ShopMarker mk : markers) {
            if (!mk.world().equals(world)) continue;
            double[] at = at(g, mc, mk);
            if (at == null) continue;
            if (at[0] < -0.1 * fw || at[0] > 1.1 * fw || at[1] < -0.1 * fh || at[1] > 1.1 * fh) continue;
            draw(g, mk, (int) Math.round(at[0]), (int) Math.round(at[1]));
        }
    }

    /** Where {@code mk} is on the frame, or null when it is out of range or behind the camera. */
    private static double @Nullable [] at(Painter g, Minecraft mc, ShopMarker mk) {
        Vec3 cp = mc.gameRenderer.mainCamera().position();
        double dx = mk.x() - cp.x, dy = mk.y() - cp.y, dz = mk.z() - cp.z;
        if (dx * dx + dy * dy + dz * dz > RANGE * RANGE) return null;
        return g.project(mk.x(), mk.y(), mk.z());
    }

    /** One panel with its bottom centre at (sx, sy): gold border, dark background, each icon on its own dark cell with a black outline. */
    private static void draw(Painter g, ShopMarker mk, int sx, int sy) {
        if (mk.items().isEmpty() && mk.marked()) {
            drawMarked(g, mk, sx, sy);
            return;
        }
        int n = mk.items().size();
        int[] gr = grid(n);
        int pw = gr[0] * CELL + (gr[0] - 1) * GAP + 2 * PAD, ph = gr[1] * CELL + (gr[1] - 1) * GAP + 2 * PAD;
        int x = sx - pw / 2, y = sy - ph; // centred on the projected point, extra rows grow upwards
        g.fill(x, y, pw, ph, ShoppingTokens.GOLD);
        g.fill(x + 1, y + 1, pw - 2, ph - 2, CoreTokens.BG);
        for (int i = 0; i < n; i++) {
            int cx = x + PAD + (i % PER_ROW) * (CELL + GAP), cy = y + PAD + (i / PER_ROW) * (CELL + GAP);
            g.fill(cx, cy, CELL, CELL, CoreTokens.BLACK);
            g.fill(cx + 1, cy + 1, CELL - 2, CELL - 2, CoreTokens.CHIP);
            ItemStack st = ItemSnbt.decode(mk.items().get(i));
            if (!st.isEmpty()) icon(g, st, cx + 1, cy + 1);
        }
    }

    private static void icon(Painter g, ItemStack st, int x, int y) {
        g.pushPose();
        g.translate(x, y);
        g.scale(ICON / 16F, ICON / 16F);
        g.stack(st, 0, 0);
        g.popPose();
    }

    /** A marked shop without flagged items: the frame with a chest and the shop's name. */
    private static void drawMarked(Painter g, ShopMarker mk, int sx, int sy) {
        int cell = CELL + 2 * PAD, x = sx - cell / 2, y = sy - cell;
        g.fill(x, y, cell, cell, ShoppingTokens.GOLD);
        g.fill(x + 1, y + 1, cell - 2, cell - 2, CoreTokens.BG);
        icon(g, new ItemStack(Items.CHEST), x + PAD + 1, y + PAD + 1);
        Component label = Component.literal(mk.label());
        g.text(label, sx - g.width(label) / 2, y - 10, ShoppingTokens.GOLD, true);
    }

    private ShopMarkerHud() {}
}
