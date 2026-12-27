package com.drtheory.companion.feature.uihost;

import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.api.v0.ui.UiAnchor;
import com.drtheory.companion.api.v0.ui.UiContribution;
import com.drtheory.companion.api.v0.ui.UiFrame;
import com.drtheory.companion.api.v0.ui.UiHost;
import com.drtheory.companion.api.v0.ui.UiInput;
import com.drtheory.companion.api.v0.ui.UiLayout;
import com.drtheory.companion.api.v0.ui.UiNode;
import com.drtheory.companion.api.v0.ui.UiRegistry;
import com.drtheory.companion.api.v0.ui.UiScreen;
import com.drtheory.companion.api.v0.ui.UiSlot;
import com.drtheory.companion.api.v0.ui.UiSurface;
import com.drtheory.companion.api.v0.ui.VanillaPart;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.ui.CoreTokens;
import com.drtheory.companion.ui.PanelLayout;
import com.drtheory.companion.ui.TextInput;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The standard UI host: it draws every contribution in the mod's shared panel design and routes input to the component
 * that was hit, by key. Contributions of one anchor stack in order without overlapping; side panels dock left or right of the
 * container and collapse to a tab when the screen is too narrow; slot decorations are composited in order. It draws only
 * through the frame's {@link Painter} and reads only the {@link UiRegistry}, so another host can replace it. One broken model or
 * canvas draws nothing and never stops the others.
 */
public final class StandardUiHost implements UiHost {

    private static final Logger LOG = LoggerFactory.getLogger("drtcompanion/ui_host");
    private static final int MARGIN = 4;
    private static final int GAP = 2;
    private static final int DOCK_GAP = 4;
    private static final int TAB_W = 12;
    /** The smallest scale a collapsed tab is drawn at inside the inventory (smaller: it docks beside the screen as before). */
    private static final float MIN_TAB_SCALE = 0.6F;

    private static final int SLOT = 16;
    private static final long MODEL_NANOS = 50_000_000L; // the model is rebuilt at tick rate

    private final LongSupplier clock;
    private @Nullable UiRegistry registry;
    private final Map<Id, Cached> models = new HashMap<>();
    private final Map<Id, UiAnchor> moved = new HashMap<>();
    /** The contributions whose stored anchor was looked up already. */
    private final java.util.Set<Id> restored = new java.util.HashSet<>();

    private final Set<Id> expanded = new HashSet<>();
    private @Nullable Focus focus;
    private @Nullable Drag drag;
    /** The buttons whose press the host consumed and whose release is still to come. */
    private int pressed;

    private final HudLayoutStore layout = new HudLayoutStore();
    /** The scroll offsets of side panels taller than the frame, by contribution (kept across frames). */
    private final Map<String, Integer> sideScrolls = new HashMap<>();
    /** The widest an open docked panel has been on the current screen: it never narrows while the screen stays (so a log shrinking does not resize it). */
    private final Map<Id, Integer> sideWidths = new HashMap<>();

    private @Nullable Object sideWidthsScreen;

    private record Cached(@Nullable UiNode node, long at, boolean failed) {}

    private record Focus(UiContribution owner, UiNode.Field field) {}

    /** A canvas that took a press: later drags reach it in its local coordinates ({@code (ox, oy)} its corner, scaled). */
    private record Drag(UiContribution owner, String key, double ox, double oy, float scale, int px, int py) {}

    /** The inventory's tab placements, and the contributions whose collapsed form is one of them (not docked again). */
    private record InsideTabs(List<Placement> placements, Set<UiContribution> collapsed) {}

    /** One contribution placed on the frame; {@code tab} > 0 is a collapsed side panel (only its tab shows). */
    record Placement(UiContribution c, UiItem item, int x, int y, int tab, float scale) {

        Placement(UiContribution c, UiItem item, int x, int y, int tab) {
            this(c, item, x, y, tab, 1F);
        }

        /** Whether the point is inside the panel (scaled about its corner). */
        boolean inside(double px, double py) {
            double lx = x + (px - x) / scale;
            double ly = y + (py - y) / scale;
            return lx >= x && lx < x + item.nw && ly >= y && ly < y + item.nh;
        }

        boolean onTab(double px, double py) {
            return tab > 0 && px >= x && px < x + tab && py >= y && py < y + UiItem.ROW + 4;
        }
    }

    public StandardUiHost() {
        this(System::nanoTime);
    }

    StandardUiHost(LongSupplier clock) {
        this.clock = clock;
    }

    static void failed(String what, Throwable t) {
        LOG.warn("UI contribution failed in {}", what, t);
    }

    @Override
    public Id id() {
        return UiHost.STANDARD;
    }

    @Override
    public Component displayName() {
        return Component.translatable("drtcompanion.settings.modules.m.ui_host.hostName");
    }

    @Override
    public void bind(UiRegistry r) {
        registry = r;
    }

    // ---- drawing

    @Override
    public void renderOverlay(Id phase, UiFrame frame) {
        drawAll(frame, underScreen(frame, stack(UiSurface.OVERLAY, frame, phase)), false);
        layout.settleLegacyAnchor(frame.width(), frame.height(), frame.hudMargin());
    }

    @Override
    public void renderToasts(UiFrame frame) {
        drawAll(frame, underScreen(frame, stack(UiSurface.TOAST, frame)), false);
    }

    /**
     * The one screen rule of the HUD: while a screen is open, an overlay or toast contribution is drawn only under the chat, in
     * the layout editor, or when its {@code onScreens} predicate takes the screen. Placements are made first, so what follows a
     * hidden contribution still closes up the same way.
     */
    private List<Placement> underScreen(UiFrame frame, List<Placement> placed) {
        Screen open = frame.screen();
        if (open == null || open instanceof ChatScreen || frame.editing() || layout.editing()) return placed;
        List<Placement> out = new ArrayList<>();
        for (Placement pl : placed) if (takesScreen(pl.c(), open)) out.add(pl);
        return out;
    }

    private static boolean takesScreen(UiContribution c, Screen open) {
        try {
            return c.screen() != null && c.screen().test(open);
        } catch (RuntimeException | LinkageError e) {
            failed(c.id().toString(), e);
            return false;
        }
    }

    @Override
    public void renderWorld(UiFrame frame) {
        UiRegistry r = registry;
        if (r == null) return;
        Painter p = frame.painter();
        UiItem.Ctx ctx = ctx(frame, true).withoutMouse().asUnclipped();
        for (UiContribution c : r.contributions(UiSurface.WORLD)) {
            if (!r.isVisible(c)) continue;
            Supplier<UiAnchor.WorldPos> where = c.anchor().world();
            if (where == null) continue;
            try {
                UiAnchor.WorldPos at = where.get();
                if (at == null) continue;
                double[] s = frame.project(at.x(), at.y(), at.z());
                UiNode node = s == null ? null : node(c);
                UiItem it = node == null ? null : buildSafe(c, node, p);
                if (it == null) continue;
                it.arrange((int) Math.round(s[0]) - it.nw / 2, (int) Math.round(s[1]) - it.nh / 2, it.nw);
                it.draw(p, ctx);
            } catch (RuntimeException | LinkageError e) {
                failed(c.id().toString(), e);
            }
        }
    }

    @Override
    public void renderScreenSide(UiFrame frame) {
        TextInput.sync(this, focus != null);
        drawAll(frame, side(frame), true);
    }

    private void drawAll(UiFrame frame, List<Placement> placements, boolean mouse) {
        UiItem.Ctx base =
                mouse ? ctx(frame, false) : ctx(frame, false).withoutMouse().asUnclipped();
        Painter p = frame.painter();
        for (Placement pl : placements) {
            if (pl.tab() > 0) {
                p.fill(pl.x(), pl.y(), pl.tab(), UiItem.ROW + 4, CoreTokens.CHIP);
                p.text(
                        Component.literal(expanded.contains(pl.c().id()) ? "-" : "+"),
                        pl.x() + 3,
                        pl.y() + 3,
                        CoreTokens.TEXT);
                if (!expanded.contains(pl.c().id())) continue;
            }
            UiItem.Ctx ctx = mouse && pl.scale() != 1F
                    ? base.withMouse((int) Math.floor(unscaled(frame.mouseX(), pl.x(), pl.scale())), (int)
                            Math.floor(unscaled(frame.mouseY(), pl.y(), pl.scale())))
                    : base;
            if (pl.scale() != 1F) p.pushScale(pl.x(), pl.y(), pl.scale());
            try {
                pl.item().draw(p, ctx);
            } finally {
                if (pl.scale() != 1F) p.popScale();
            }
        }
    }

    private UiItem.Ctx ctx(UiFrame frame, boolean flat) {
        Focus f = focus;
        return new UiItem.Ctx(
                frame.mouseX(),
                frame.mouseY(),
                frame.partialTick(),
                f == null ? null : f.field().key(),
                flat);
    }

    @Override
    public void renderSlot(UiFrame frame, UiSlot slot, int x, int y) {
        UiRegistry r = registry;
        if (r == null) return;
        Painter p = frame.painter();
        UiItem.Ctx ctx = ctx(frame, true).asUnclipped();
        for (UiContribution c : r.contributions(UiSurface.SLOT)) {
            if (!r.isVisible(c)) continue;
            try {
                UiNode node = c.slotModel().apply(slot);
                UiItem it = UiItem.build(node, p);
                it.arrange(0, 0, it.nw);
                UiAnchor a = anchorOf(c);
                int px = x
                        + a.dx()
                        + switch (a.edge()) {
                            case TOP_RIGHT, RIGHT, BOTTOM_RIGHT -> SLOT - it.nw;
                            case TOP, CENTER, BOTTOM -> (SLOT - it.nw) / 2;
                            default -> 0;
                        };
                int py = y
                        + a.dy()
                        + switch (a.edge()) {
                            case BOTTOM_LEFT, BOTTOM, BOTTOM_RIGHT -> SLOT - it.nh;
                            case LEFT, CENTER, RIGHT -> (SLOT - it.nh) / 2;
                            default -> 0;
                        };
                it.arrange(px, py, it.nw);
                it.draw(p, ctx);
            } catch (RuntimeException | LinkageError e) {
                failed(c.id().toString(), e);
            }
        }
    }

    // ---- layout

    private UiAnchor anchorOf(UiContribution c) {
        UiAnchor a = moved.get(c.id());
        if (a == null && restored.add(c.id())) {
            a = layout.loadAnchor(c.id().toString());
            if (a != null) moved.put(c.id(), a);
        }
        return a != null && !c.fixed() ? a : c.currentAnchor();
    }

    /** The contribution's node, rebuilt at tick rate or after {@code markDirty}; null while its model fails. */
    private @Nullable UiNode node(UiContribution c) {
        UiRegistry r = registry;
        if (r == null || c.model() == null) return null;
        boolean dirty = r.takeDirty(c.id());
        long now = clock.getAsLong();
        Cached cached = models.get(c.id());
        if (!dirty && cached != null && now - cached.at() < MODEL_NANOS) return cached.node();
        UiNode built = null;
        boolean failedNow = false;
        try {
            built = c.model().get();
        } catch (RuntimeException | LinkageError e) {
            // Logged once per run of failures (a model failing every frame would flood the log).
            failedNow = true;
            if (cached == null || !cached.failed()) failed(c.id().toString(), e);
        }
        models.put(c.id(), new Cached(built, now, failedNow));
        return built;
    }

    /** The visible contributions of {@code surface}, stacked per anchor edge in order so none overlaps. */
    List<Placement> stack(Id surface, UiFrame frame) {
        return stack(surface, frame, null);
    }

    /** As {@link #stack(Id, UiFrame)}, only the overlay contributions of HUD phase {@code phase} when given. */
    List<Placement> stack(Id surface, UiFrame frame, @Nullable Id phase) {
        UiRegistry r = registry;
        List<Placement> out = new ArrayList<>();
        if (r == null) return out;
        Map<UiAnchor.Edge, Integer> used = new EnumMap<>(UiAnchor.Edge.class);
        Map<UiAnchor.Edge, Integer> origin = new EnumMap<>(UiAnchor.Edge.class); // where a middle edge's stack starts
        Painter p = frame.painter();
        Chain chain = new Chain(r, surface, frame);
        for (UiContribution c : r.contributions(surface)) {
            if (phase != null && !c.phase().equals(phase)) continue;
            if (!r.isVisible(c)) continue;
            UiNode node = node(c);
            if (node == null) continue;
            UiItem it = buildSafe(c, node, p);
            if (it == null) continue;
            UiAnchor a = anchorOf(c);
            int margin = margin(surface, frame);
            int before = used.getOrDefault(a.edge(), 0);
            int[] rel = chain.relative(c, a, it.nw, it.nh);
            int x;
            int y;
            if (rel != null) {
                x = rel[0];
                y = rel[1];
            } else {
                x = a.dx()
                        + switch (a.edge()) {
                            case TOP_LEFT, LEFT, BOTTOM_LEFT -> margin;
                            case TOP, CENTER, BOTTOM -> (frame.width() - it.nw) / 2;
                            default -> frame.width() - it.nw - margin;
                        };
                y = a.dy()
                        + switch (a.edge()) {
                            case TOP_LEFT, TOP, TOP_RIGHT -> margin + before;
                            case LEFT, CENTER, RIGHT ->
                                origin.computeIfAbsent(a.edge(), e -> (frame.height() - it.nh) / 2) + before;
                            default -> frame.height() - it.nh - margin - before;
                        };
            }
            if (c.fixed()) {
                // Not a Move HUD element: no bounds reported, no stored offset or scale.
                if (rel == null) used.put(a.edge(), before + it.nh + GAP);
                chain.placed(c.id(), x, y, it.nw, it.nh);
                it.arrange(x, y, it.nw);
                out.add(new Placement(c, it, x, y, 0, 1F));
                continue;
            }
            String key = layoutKey(c.id());
            layout.reportBounds(key, x, y, it.nw, it.nh);
            float scale = layout.pct(key) / 100F;
            int[] rect = layout.screenRect(key, frame.width(), frame.height());
            // An element the player moved clear of its slot leaves the stack: what follows closes up, as when it sat
            // alone.
            if (rel == null && !(rect != null && !overlaps(rect, x, y, it.nw, Math.round(it.nh * scale))))
                used.put(a.edge(), before + Math.round(it.nh * scale) + GAP);
            int sx = rect == null ? x : rect[0];
            int sy = rect == null ? y : rect[1];
            chain.placed(c.id(), sx, sy, it.nw, Math.round(it.nh * scale));
            it.arrange(sx, sy, it.nw);
            if (layout.mode(key) == UiLayout.CHAT && !layout.editing() && !(frame.screen() instanceof ChatScreen))
                continue;
            out.add(new Placement(c, it, sx, sy, 0, scale));
        }
        return out;
    }

    private static boolean overlaps(int[] r, int x, int y, int w, int h) {
        return r[0] < x + w && x < r[0] + r[2] && r[1] < y + h && y < r[1] + r[3];
    }

    /** The edge margin of {@code surface}: the player's HUD margin on the overlay and the toasts, a small fixed one elsewhere. */
    private static int margin(Id surface, UiFrame frame) {
        return surface.equals(UiSurface.OVERLAY) || surface.equals(UiSurface.TOAST)
                ? Math.max(0, frame.hudMargin())
                : MARGIN;
    }

    private final Set<String> warned = new HashSet<>();

    private void warnOnce(String what) {
        if (warned.add(what)) LOG.warn("ui host: {}", what);
    }

    /**
     * Resolves relative anchors for one {@link #stack} call: a vanilla part's bounds come from the frame, a contribution's
     * rectangle from where the host placed it (placed on demand when it comes later or in another phase). A cycle, a missing
     * target gives no position, so the contribution falls back to the screen edge. A hidden target, or one that draws
     * nothing, collapses to a zero-size point at its own resolved anchor (like a CSS {@code display:none} sibling), so
     * what follows it closes up.
     */
    private final class Chain {
        final UiRegistry registry;
        final Id surface;
        final UiFrame frame;
        final Map<Id, int[]> rects = new HashMap<>();
        final Set<Id> active = new HashSet<>();

        Chain(UiRegistry registry, Id surface, UiFrame frame) {
            this.registry = registry;
            this.surface = surface;
            this.frame = frame;
        }

        void placed(Id id, int x, int y, int w, int h) {
            rects.put(id, new int[] {x, y, w, h});
        }

        /** The top-left of {@code c} (size of {@code it}) at its relative anchor, or null when it has none or cannot be resolved. */
        int @Nullable [] relative(UiContribution c, UiAnchor a, int nw, int nh) {
            UiAnchor.Relative rel = a.relative();
            if (rel == null) return null;
            active.add(c.id());
            try {
                int[] t = rect(rel.target());
                if (t == null) {
                    warnOnce("no position for the target of " + c.id() + " (" + rel.target()
                            + "), using the screen edge");
                    return null;
                }
                if (rel.stacked()) return UiAnchor.stackedPlace(t, nw, nh, a.dx(), frame.width(), frame.height());
                int px = UiAnchor.pointX(rel.targetEdge(), t) + a.dx();
                int py = UiAnchor.pointY(rel.targetEdge(), t) + a.dy();
                int[] own = {0, 0, nw, nh};
                return new int[] {px - UiAnchor.pointX(a.edge(), own), py - UiAnchor.pointY(a.edge(), own)};
            } finally {
                active.remove(c.id());
            }
        }

        private int @Nullable [] rect(Id target) {
            if (VanillaPart.ALL.contains(target)) return frame.bounds(target);
            int[] done = rects.get(target);
            if (done != null) return done;
            if (active.contains(target)) {
                warnOnce("anchor cycle through " + target + ", using the screen edge");
                return null;
            }
            UiContribution c = null;
            for (UiContribution k : registry.contributions(surface)) if (k.id().equals(target)) c = k;
            // A toast may follow an overlay contribution (the stats panel): look there too.
            if (c == null && !surface.equals(UiSurface.OVERLAY))
                for (UiContribution k : registry.contributions(UiSurface.OVERLAY)) if (k.id().equals(target)) c = k;
            if (c == null) return null;
            UiNode node = registry.isVisible(c) ? node(c) : null;
            UiItem it = node == null ? null : buildSafe(c, node, frame.painter());
            int nw = it == null ? 0 : it.nw;
            int nh = it == null ? 0 : it.nh;
            UiAnchor a = anchorOf(c);
            int[] at = relative(c, a, nw, nh);
            if (at == null) {
                int margin = margin(surface, frame);
                at = new int[] {
                    a.dx()
                            + switch (a.edge()) {
                                case TOP_LEFT, LEFT, BOTTOM_LEFT -> margin;
                                case TOP, CENTER, BOTTOM -> (frame.width() - nw) / 2;
                                default -> frame.width() - nw - margin;
                            },
                    a.dy()
                            + switch (a.edge()) {
                                case TOP_LEFT, TOP, TOP_RIGHT -> margin;
                                case LEFT, CENTER, RIGHT -> (frame.height() - nh) / 2;
                                default -> frame.height() - nh - margin;
                            }
                };
            }
            if (it == null) {
                int[] gone = {at[0], at[1], 0, 0};
                rects.put(target, gone);
                return gone;
            }
            if (c.fixed()) {
                int[] r = {at[0], at[1], it.nw, it.nh};
                rects.put(target, r);
                return r;
            }
            String key = layoutKey(c.id());
            layout.reportBounds(key, at[0], at[1], it.nw, it.nh);
            int[] shown = layout.screenRect(key, frame.width(), frame.height());
            int[] r = {shown == null ? at[0] : shown[0], shown == null ? at[1] : shown[1], it.nw, it.nh};
            rects.put(target, r);
            return r;
        }
    }

    private @Nullable UiItem buildSafe(UiContribution c, UiNode node, Painter p) {
        try {
            UiItem it = UiItem.build(node, p);
            it.arrange(0, 0, it.nw);
            return it;
        } catch (RuntimeException | LinkageError e) {
            failed(c.id().toString(), e);
            return null;
        }
    }

    private static final int MIN_SIDE_H = 40;
    private static final int MIN_SIDE_W = 120;

    /** The live bounds of the vanilla part (other than the whole frame) {@code a} is anchored to, or null. */
    private static int @Nullable [] partTarget(UiFrame frame, UiAnchor a) {
        UiAnchor.Relative rel = a.relative();
        if (rel == null || rel.target().equals(VanillaPart.SCREEN) || !VanillaPart.ALL.contains(rel.target()))
            return null;
        return frame.bounds(rel.target());
    }

    /** {@code node} in a scroll region {@code room} pixels high, its offset kept in {@link #sideScrolls}. */
    private @Nullable UiItem capSide(UiContribution c, UiNode node, Painter p, int room) {
        try {
            UiItem it = UiItem.build(new UiNode.Scroll(c.id().toString(), node), p, sideScrolls);
            it.arrange(0, 0, it.nw, room);
            return it;
        } catch (RuntimeException | LinkageError e) {
            failed(c.id().toString(), e);
            return null;
        }
    }

    /** Whether {@code node} is a panel's collapsed form: an untitled panel holding only its "expand" button. */
    static boolean isCollapsedTab(UiNode node) {
        return node instanceof UiNode.Panel pn
                && pn.title() == null
                && pn.children().size() == 1
                && pn.children().get(0) instanceof UiNode.Button b
                && b.key().equals("expand");
    }

    /** The open panel's title without formatting codes (a panel with a "collapse" button), or null when {@code node} is not one. */
    private static @Nullable String openPanelTitle(UiNode node) {
        if (!(node instanceof UiNode.Panel pn) || pn.title() == null) return null;
        for (UiNode ch : pn.children())
            if (ch instanceof UiNode.Button b && b.key().equals("collapse")) {
                String t = pn.title().getString().replaceAll("§.", "").trim();
                return t.isEmpty() ? null : t;
            }
        return null;
    }

    /** Whether {@code a} asks for the bottom of the inventory's tabs area: its bottom-left corner on the area's. */
    static boolean isBottomTab(UiAnchor a) {
        return a.edge() == UiAnchor.Edge.BOTTOM_LEFT
                && a.relative() != null
                && a.relative().target().equals(VanillaPart.INVENTORY_TABS)
                && a.relative().targetEdge() == UiAnchor.Edge.BOTTOM_LEFT;
    }

    /**
     * The y of a tab {@code th} high that sticks to the bottom of the tabs area ({@code areaY}, {@code areaH}): the bottom edge on
     * the area's, or right under the tabs above ({@code nextY}) when they reach below that.
     */
    static int bottomTabY(int areaY, int areaH, int th, int nextY) {
        return Math.max(nextY, areaY + areaH - th);
    }

    /**
     * The side-panel tabs of the restyled inventory, in contribution order: one per collapsed panel, and one marked "«" for the
     * open panel (its click is the panel's own "collapse"). All have one scale (the widest label's) and one size. Empty when the
     * inventory has no tabs area or they do not fit it at {@link #MIN_TAB_SCALE}. The open panel itself is still placed beside.
     */
    private InsideTabs insideTabs(UiFrame frame, UiRegistry r, Painter p) {
        InsideTabs none = new InsideTabs(List.of(), Set.of());
        int[] area = frame.bounds(VanillaPart.INVENTORY_TABS);
        if (area == null) return none;
        List<UiContribution> cs = new ArrayList<>();
        List<UiItem> items = new ArrayList<>();
        List<Boolean> collapsed = new ArrayList<>();
        List<Boolean> bottom = new ArrayList<>();
        for (UiContribution c : r.sidePanels(frame.screen())) {
            if (!r.isVisible(c) || anchorOf(c).isFill()) continue;
            UiNode node = node(c);
            if (node == null) continue;
            boolean tab = isCollapsedTab(node);
            String title = tab ? null : openPanelTitle(node);
            if (!tab && title == null) continue;
            UiNode shown = tab
                    ? node
                    : new UiNode.Panel(
                            null, List.of(new UiNode.Button("collapse", Component.literal("§e« §f" + title))));
            UiItem it = buildSafe(c, shown, p);
            if (it == null) continue;
            cs.add(c);
            items.add(it);
            collapsed.add(tab);
            bottom.add(isBottomTab(anchorOf(c)));
        }
        if (items.isEmpty()) return none;
        int w = 0;
        int h = 0;
        for (UiItem it : items) {
            w = Math.max(w, it.nw);
            h = Math.max(h, it.nh);
        }
        float sc = Math.min(1F, (float) area[2] / w);
        int th = Math.round(h * sc);
        if (sc < MIN_TAB_SCALE || items.size() * th + (items.size() - 1) * GAP > area[3]) return none;
        List<Placement> out = new ArrayList<>();
        Set<UiContribution> placed = new HashSet<>();
        int y = area[1];
        for (int i = 0; i < items.size(); i++) {
            if (bottom.get(i)) y = bottomTabY(area[1], area[3], th, y);
            items.get(i).arrange(area[0], y, w, h);
            fillBox(items.get(i));
            Placement pl = new Placement(cs.get(i), items.get(i), area[0], y, 0, sc);
            out.add(pl);
            if (collapsed.get(i)) placed.add(cs.get(i));
            y += th + GAP;
        }
        return new InsideTabs(out, placed);
    }

    /** The one button of a tab's box grown to the box's whole inner width and height. */
    static void fillBox(UiItem box) {
        if (box.kids.size() != 1 || !(box.node instanceof UiNode.Panel)) return;
        UiItem k = box.kids.get(0);
        int pad = ((UiNode.Panel) box.node).bare() ? 0 : UiItem.PAD;
        k.w = Math.max(k.w, box.w - 2 * pad);
        k.h = Math.max(k.h, box.h - 2 * pad);
    }

    /** The side panels of {@code frame.screen()}: docked left or right of the container, collapsed to a tab when they do not fit. */
    List<Placement> side(UiFrame frame) {
        UiRegistry r = registry;
        List<Placement> out = new ArrayList<>();
        if (r == null) return out;
        int usedLeft = 0;
        int usedRight = 0;
        Painter p = frame.painter();
        if (sideWidthsScreen != frame.screen()) {
            sideWidths.clear();
            sideWidthsScreen = frame.screen();
        }
        List<Placement> layers = new ArrayList<>();
        InsideTabs inside = insideTabs(frame, r, p);
        out.addAll(inside.placements());
        for (UiContribution c : r.sidePanels(frame.screen())) {
            if (!r.isVisible(c)) continue;
            if (inside.collapsed().contains(c)) continue; // a collapsed tab already placed in the inventory's tabs area
            UiNode node = node(c);
            if (node == null) continue;
            UiItem it = buildSafe(c, node, p);
            if (it == null) continue;
            UiAnchor a = anchorOf(c);
            if (a.isFill()) {
                // A frame layer: over the whole frame, never docked or collapsed, drawn after the docked panels.
                it.arrange(0, 0, it.nw);
                layers.add(new Placement(c, it, 0, 0, 0));
                continue;
            }
            boolean left = switch (a.edge()) {
                case TOP_LEFT, LEFT, BOTTOM_LEFT -> true;
                default -> false;
            };
            int[] part = partTarget(frame, a);
            if (part != null) {
                // Anchored to a vanilla part's area (a dialog's body): placed there, not docked, capped to the area.
                int py = UiAnchor.pointY(a.relative().targetEdge(), part)
                        + a.dy()
                        - UiAnchor.pointY(a.edge(), new int[] {0, 0, it.nw, it.nh});
                int pRoom = Math.min(frame.height() - Math.max(0, frame.hudMargin()) - py, part[1] + part[3] - py);
                if (it.nh > pRoom && pRoom >= MIN_SIDE_H) {
                    UiItem capped = capSide(c, node, p, pRoom);
                    if (capped != null) it = capped;
                }
                int px = UiAnchor.pointX(a.relative().targetEdge(), part)
                        + a.dx()
                        - UiAnchor.pointX(a.edge(), new int[] {0, 0, it.nw, it.nh});
                px = Math.max(0, Math.min(frame.width() - it.nw, px));
                it.arrange(px, py, it.nw, it.node instanceof UiNode.Scroll ? it.h : -1);
                out.add(new Placement(c, it, px, py, 0));
                continue;
            }
            int used = left ? usedLeft : usedRight;
            int y = frame.containerY() + used + a.dy();
            int room = frame.height() - Math.max(0, frame.hudMargin()) - y;
            if (it.nh > room && room >= MIN_SIDE_H) {
                // Taller than the frame: clipped to the room under its top and scrolled with the wheel.
                UiItem capped = capSide(c, node, p, room);
                if (capped != null) it = capped;
            }
            fitWidth(c, node, it, frame, left, a.dx());
            int x = (left
                            ? frame.containerX() - DOCK_GAP - it.nw
                            : frame.containerX() + frame.containerWidth() + DOCK_GAP)
                    + a.dx();
            boolean fits = x >= 0 && x + it.nw <= frame.width();
            if (!fits && left) {
                // No room on the left: the other side of the frame, never over it.
                int rx = frame.containerX() + frame.containerWidth() + DOCK_GAP + a.dx();
                if (rx >= 0 && rx + it.nw <= frame.width()) {
                    left = false;
                    x = rx;
                    fits = true;
                }
            } else if (!fits) {
                // No room on the right: the left of the frame, under what is docked there already.
                int lx = frame.containerX() - DOCK_GAP - it.nw - a.dx();
                if (lx >= 0) {
                    left = true;
                    used = usedLeft;
                    y = frame.containerY() + used + a.dy();
                    x = lx;
                    fits = true;
                }
            }
            int height = fits ? it.nh : UiItem.ROW + 4;
            if (left) usedLeft = used + height + GAP;
            else usedRight = used + height + GAP;
            if (fits) {
                it.arrange(x, y, it.nw, it.h > 0 && it.node instanceof UiNode.Scroll ? it.h : -1);
                out.add(new Placement(c, it, x, y, 0));
            } else {
                int tabX = left ? 0 : frame.width() - TAB_W;
                int px = Math.max(0, Math.min(frame.width() - it.nw, left ? 0 : frame.width() - it.nw));
                it.arrange(px, y, it.nw, it.h > 0 && it.node instanceof UiNode.Scroll ? it.h : -1);
                out.add(new Placement(c, it, tabX, y, TAB_W));
            }
        }
        out.addAll(layers);
        return out;
    }

    /**
     * Keeps a docked panel's width stable and inside the room beside the container: at least as wide as it has been on this
     * screen, at most the room (longer rows end in an ellipsis). It never moves over the container because a row was long.
     */
    private void fitWidth(UiContribution c, UiNode node, UiItem it, UiFrame frame, boolean left, int dx) {
        if (isCollapsedTab(node)) {
            sideWidths.remove(c.id());
            return;
        }
        int room = left
                ? frame.containerX() - PanelLayout.DOCK_GAP - PanelLayout.EDGE - dx
                : PanelLayout.sideWidth(frame.width(), frame.containerX() + frame.containerWidth() + dx);
        if (room < MIN_SIDE_W) return; // a tiny window: the panel falls back to a tab
        int w = Math.min(room, Math.max(it.nw, sideWidths.getOrDefault(c.id(), 0)));
        sideWidths.put(c.id(), w);
        it.nw = w;
    }

    // ---- input

    private List<Placement> interactive(UiFrame frame) {
        List<Placement> all = new ArrayList<>();
        all.addAll(side(frame));
        all.addAll(underScreen(frame, stack(UiSurface.OVERLAY, frame)));
        return all;
    }

    /** The point as the panel's own (unscaled) coordinates: a panel scaled about its corner is hit where it is drawn. */
    private static double unscaled(double v, int origin, float scale) {
        return origin + (v - origin) / scale;
    }

    /** Whether a press on {@code hit} (null: the background) of {@code pl} is not the contribution's: it has no input and no field or button was hit. */
    private static boolean displayOnly(Placement pl, @Nullable UiItem hit) {
        if (pl.c().input() != UiInput.NONE) return false;
        return hit == null || hit.node instanceof UiNode.Canvas;
    }

    @Override
    public boolean mouseClicked(UiFrame frame, double x, double y, int button) {
        boolean used = clicked(frame, x, y, button);
        int bit = button >= 0 && button < 31 ? 1 << button : 0;
        pressed = used ? pressed | bit : pressed & ~bit;
        return used;
    }

    private boolean clicked(UiFrame frame, double x, double y, int button) {
        List<Placement> all = interactive(frame);
        drag = null;
        for (int i = all.size() - 1; i >= 0; i--) {
            Placement pl = all.get(i);
            if (pl.onTab(x, y)) {
                if (!expanded.remove(pl.c().id())) expanded.add(pl.c().id());
                return true;
            }
            if (pl.tab() > 0 && !expanded.contains(pl.c().id())) continue;
            double px = unscaled(x, pl.x(), pl.scale());
            double py = unscaled(y, pl.y(), pl.scale());
            UiItem hit = pl.item().hit(px, py);
            // A contribution without input is display-only where nothing interactive was hit (its background or a
            // canvas):
            // the click goes on to the screen under it, so a HUD canvas covering the frame never eats a click.
            if (displayOnly(pl, hit)) continue;
            if (hit == null) {
                if (!pl.inside(x, y)) continue;
                focus = null; // a click on a panel's background reaches no handler, but the panel keeps it
                return true;
            }
            String key = hit.key();
            if (hit.node instanceof UiNode.Field f) focus = new Focus(pl.c(), f);
            else focus = null;
            boolean canvas = hit.node instanceof UiNode.Canvas;
            double lx = canvas ? px - hit.x : 0;
            double ly = canvas ? py - hit.y : 0;
            boolean used = guarded(pl.c(), () -> pl.c().input().click(key, lx, ly, button));
            if (canvas && used) drag = new Drag(pl.c(), key, hit.x, hit.y, pl.scale(), pl.x(), pl.y());
            return true;
        }
        focus = null;
        return false;
    }

    @Override
    public boolean mouseDragged(UiFrame frame, double x, double y, int button, double dx, double dy) {
        Drag d = drag;
        if (d == null) return false;
        double lx = unscaled(x, d.px(), d.scale()) - d.ox();
        double ly = unscaled(y, d.py(), d.scale()) - d.oy();
        return guarded(
                d.owner(), () -> d.owner().input().drag(d.key(), lx, ly, button, dx / d.scale(), dy / d.scale()));
    }

    @Override
    public boolean mouseReleased(UiFrame frame, double x, double y, int button) {
        boolean was = drag != null;
        drag = null;
        int bit = button >= 0 && button < 31 ? 1 << button : 0;
        boolean swallow = (pressed & bit) != 0; // the release of a press the host took is not the screen's either
        pressed &= ~bit;
        return was || swallow;
    }

    /**
     * The focused field when its contribution is still placed on {@code frame}, else null with the focus dropped: a field
     * kept focused across a replaced screen of the same kind (a DR dialog after a roll) still types, but one whose panel is
     * gone (another screen) never swallows keys.
     */
    private @Nullable Focus liveFocus(UiFrame frame) {
        Focus f = focus;
        if (f == null) return null;
        for (Placement pl : interactive(frame)) if (pl.c().id().equals(f.owner().id())) return f;
        focus = null;
        return null;
    }

    @Override
    public boolean keyPressed(UiFrame frame, int keyCode, int modifiers) {
        Focus f = liveFocus(frame);
        if (f == null) return false;
        String key = f.field().key();
        if (keyCode == InputConstants.KEY_ESCAPE) { // escape leaves the field
            focus = null;
        } else if (keyCode == InputConstants.KEY_BACKSPACE) { // backspace
            String t = f.field().state().text();
            if (!t.isEmpty()) f.field().state().set(t.substring(0, t.offsetByCodePoints(t.length(), -1)));
        } else {
            guarded(f.owner(), () -> f.owner().input().key(key, keyCode, modifiers));
        }
        return true;
    }

    @Override
    public boolean charTyped(UiFrame frame, int codePoint) {
        Focus f = liveFocus(frame);
        if (f == null) return false;
        String key = f.field().key();
        f.field().state().set(f.field().state().text() + new String(Character.toChars(codePoint)));
        guarded(f.owner(), () -> f.owner().input().typed(key, codePoint));
        return true;
    }

    @Override
    public boolean mouseScrolled(UiFrame frame, double x, double y, double amount) {
        List<Placement> all = interactive(frame);
        for (int i = all.size() - 1; i >= 0; i--) {
            Placement pl = all.get(i);
            if (pl.tab() > 0 && !expanded.contains(pl.c().id())) continue;
            double px = unscaled(x, pl.x(), pl.scale());
            double py = unscaled(y, pl.y(), pl.scale());
            UiItem hit = pl.item().hit(px, py);
            if (displayOnly(pl, hit)) continue;
            if (scrollSide(pl, px, py, amount)) return true;
            if (hit == null) {
                // The wheel over a panel's background goes to the contribution (a list scrolls anywhere over its
                // panel).
                if (!pl.inside(x, y)) continue;
                if (guarded(pl.c(), () -> pl.c().input().scroll("", 0, 0, amount))) return true;
                continue;
            }
            double lx = hit.node instanceof UiNode.Canvas ? px - hit.x : 0;
            double ly = hit.node instanceof UiNode.Canvas ? py - hit.y : 0;
            String key = hit.key();
            // A contribution that does not take the wheel leaves it to the panels under it (a layer over a docked
            // panel).
            if (guarded(pl.c(), () -> pl.c().input().scroll(key, lx, ly, amount))) return true;
        }
        return false;
    }

    /** The wheel over a capped side panel (the contribution's own scrolling comes first). */
    private boolean scrollSide(Placement pl, double px, double py, double amount) {
        if (!(pl.item().node instanceof UiNode.Scroll n) || !pl.item().contains(px, py)) return false;
        if (guarded(pl.c(), () -> pl.c().input().scroll(n.key(), 0, 0, amount))) return true;
        UiItem r = pl.item();
        int next = r.scroll - (int) Math.signum(amount) * 20;
        sideScrolls.put(n.key(), Math.max(0, Math.min(r.maxScroll, next)));
        return true;
    }

    private static boolean guarded(UiContribution c, java.util.function.BooleanSupplier body) {
        try {
            return body.getAsBoolean();
        } catch (RuntimeException | LinkageError e) {
            failed(c.id() + " input", e);
            return false;
        }
    }

    // ---- layout

    @Override
    public void move(Id contribution, UiAnchor anchor) {
        moved.put(contribution, anchor);
        restored.add(contribution);
        layout.saveAnchor(contribution.toString(), anchor);
        UiRegistry r = registry;
        if (r != null) r.layoutChanged(contribution);
    }

    @Override
    public UiLayout layout() {
        return layout;
    }

    @Override
    public Screen layoutEditor(Screen parent) {
        return new LayoutEditorScreen(parent, layout, key -> publish(key, false), key -> publish(key, true));
    }

    /**
     * The key a contribution's offset, scale and visibility mode are stored under. A DRT HUD element ({@code drtcompanion:hud/<name>})
     * keeps the key it had as a legacy element ({@code <name>}, the {@code hud_offsets} / {@code hud_layout*} keys), so a player's
     * saved layout survives the move onto the contract; any other contribution uses its id.
     */
    static String layoutKey(Id id) {
        if (Id.OFFICIAL.equals(id.namespace()) && id.path().startsWith("hud/")) {
            String name = id.path().substring(4);
            if (HudLayoutStore.LEGACY.contains(name)) return name;
        }
        return id.toString();
    }

    /** Tells the mod a contribution (not a legacy element) was moved or scaled: {@code UiLayoutChanged} / {@code UiScaleChanged}. */
    void publish(String key, boolean scale) {
        UiRegistry r = registry;
        if (r == null) return;
        for (Id surface : UiSurface.ALL)
            for (UiContribution c : r.contributions(surface))
                if (layoutKey(c.id()).equals(key)) {
                    if (scale) r.scaleChanged(c.id());
                    else r.layoutChanged(c.id());
                    return;
                }
    }

    @Override
    public UiScreen session(UiContribution contribution) {
        return new ScreenSession(contribution, registry);
    }

    @Override
    public Screen screen(UiContribution contribution, @Nullable Screen parent) {
        return new HostScreen(
                new ScreenSession(contribution, registry),
                parent != null ? parent : Minecraft.getInstance().gui.screen());
    }

    @Override
    public void openLayoutEditor() {
        Minecraft mc = Minecraft.getInstance();
        Screen from = mc.gui.screen();
        mc.gui.setScreen(layoutEditor(from));
    }
}
