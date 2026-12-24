package com.drtheory.companion.api.v0.ui;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.api.v0.HudPhase;
import com.drtheory.companion.core.id.Id;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * The conformance kit of {@link UiHost}: plain Java (no test framework), so any host's tests can call {@link #check} and
 * assert the list is empty. It drives the host with fake surfaces and a recording {@link Painter} that it ships itself, and
 * checks that: every surface is accepted; contributions are drawn in order; invisible ones are not drawn; a throwing model or
 * canvas is isolated; input reaches the right component key; a canvas gets local coordinates, a clip of its size and its own
 * painter; {@code UiLayoutChanged} is published when a contribution is moved. Experimental (API v0).
 */
public final class UiHostConformance {

    private static final ColourToken INK = ColourToken.of(Id.of("ui_conformance"), "ink", -1);
    private static final int W = 320;
    private static final int H = 240;

    private UiHostConformance() {}

    /** Runs every check against a fresh host from {@code factory} each; returns the failures (empty: the host conforms). */
    public static List<String> check(Supplier<UiHost> factory) {
        List<String> out = new ArrayList<>();
        run(out, "surfaces", () -> surfaces(factory.get(), out));
        run(out, "order", () -> order(factory.get(), out));
        run(out, "visibility", () -> visibility(factory.get(), out));
        run(out, "isolation", () -> isolation(factory.get(), out));
        run(out, "input", () -> input(factory.get(), out));
        run(out, "canvas", () -> canvas(factory.get(), out));
        run(out, "canvas_mouse", () -> canvasMouse(factory.get(), factory.get(), out));
        run(out, "layout", () -> layout(factory.get(), out));
        run(out, "phase", () -> phase(factory.get(), out));
        run(out, "drag", () -> drag(factory.get(), out));
        run(out, "release", () -> release(factory.get(), out));
        run(out, "background", () -> background(factory.get(), out));
        run(out, "display_only", () -> displayOnly(factory.get(), out));
        run(out, "fill", () -> fill(factory.get(), out));
        run(out, "side_fill", () -> sideFill(factory.get(), out));
        run(out, "background_scroll", () -> backgroundScroll(factory.get(), out));
        run(out, "world", () -> world(factory.get(), out));
        run(out, "relative", () -> relative(factory.get(), out));
        run(out, "margin", () -> margin(factory.get(), out));
        run(out, "stacked", () -> stacked(factory.get(), out));
        run(out, "hidden_under_screen", () -> hiddenUnderScreen(factory.get(), out));
        run(out, "editing_flag", () -> editingFlag(factory.get(), out));
        run(out, "mode", () -> mode(factory.get(), out));
        run(out, "dynamic_anchor", () -> dynamicAnchor(factory.get(), out));
        run(out, "screen_open", () -> screenOpen(factory.get(), out));
        run(out, "screen_stack", () -> screenStack(factory.get(), out));
        run(out, "screen_list", () -> screenList(factory.get(), out));
        run(out, "screen_choice", () -> screenChoice(factory.get(), out));
        run(out, "screen_release", () -> screenRelease(factory.get(), out));
        run(out, "screen_typed_unfocused", () -> screenTypedUnfocused(factory.get(), out));
        run(out, "screen_full_window", () -> screenFullWindow(factory.get(), out));
        run(out, "screen_list_canvas_rows", () -> screenListCanvasRows(factory.get(), out));
        run(out, "screen_list_keys", () -> screenListKeys(factory.get(), out));
        run(out, "screen_tabs", () -> screenTabs(factory.get(), out));
        run(out, "screen_footer", () -> screenFooter(factory.get(), out));
        return out;
    }

    private static void run(List<String> out, String name, Runnable check) {
        try {
            check.run();
        } catch (Throwable t) {
            out.add(name + ": threw " + t);
        }
    }

    // ---- the checks

    private static void surfaces(UiHost host, List<String> out) {
        Fixture f = new Fixture(host);
        for (Id surface : UiSurface.ALL) {
            Id id = Id.of(
                    "ui_conformance",
                    "s_" + surface.path().substring(surface.path().indexOf('/') + 1));
            f.registry.add(
                    surface.equals(UiSurface.SLOT)
                            ? UiContribution.slot(id, 0, s -> label("mark:" + id.path()))
                            : UiContribution.of(
                                    id,
                                    surface,
                                    UiAnchor.at(UiAnchor.Edge.TOP_LEFT),
                                    0,
                                    () -> label("mark:" + id.path())));
        }
        host.bind(f.registry);
        for (Id phase : HudPhase.ORDER) host.renderOverlay(phase, f.frame());
        host.renderScreenSide(f.frame());
        host.renderSlot(f.frame(), new UiSlot(0, Id.of("ui_conformance", "item"), 1), 10, 10);
        host.renderWorld(f.frame());
        host.renderToasts(f.frame());
        if (!f.log.text().contains("mark:ui_conformance/s_overlay"))
            out.add("surfaces: an OVERLAY contribution was not drawn");
    }

    private static void order(UiHost host, List<String> out) {
        Fixture f = new Fixture(host);
        f.registry.add(overlay("late", 20, () -> label("mark:late")));
        f.registry.add(overlay("early", 10, () -> label("mark:early")));
        host.bind(f.registry);
        f.drawOverlay();
        String t = f.log.text();
        int early = t.indexOf("mark:early");
        int late = t.indexOf("mark:late");
        if (early < 0 || late < 0) out.add("order: a contribution was not drawn");
        else if (early > late) out.add("order: the contribution of order 10 was drawn after the one of order 20");
    }

    private static void visibility(UiHost host, List<String> out) {
        Fixture f = new Fixture(host);
        UiContribution hidden = overlay("hidden", 0, () -> label("mark:hidden"));
        f.registry.add(hidden);
        f.registry.add(overlay("shown", 1, () -> label("mark:shown")));
        f.registry.hide(hidden);
        host.bind(f.registry);
        f.drawOverlay();
        String t = f.log.text();
        if (t.contains("mark:hidden")) out.add("visibility: an invisible contribution was drawn");
        if (!t.contains("mark:shown")) out.add("visibility: a visible contribution was not drawn");
    }

    private static void isolation(UiHost host, List<String> out) {
        Fixture f = new Fixture(host);
        f.registry.add(overlay("boom_model", 0, () -> {
            throw new IllegalStateException("model boom");
        }));
        f.registry.add(overlay(
                "boom_canvas",
                1,
                () -> new UiNode.Canvas("c", 20, 20, (p, w, h, t) -> {
                    throw new IllegalStateException("canvas boom");
                })));
        f.registry.add(overlay("ok", 2, () -> label("mark:ok")));
        host.bind(f.registry);
        try {
            f.drawOverlay();
        } catch (RuntimeException e) {
            out.add("isolation: a throwing model or canvas escaped the host: " + e);
        }
        if (!f.log.text().contains("mark:ok"))
            out.add("isolation: the contribution after a throwing one was not drawn");
    }

    private static void input(UiHost host, List<String> out) {
        Fixture f = new Fixture(host);
        List<String> clicks = new ArrayList<>();
        UiInput handlers = new UiInput() {
            @Override
            public boolean click(String key, double x, double y, int button) {
                clicks.add(key);
                return true;
            }
        };
        f.registry.add(UiContribution.of(
                        Id.of("ui_conformance", "buttons"),
                        UiSurface.OVERLAY,
                        UiAnchor.at(UiAnchor.Edge.TOP_LEFT),
                        0,
                        () -> new UiNode.Panel(
                                null,
                                List.of(
                                        new UiNode.Button("first", Component.literal("one")),
                                        new UiNode.Button("second", Component.literal("two")))))
                .withInput(handlers));
        host.bind(f.registry);
        f.drawOverlay();
        Set<String> reached = new HashSet<>();
        for (int y = 0; y < H; y += 2) {
            for (int x = 0; x < W; x += 2) {
                clicks.clear();
                host.mouseClicked(f.frame(), x, y, 0);
                reached.addAll(clicks);
            }
        }
        if (!reached.contains("first")) out.add("input: a click never reached the component key 'first'");
        if (!reached.contains("second")) out.add("input: a click never reached the component key 'second'");
        if (!reached.stream().allMatch(k -> k.equals("first") || k.equals("second")))
            out.add("input: a click reached a key no component has: " + reached);
    }

    private static void canvas(UiHost host, List<String> out) {
        Fixture f = new Fixture(host);
        int cw = 40;
        int ch = 30;
        List<String> seen = new ArrayList<>();
        List<double[]> local = new ArrayList<>();
        UiInput handlers = new UiInput() {
            @Override
            public boolean click(String key, double x, double y, int button) {
                if (key.equals("canvas")) local.add(new double[] {x, y});
                return true;
            }
        };
        f.registry.add(UiContribution.of(
                        Id.of("ui_conformance", "canvas"),
                        UiSurface.OVERLAY,
                        UiAnchor.at(UiAnchor.Edge.CENTER),
                        0,
                        () -> new UiNode.Canvas("canvas", cw, ch, (p, w, h, t) -> {
                            if (w != cw || h != ch) seen.add("size " + w + "x" + h);
                            if (!(p instanceof RecordingPainter rp)) {
                                seen.add("a painter that is not the one the frame offers");
                                return;
                            }
                            if (rp.depth == 0) seen.add("the root painter instead of a region");
                            if (rp.clipW != cw || rp.clipH != ch) seen.add("clip " + rp.clipW + "x" + rp.clipH);
                            p.fill(0, 0, 1, 1, INK);
                        }))
                .withInput(handlers));
        host.bind(f.registry);
        f.drawOverlay();
        for (String s : seen) out.add("canvas: it was given " + s + " instead of a region of its own size");
        if (f.log.ops.stream().noneMatch(o -> o.startsWith("fill "))) out.add("canvas: the canvas was not drawn");
        for (int y = 0; y < H; y += 2) for (int x = 0; x < W; x += 2) host.mouseClicked(f.frame(), x, y, 0);
        if (local.isEmpty()) out.add("canvas: no click reached the canvas key");
        for (double[] p : local)
            if (p[0] < 0 || p[0] >= cw || p[1] < 0 || p[1] >= ch) {
                out.add("canvas: a click reached it in non-local coordinates (" + p[0] + ", " + p[1] + ")");
                break;
            }
    }

    /** A canvas on a screen gets the mouse in its own coordinates; a canvas in the game HUD (no mouse) gets {@link CanvasDraw#OUTSIDE}. */
    private static void canvasMouse(UiHost screenHost, UiHost hudHost, List<String> out) {
        int[][] seen = {null};
        Fixture f = new Fixture(screenHost);
        f.registry.add(UiContribution.of(
                Id.of("ui_conformance", "mouse"),
                UiSurface.SCREEN_SIDE,
                UiAnchor.fill(),
                0,
                () -> new UiNode.Canvas(
                        "all", W, H, CanvasDraw.hover((p, w, h, t, mx, my) -> seen[0] = new int[] {mx, my}))));
        screenHost.bind(f.registry);
        screenHost.renderScreenSide(f.frame(5, 7));
        if (seen[0] == null) out.add("canvas_mouse: the screen canvas was not drawn");
        else if (seen[0][0] != 5 || seen[0][1] != 7)
            out.add("canvas_mouse: a screen canvas got the mouse " + seen[0][0] + "," + seen[0][1] + " instead of 5,7");
        int[][] hud = {null};
        Fixture g = new Fixture(hudHost);
        g.registry.add(UiContribution.of(
                Id.of("ui_conformance", "mouse_hud"),
                UiSurface.OVERLAY,
                UiAnchor.at(UiAnchor.Edge.TOP_LEFT),
                0,
                () -> new UiNode.Canvas(
                        "hud", W, H, CanvasDraw.hover((p, w, h, t, mx, my) -> hud[0] = new int[] {mx, my}))));
        hudHost.bind(g.registry);
        for (Id phase : HudPhase.ORDER) hudHost.renderOverlay(phase, g.frame(5, 7));
        if (hud[0] == null) out.add("canvas_mouse: the HUD canvas was not drawn");
        else if (hud[0][0] != CanvasDraw.OUTSIDE || hud[0][1] != CanvasDraw.OUTSIDE)
            out.add("canvas_mouse: a HUD canvas got a mouse position instead of OUTSIDE");
    }

    private static void layout(UiHost host, List<String> out) {
        Fixture f = new Fixture(host);
        UiContribution c = overlay("moved", 0, () -> label("mark:moved"));
        f.registry.add(c);
        host.bind(f.registry);
        host.move(c.id(), new UiAnchor(UiAnchor.Edge.BOTTOM_RIGHT, -4, -4));
        if (!f.registry.layoutChanged.contains(c.id()))
            out.add("layout: moving a contribution did not publish UiLayoutChanged");
    }

    private static void phase(UiHost host, List<String> out) {
        Fixture f = new Fixture(host);
        Id first = HudPhase.ORDER.get(0);
        Id last = HudPhase.ORDER.get(HudPhase.ORDER.size() - 1);
        f.registry.add(overlay("early", 0, () -> label("mark:early")).inPhase(first));
        f.registry.add(overlay("late", 0, () -> label("mark:late")).inPhase(last));
        f.registry.add(overlay("plain", 0, () -> label("mark:plain")));
        host.bind(f.registry);
        host.renderOverlay(first, f.frame());
        String atFirst = f.log.text();
        f.log.ops.clear();
        host.renderOverlay(last, f.frame());
        String atLast = f.log.text();
        if (!atFirst.contains("mark:early")) out.add("phase: a contribution was not drawn in its own phase");
        if (atFirst.contains("mark:late")) out.add("phase: a contribution was drawn before its phase");
        if (!atLast.contains("mark:late")) out.add("phase: a late contribution was not drawn in its own phase");
        if (atLast.contains("mark:early")) out.add("phase: a contribution was drawn again in a later phase");
        f.log.ops.clear();
        host.renderOverlay(HudPhase.PANELS, f.frame());
        if (!f.log.text().contains("mark:plain") && !first.equals(HudPhase.PANELS) && !last.equals(HudPhase.PANELS))
            out.add("phase: a contribution with no phase was not drawn in PANELS");
    }

    private static void drag(UiHost host, List<String> out) {
        Fixture f = new Fixture(host);
        int cw = 40;
        int ch = 30;
        List<double[]> clicks = new ArrayList<>();
        List<double[]> drags = new ArrayList<>();
        UiInput handlers = new UiInput() {
            @Override
            public boolean click(String key, double x, double y, int button) {
                if (key.equals("canvas")) clicks.add(new double[] {x, y});
                return true;
            }

            @Override
            public boolean drag(String key, double x, double y, int button, double dx, double dy) {
                if (key.equals("canvas")) drags.add(new double[] {x, y, dx, dy});
                return true;
            }
        };
        f.registry.add(UiContribution.of(
                        Id.of("ui_conformance", "dragged"),
                        UiSurface.OVERLAY,
                        UiAnchor.at(UiAnchor.Edge.CENTER),
                        0,
                        () -> new UiNode.Canvas("canvas", cw, ch, (p, w, h, t) -> p.fill(0, 0, 1, 1, INK)))
                .withInput(handlers));
        host.bind(f.registry);
        f.drawOverlay();
        int hx = -1;
        int hy = -1;
        for (int y = 0; y < H && hx < 0; y += 2)
            for (int x = 0; x < W && hx < 0; x += 2)
                if (host.mouseClicked(f.frame(), x, y, 0)) {
                    hx = x;
                    hy = y;
                }
        if (hx < 0 || clicks.isEmpty()) {
            out.add("drag: no click reached the canvas");
            return;
        }
        double[] at = clicks.get(clicks.size() - 1);
        host.mouseDragged(f.frame(), hx + 1, hy + 1, 0, 1, 1);
        if (drags.isEmpty()) {
            out.add("drag: a drag after a press on a canvas never reached UiInput.drag");
        } else {
            double[] d = drags.get(0);
            if (Math.abs(d[0] - (at[0] + 1)) > 0.5 || Math.abs(d[1] - (at[1] + 1)) > 0.5)
                out.add("drag: the drag reached the canvas in non-local coordinates (" + d[0] + ", " + d[1] + ")");
            if (Math.abs(d[2] - 1) > 0.01 || Math.abs(d[3] - 1) > 0.01)
                out.add("drag: the drag's movement was not passed on (" + d[2] + ", " + d[3] + ")");
        }
        host.mouseReleased(f.frame(), hx + 1, hy + 1, 0);
        drags.clear();
        host.mouseDragged(f.frame(), hx + 2, hy + 2, 0, 1, 1);
        if (!drags.isEmpty()) out.add("drag: a drag after the release still reached the canvas");
    }

    /**
     * The release of a press the host consumed is consumed too (with a stack on the cursor the game turns a release that
     * reaches the screen into a click outside the container and throws the stack); the release of a press it did not take
     * is the screen's.
     */
    private static void release(UiHost host, List<String> out) {
        Fixture f = new Fixture(host);
        f.registry.add(UiContribution.of(
                        Id.of("ui_conformance", "released"),
                        UiSurface.OVERLAY,
                        UiAnchor.at(UiAnchor.Edge.TOP_LEFT),
                        0,
                        () -> new UiNode.Panel(null, List.of(new UiNode.Button("b", Component.literal("button")))))
                .withInput(new UiInput() {
                    @Override
                    public boolean click(String key, double x, double y, int button) {
                        return true;
                    }
                }));
        host.bind(f.registry);
        f.drawOverlay();
        int hx = -1;
        int hy = -1;
        for (int y = 0; y < H && hx < 0; y += 2)
            for (int x = 0; x < W && hx < 0; x += 2)
                if (host.mouseClicked(f.frame(), x, y, 1)) {
                    hx = x;
                    hy = y;
                }
        if (hx < 0) {
            out.add("release: no press reached the button");
            return;
        }
        if (!host.mouseReleased(f.frame(), hx, hy, 1))
            out.add("release: the release of a consumed press was not consumed");
        if (host.mouseReleased(f.frame(), hx, hy, 1)) out.add("release: a release was consumed twice");
        if (host.mouseClicked(f.frame(), W - 1, H - 1, 0)) return; // no free corner to test the miss against
        if (host.mouseReleased(f.frame(), W - 1, H - 1, 0))
            out.add("release: the release of a press on nothing was consumed");
    }

    /** A contribution without input ({@link UiInput#NONE}) is display-only: even one covering the frame takes no click or scroll. */
    private static void displayOnly(UiHost host, List<String> out) {
        Fixture f = new Fixture(host);
        f.registry.add(UiContribution.of(
                Id.of("ui_conformance", "display_only"),
                UiSurface.OVERLAY,
                UiAnchor.at(UiAnchor.Edge.TOP_LEFT),
                0,
                () -> new UiNode.Canvas("all", W, H, (p, w, h, t) -> p.fill(0, 0, 1, 1, INK))));
        host.bind(f.registry);
        f.drawOverlay();
        for (int y = 1; y < H; y += 17)
            for (int x = 1; x < W; x += 23) {
                if (host.mouseClicked(f.frame(), x, y, 0)) {
                    out.add("display_only: a contribution without input took a click at " + x + "," + y);
                    return;
                }
                if (host.mouseScrolled(f.frame(), x, y, 1)) {
                    out.add("display_only: a contribution without input took a scroll at " + x + "," + y);
                    return;
                }
            }
    }

    /** A {@link UiAnchor#fill()} contribution sits at the frame's corner even when other top-left contributions stack there. */
    private static void fill(UiHost host, List<String> out) {
        Fixture f = new Fixture(host);
        f.registry.add(UiContribution.of(
                Id.of("ui_conformance", "stacked"),
                UiSurface.OVERLAY,
                UiAnchor.at(UiAnchor.Edge.TOP_LEFT),
                0,
                () -> UiNode.Title.of("mark:stacked")));
        f.registry.add(UiContribution.of(
                Id.of("ui_conformance", "filled"),
                UiSurface.OVERLAY,
                UiAnchor.fill(),
                1,
                () -> new UiNode.Canvas(
                        "all", W, H, (p, w, h, t) -> p.text(Component.literal("mark:fill"), 0, 0, INK))));
        host.bind(f.registry);
        f.drawOverlay();
        int[] at = textAt(f, "mark:fill");
        if (at == null) out.add("fill: a fill() contribution was not drawn");
        else if (at[0] != 0 || at[1] != 0)
            out.add("fill: a fill() contribution was drawn at " + at[0] + "," + at[1] + ", not at the frame's corner");
    }

    /**
     * A SCREEN_SIDE {@link UiAnchor#fill()} contribution is a frame layer: it sits at the frame's corner, is drawn after the
     * docked panels (whatever their order) and, without input, takes no click.
     */
    private static void sideFill(UiHost host, List<String> out) {
        Fixture f = new Fixture(host);
        f.registry.add(UiContribution.of(
                Id.of("ui_conformance", "layer"),
                UiSurface.SCREEN_SIDE,
                UiAnchor.fill(),
                0,
                () -> new UiNode.Canvas(
                        "all", W, H, (p, w, h, t) -> p.text(Component.literal("mark:layer"), 0, 0, INK))));
        f.registry.add(UiContribution.of(
                Id.of("ui_conformance", "docked"),
                UiSurface.SCREEN_SIDE,
                UiAnchor.at(UiAnchor.Edge.TOP_RIGHT),
                1,
                () -> label("mark:docked")));
        host.bind(f.registry);
        host.renderScreenSide(f.frame());
        int[] at = textAt(f, "mark:layer");
        if (at == null) {
            out.add("side_fill: a SCREEN_SIDE fill() contribution was not drawn");
            return;
        }
        if (at[0] != 0 || at[1] != 0)
            out.add("side_fill: the layer was drawn at " + at[0] + "," + at[1] + ", not at the frame's corner");
        String t = f.log.text();
        if (t.indexOf("mark:layer") < t.indexOf("mark:docked"))
            out.add("side_fill: the layer was drawn before the docked panels");
        for (int y = 1; y < H; y += 17)
            for (int x = 1; x < W; x += 23)
                if (host.mouseClicked(f.frame(), x, y, 0)) {
                    out.add("side_fill: a layer without input took a click at " + x + "," + y);
                    return;
                }
    }

    /** The wheel over a panel's background reaches its input with the empty key; a contribution without input never gets it. */
    private static void backgroundScroll(UiHost host, List<String> out) {
        Fixture f = new Fixture(host);
        List<String> keys = new ArrayList<>();
        UiInput handlers = new UiInput() {
            @Override
            public boolean scroll(String key, double x, double y, double amount) {
                keys.add(key);
                return true;
            }
        };
        f.registry.add(UiContribution.of(
                        Id.of("ui_conformance", "scrolled"),
                        UiSurface.OVERLAY,
                        UiAnchor.at(UiAnchor.Edge.TOP_LEFT),
                        0,
                        () -> new UiNode.Panel(
                                null,
                                List.of(
                                        UiNode.Title.of("a rather long panel title"),
                                        new UiNode.Button("only", Component.literal("go")))))
                .withInput(handlers));
        host.bind(f.registry);
        f.drawOverlay();
        for (int y = 0; y < 60; y++) for (int x = 0; x < 120; x++) host.mouseScrolled(f.frame(), x, y, 1);
        if (!keys.contains(""))
            out.add("background_scroll: a scroll over a panel's background did not reach its input");
        if (host.mouseScrolled(f.frame(), W - 1, H - 1, 1))
            out.add("background_scroll: a scroll far from every panel was consumed");
    }

    private static void background(UiHost host, List<String> out) {
        Fixture f = new Fixture(host);
        List<String> clicks = new ArrayList<>();
        UiInput handlers = new UiInput() {
            @Override
            public boolean click(String key, double x, double y, int button) {
                clicks.add(key);
                return true;
            }
        };
        f.registry.add(UiContribution.of(
                        Id.of("ui_conformance", "backdrop"),
                        UiSurface.OVERLAY,
                        UiAnchor.at(UiAnchor.Edge.TOP_LEFT),
                        0,
                        () -> new UiNode.Panel(
                                null,
                                List.of(
                                        UiNode.Title.of("a rather long panel title"),
                                        new UiNode.Button("only", Component.literal("go")))))
                .withInput(handlers));
        host.bind(f.registry);
        f.drawOverlay();
        boolean consumedBare = false;
        for (int y = 0; y < 60; y++) {
            for (int x = 0; x < 120; x++) {
                clicks.clear();
                if (host.mouseClicked(f.frame(), x, y, 0) && clicks.isEmpty()) consumedBare = true;
            }
        }
        if (!consumedBare) out.add("background: a click on a panel's background was not consumed");
        if (host.mouseClicked(f.frame(), W - 1, H - 1, 0))
            out.add("background: a click far from every panel was consumed");
    }

    private static void world(UiHost host, List<String> out) {
        Fixture f = new Fixture(host);
        UiAnchor.WorldPos seen = new UiAnchor.WorldPos(10, 20, 30);
        UiAnchor.WorldPos behind = new UiAnchor.WorldPos(-10, -20, -30);
        f.registry.add(UiContribution.of(
                Id.of("ui_conformance", "w_seen"),
                UiSurface.WORLD,
                UiAnchor.world(() -> seen),
                0,
                () -> label("mark:seen")));
        f.registry.add(UiContribution.of(
                Id.of("ui_conformance", "w_behind"),
                UiSurface.WORLD,
                UiAnchor.world(() -> behind),
                0,
                () -> label("mark:behind")));
        host.bind(f.registry);
        host.renderWorld(new FakeFrame(
                new RecordingPainter(f.log, 0, 0, W, H, 0), (x, y, z) -> z > 0 ? new double[] {120, 90} : null));
        String ops = f.log.text();
        if (!ops.contains("mark:seen")) out.add("world: a contribution at a visible world point was not drawn");
        if (ops.contains("mark:behind")) out.add("world: a contribution the frame cannot project was drawn");
        for (String op : f.log.ops) {
            if (!op.startsWith("text mark:seen")) continue;
            String[] xy = op.substring(op.indexOf('@') + 1).split(",");
            if (Math.abs(Integer.parseInt(xy[0]) - 120) > 100 || Math.abs(Integer.parseInt(xy[1]) - 90) > 40)
                out.add("world: the contribution was drawn away from its projected point (" + op + ")");
        }
    }

    private static final Id HOTBAR_ROW = VanillaPart.HOTBAR;

    private static void relative(UiHost host, List<String> out) {
        Fixture f = new Fixture(host);
        Id lead = Id.of("ui_conformance", "r_lead");
        Id missing = Id.of("ui_conformance", "r_missing");
        Id hiddenId = Id.of("ui_conformance", "r_hidden");
        Id cycleA = Id.of("ui_conformance", "r_cycle_a");
        Id cycleB = Id.of("ui_conformance", "r_cycle_b");
        f.registry.add(
                rel(lead, UiAnchor.to(HOTBAR_ROW, UiAnchor.Edge.TOP_LEFT, UiAnchor.Edge.TOP_LEFT, 0, 0), "mark:lead"));
        f.registry.add(rel(
                Id.of("ui_conformance", "r_shifted"),
                UiAnchor.to(HOTBAR_ROW, UiAnchor.Edge.TOP_LEFT, UiAnchor.Edge.TOP_LEFT, 10, 0),
                "mark:shifted"));
        f.registry.add(
                rel(Id.of("ui_conformance", "r_next"), UiAnchor.after(lead, UiAnchor.Edge.RIGHT, 4), "mark:next"));
        f.registry.add(
                rel(Id.of("ui_conformance", "r_lost"), UiAnchor.after(missing, UiAnchor.Edge.RIGHT, 4), "mark:lost"));
        UiContribution hidden = rel(
                hiddenId,
                UiAnchor.to(HOTBAR_ROW, UiAnchor.Edge.TOP_LEFT, UiAnchor.Edge.TOP_LEFT, 50, 0),
                "mark:hidden");
        f.registry.add(hidden);
        f.registry.hide(hidden);
        f.registry.add(rel(
                Id.of("ui_conformance", "r_orphan"), UiAnchor.after(hiddenId, UiAnchor.Edge.RIGHT, 4), "mark:orphan"));
        f.registry.add(rel(cycleA, UiAnchor.after(cycleB, UiAnchor.Edge.RIGHT, 4), "mark:cycle_a"));
        f.registry.add(rel(cycleB, UiAnchor.after(cycleA, UiAnchor.Edge.RIGHT, 4), "mark:cycle_b"));
        f.registry.add(rel(
                Id.of("ui_conformance", "r_centre"),
                UiAnchor.to(VanillaPart.CROSSHAIR, UiAnchor.Edge.CENTER, UiAnchor.Edge.TOP_LEFT, 7, 9),
                "mark:centre"));
        host.bind(f.registry);
        f.drawOverlay();
        int[] centre = textAt(f, "mark:centre");
        if (centre == null
                || centre[0] < W / 2 + 7
                || centre[1] < H / 2 + 9
                || centre[0] > W / 2 + 7 + 12
                || centre[1] > H / 2 + 9 + 12)
            out.add("relative: a contribution anchored to the crosshair part was not drawn at the screen centre");
        int[] lead_ = textAt(f, "mark:lead");
        int[] shifted = textAt(f, "mark:shifted");
        int[] next = textAt(f, "mark:next");
        if (lead_ == null || shifted == null || next == null) {
            out.add("relative: a contribution anchored to a part or to a contribution was not drawn");
        } else {
            if (lead_[1] < H / 2) out.add("relative: a contribution anchored to the hotbar part was not drawn near it");
            if (shifted[0] - lead_[0] != 10 || shifted[1] != lead_[1])
                out.add("relative: the offset from a part's point was not applied");
            if (next[0] <= lead_[0] + 4 || next[1] != lead_[1])
                out.add("relative: a contribution after another did not sit on its right at its top");
        }
        for (String name : List.of("lost", "orphan", "cycle_a", "cycle_b")) {
            int[] at = textAt(f, "mark:" + name);
            if (at == null) out.add("relative: a contribution with no usable target (" + name + ") was not drawn");
        }
        int[] lost = textAt(f, "mark:lost");
        if (lost != null && lost[1] > H / 2) out.add("relative: a missing target did not fall back to the screen edge");
        if (textAt(f, "mark:hidden") != null) out.add("relative: a hidden contribution was drawn");
        int[] orphan = textAt(f, "mark:orphan");
        if (orphan != null && lead_ != null && (orphan[0] != lead_[0] + 50 + 4 || orphan[1] != lead_[1]))
            out.add("relative: a contribution after a hidden one did not sit where the hidden one would have been");
    }

    /** An OVERLAY contribution at a screen edge keeps the frame's HUD margin from it. */
    private static void margin(UiHost host, List<String> out) {
        int[][] at = new int[2][];
        int[] margins = {6, 20};
        for (int i = 0; i < 2; i++) {
            Fixture f = new Fixture(host);
            f.registry.add(overlay("margin", 0, () -> label("mark:margin")));
            host.bind(f.registry);
            for (Id phase : HudPhase.ORDER) host.renderOverlay(phase, f.frameWithMargin(margins[i]));
            at[i] = textAt(f, "mark:margin");
        }
        if (at[0] == null || at[1] == null) {
            out.add("margin: an overlay contribution at the top left was not drawn");
            return;
        }
        if (at[1][0] - at[0][0] != 14 || at[1][1] - at[0][1] != 14)
            out.add("margin: the frame's HUD margin was not kept from the screen edge (moved " + (at[1][0] - at[0][0])
                    + "," + (at[1][1] - at[0][1]) + " for 14)");
    }

    /** Allocates {@code type} without its constructor (a screen needs the running game to construct). */
    private static Screen bare(Class<? extends Screen> type) {
        try {
            java.lang.reflect.Field f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
            f.setAccessible(true);
            return (Screen) ((sun.misc.Unsafe) f.get(null)).allocateInstance(type);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Screen someScreen() {
        return bare(OtherScreen.class);
    }

    private static Screen chatScreen() {
        return bare(net.minecraft.client.gui.screens.ChatScreen.class);
    }

    private abstract static class BareScreen extends Screen {
        BareScreen() {
            super(Component.empty());
        }
    }

    private static final class OtherScreen extends BareScreen {}

    /** A stacked anchor puts the contribution below a target in the top half and above one in the bottom half. */
    private static void stacked(UiHost host, List<String> out) {
        Fixture f = new Fixture(host);
        Id topId = Id.of("ui_conformance", "s_top");
        Id bottomId = Id.of("ui_conformance", "s_bottom");
        f.registry.add(overlay("s_top", 0, () -> label("mark:s_top")));
        f.registry.add(rel(
                bottomId,
                UiAnchor.to(HOTBAR_ROW, UiAnchor.Edge.TOP_LEFT, UiAnchor.Edge.TOP_LEFT, 0, 0),
                "mark:s_bottom"));
        f.registry.add(rel(Id.of("ui_conformance", "s_under"), UiAnchor.stacked(topId, 4), "mark:s_under"));
        f.registry.add(rel(Id.of("ui_conformance", "s_over"), UiAnchor.stacked(bottomId, 4), "mark:s_over"));
        host.bind(f.registry);
        f.drawOverlay();
        int[] t = textAt(f, "mark:s_top");
        int[] b = textAt(f, "mark:s_bottom");
        int[] under = textAt(f, "mark:s_under");
        int[] over = textAt(f, "mark:s_over");
        if (t == null || b == null || under == null || over == null) {
            out.add("stacked: a stacked contribution or its target was not drawn");
            return;
        }
        if (under[1] <= t[1])
            out.add("stacked: a contribution stacked on a target in the top half was not placed below it");
        if (over[1] >= b[1])
            out.add("stacked: a contribution stacked on a target in the bottom half was not placed above it");
        if (under[0] != t[0] || over[0] != b[0])
            out.add("stacked: a contribution stacked on a target in the left half was not aligned to its left edge");
    }

    /** While a screen is open the host draws no overlay or toast contribution, but under the chat, in the editor, or by onScreens. */
    private static void hiddenUnderScreen(UiHost host, List<String> out) {
        Fixture f = new Fixture(host);
        f.registry.add(overlay("hu_plain", 0, () -> label("mark:hu_plain")));
        f.registry.add(overlay("hu_kept", 1, () -> label("mark:hu_kept")).underScreens());
        f.registry.add(UiContribution.of(
                Id.of("ui_conformance", "hu_toast"),
                UiSurface.TOAST,
                UiAnchor.at(UiAnchor.Edge.TOP_RIGHT),
                0,
                () -> label("mark:hu_toast")));
        host.bind(f.registry);
        Screen open = someScreen();
        underScreen(host, f, f.frameUnder(open, false));
        String t = f.log.text();
        if (t.contains("mark:hu_plain"))
            out.add("hidden_under_screen: an overlay contribution was drawn under a screen");
        if (t.contains("mark:hu_toast")) out.add("hidden_under_screen: a toast was drawn under a screen");
        if (!t.contains("mark:hu_kept"))
            out.add("hidden_under_screen: an onScreens contribution was hidden under its screen");
        for (String[] exception : new String[][] {{"the chat"}, {"the editor"}}) {
            Fixture g = new Fixture(host);
            g.registry.add(overlay("hu_plain", 0, () -> label("mark:hu_plain")));
            host.bind(g.registry);
            underScreen(
                    host,
                    g,
                    exception[0].equals("the chat") ? g.frameUnder(chatScreen(), false) : g.frameUnder(open, true));
            if (!g.log.text().contains("mark:hu_plain"))
                out.add("hidden_under_screen: an overlay contribution was hidden under " + exception[0]);
        }
    }

    private static void underScreen(UiHost host, Fixture f, UiFrame frame) {
        for (Id phase : HudPhase.ORDER) host.renderOverlay(phase, frame);
        host.renderToasts(frame);
    }

    /** A frame that says it is editing draws the overlay under a screen. */
    private static void editingFlag(UiHost host, List<String> out) {
        Fixture f = new Fixture(host);
        f.registry.add(overlay("ef", 0, () -> label("mark:ef")));
        host.bind(f.registry);
        if (f.frameUnder(null, true).editing() == f.frame().editing())
            out.add("editing_flag: a frame cannot say it is editing");
        underScreen(host, f, f.frameUnder(someScreen(), true));
        if (!f.log.text().contains("mark:ef")) out.add("editing_flag: an editing frame hid the overlay under a screen");
    }

    /** The "only with chat" mode of the layout hides a contribution except while the chat is open. */
    private static void mode(UiHost host, List<String> out) {
        Fixture f = new Fixture(host);
        UiContribution c = overlay("md", 0, () -> label("mark:md"));
        f.registry.add(c);
        host.bind(f.registry);
        host.layout().setMode(c.id().toString(), UiLayout.CHAT);
        for (Id phase : HudPhase.ORDER) host.renderOverlay(phase, f.frame());
        if (f.log.text().contains("mark:md"))
            out.add("mode: an only-with-chat contribution was drawn with the chat closed");
        for (Id phase : HudPhase.ORDER) host.renderOverlay(phase, f.frameUnder(chatScreen(), false));
        if (!f.log.text().contains("mark:md"))
            out.add("mode: an only-with-chat contribution was hidden with the chat open");
    }

    /** An anchor supplied with {@code withAnchor} is read at every placement. */
    private static void dynamicAnchor(UiHost host, List<String> out) {
        int[] dx = {10};
        UiContribution c = rel(
                        Id.of("ui_conformance", "dyn"),
                        UiAnchor.to(HOTBAR_ROW, UiAnchor.Edge.TOP_LEFT, UiAnchor.Edge.TOP_LEFT, 0, 0),
                        "mark:dyn")
                .withAnchor(() -> UiAnchor.to(HOTBAR_ROW, UiAnchor.Edge.TOP_LEFT, UiAnchor.Edge.TOP_LEFT, dx[0], 0));
        int[][] at = new int[2][];
        for (int i = 0; i < 2; i++) {
            dx[0] = i == 0 ? 10 : 30;
            Fixture f = new Fixture(host);
            f.registry.add(c);
            host.bind(f.registry);
            f.drawOverlay();
            at[i] = textAt(f, "mark:dyn");
        }
        if (at[0] == null || at[1] == null) {
            out.add("dynamic_anchor: a contribution with a supplied anchor was not drawn");
        } else if (at[1][0] - at[0][0] != 20 || at[1][1] != at[0][1]) {
            out.add("dynamic_anchor: the anchor supplier was not read at placement (moved " + (at[1][0] - at[0][0])
                    + " for 20)");
        }
    }

    /** The position of the first text op carrying {@code mark}, or null. */
    private static int @Nullable [] textAt(Fixture f, String mark) {
        for (String op : f.log.ops) {
            if (!op.startsWith("text " + mark)) continue;
            String[] xy = op.substring(op.indexOf('@') + 1).split(",");
            return new int[] {Integer.parseInt(xy[0]), Integer.parseInt(xy[1])};
        }
        return null;
    }

    // ---- SCREEN contributions

    private static UiContribution screenOf(String name, UiInput input, Supplier<UiScreenModel> model) {
        return UiContribution.screen(Id.of("ui_conformance", name), 0, model, input);
    }

    private static List<UiNode.ListView.Row> rows(int n) {
        List<UiNode.ListView.Row> rows = new ArrayList<>();
        for (int i = 0; i < n; i++)
            rows.add(new UiNode.ListView.Row("r" + i, UiNode.Title.of(String.format("item-%02d", i))));
        return rows;
    }

    /** The component keys a click reaches somewhere on the {@code W x H} frame of a drawn screen. */
    private static Set<String> clickable(UiScreen screen, List<String> clicks) {
        Set<String> reached = new HashSet<>();
        for (int y = 0; y < H; y += 2) {
            for (int x = 0; x < W; x += 2) {
                clicks.clear();
                screen.click(x, y, 0);
                reached.addAll(clicks);
            }
        }
        return reached;
    }

    private static UiInput recording(List<String> clicks, List<String> closes) {
        return new UiInput() {
            @Override
            public boolean click(String key, double x, double y, int button) {
                clicks.add(key);
                return true;
            }

            @Override
            public void closed() {
                closes.add("closed");
            }
        };
    }

    private static void screenOpen(UiHost host, List<String> out) {
        Fixture f = new Fixture(host);
        List<String> closes = new ArrayList<>();
        UiContribution c = screenOf(
                "open",
                recording(new ArrayList<>(), closes),
                () -> new UiScreenModel(
                        Component.literal("Title"),
                        List.of(),
                        null,
                        null,
                        new UiNode.Panel(null, List.of(UiNode.Title.of("Body text"))),
                        List.of()));
        f.registry.add(c);
        host.bind(f.registry);
        UiScreen screen = host.session(c);
        screen.tick();
        screen.draw(f.frame());
        if (!f.log.text().contains("Body text")) out.add("screen_open: the model's body was not drawn");
        int[] canvasWidth = {0};
        UiContribution wide = screenOf(
                "wide",
                UiInput.NONE,
                () -> new UiScreenModel(
                        Component.literal("Wide"),
                        List.of(),
                        null,
                        null,
                        new UiNode.Scroll(
                                "s",
                                new UiNode.Canvas("cv", UiNode.Canvas.FILL, 20, (p, w, h, pt) -> canvasWidth[0] = w)),
                        List.of()));
        f.registry.add(wide);
        host.session(wide).draw(f.frame());
        if (canvasWidth[0] <= 0) out.add("screen_open: a FILL canvas got width " + canvasWidth[0]);
        screen.close();
        screen.close();
        if (closes.size() != 1) out.add("screen_open: close() called closed() " + closes.size() + " times, not once");
    }

    private static void screenStack(UiHost host, List<String> out) {
        Fixture f = new Fixture(host);
        int[] canvas = {0, 0};
        UiContribution c = screenOf(
                "stack",
                UiInput.NONE,
                () -> new UiScreenModel(
                        Component.literal("Stack"),
                        List.of(),
                        null,
                        null,
                        new UiNode.Stack(
                                UiNode.Line.of("Stack header", ""),
                                new UiNode.Scroll(
                                        "s", new UiNode.Canvas("cv", UiNode.Canvas.FILL, 20, (p, w, h, pt) -> {
                                            canvas[0] = w;
                                            canvas[1] = h;
                                        }))),
                        List.of()));
        f.registry.add(c);
        host.bind(f.registry);
        host.session(c).draw(f.frame());
        if (!f.log.text().contains("Stack header")) out.add("screen_stack: the header was not drawn");
        if (canvas[0] <= 0) out.add("screen_stack: the body below the header was not drawn");
    }

    private static void screenList(UiHost host, List<String> out) {
        Fixture f = new Fixture(host);
        List<String> clicks = new ArrayList<>();
        UiContribution c = screenOf(
                "list",
                recording(clicks, new ArrayList<>()),
                () -> new UiScreenModel(
                        Component.literal("List"),
                        List.of(),
                        null,
                        null,
                        new UiNode.ListView("list", rows(30), 0, 12),
                        List.of()));
        f.registry.add(c);
        host.bind(f.registry);
        UiScreen screen = host.session(c);
        screen.draw(f.frame());
        if (!f.log.text().contains("item-00")) out.add("screen_list: the first row was not drawn");
        Set<String> reached = clickable(screen, clicks);
        if (!reached.contains("r0")) out.add("screen_list: a click never reached the row key 'r0'");
        if (!reached.stream().allMatch(k -> k.startsWith("r")))
            out.add("screen_list: a click reached a key no row has: " + reached);
        boolean scrolled = false;
        for (int y = 0; y < H && !scrolled; y += 2)
            for (int x = 0; x < W && !scrolled; x += 2) scrolled = screen.scroll(x, y, -1);
        if (!scrolled) {
            out.add("screen_list: the wheel over the list scrolled nothing");
            return;
        }
        for (int i = 0; i < 2; i++) for (int y = 0; y < H; y += 8) screen.scroll(W / 4, y, -1);
        f.log.ops.clear();
        screen.draw(f.frame());
        if (f.log.text().contains("item-00")) out.add("screen_list: the first row is still drawn after scrolling down");
        screen.tick();
        f.log.ops.clear();
        screen.draw(f.frame());
        if (f.log.text().contains("item-00")) out.add("screen_list: a rebuilt model lost the scroll offset");
    }

    /**
     * Rows whose content is a canvas: a click on the canvas that the input leaves unhandled (it returns false) selects the row, so the
     * input gets the row's key.
     */
    private static void screenListCanvasRows(UiHost host, List<String> out) {
        Fixture f = new Fixture(host);
        List<String> clicks = new ArrayList<>();
        UiInput input = new UiInput() {
            @Override
            public boolean click(String key, double x, double y, int button) {
                clicks.add(key);
                return !key.startsWith("c");
            }
        };
        List<UiNode.ListView.Row> rows = new ArrayList<>();
        for (int i = 0; i < 8; i++)
            rows.add(new UiNode.ListView.Row(
                    "r" + i, new UiNode.Canvas("c" + i, UiNode.Canvas.FILL, 12, (p, w, h, t) -> {})));
        UiContribution c = screenOf(
                "listcanvas",
                input,
                () -> new UiScreenModel(
                        Component.literal("Canvas rows"),
                        List.of(),
                        null,
                        null,
                        new UiNode.ListView("list", rows, 0, 12),
                        List.of()));
        f.registry.add(c);
        host.bind(f.registry);
        UiScreen screen = host.session(c);
        screen.draw(f.frame());
        Set<String> reached = clickable(screen, clicks);
        if (!reached.contains("r0"))
            out.add("screen_list_canvas_rows: a click on a row's canvas never selected the row 'r0': " + reached);
    }

    private static void screenChoice(UiHost host, List<String> out) {
        Fixture f = new Fixture(host);
        List<String> events = new ArrayList<>();
        UiInput input = new UiInput() {
            @Override
            public boolean click(String key, double x, double y, int button) {
                events.add("click:" + key);
                return true;
            }

            @Override
            public boolean choose(String key, int index) {
                events.add("choose:" + key + ":" + index);
                return true;
            }
        };
        UiContribution c = screenOf(
                "choice",
                input,
                () -> new UiScreenModel(
                        Component.literal("Choice"),
                        List.of(),
                        null,
                        null,
                        new UiNode.Panel(
                                null,
                                List.of(new UiNode.Choice(
                                        "pick",
                                        Component.literal("Pick"),
                                        List.of(
                                                Component.literal("Alpha"),
                                                Component.literal("Bravo"),
                                                Component.literal("Gamma")),
                                        0))),
                        List.of()));
        f.registry.add(c);
        host.bind(f.registry);
        UiScreen screen = host.session(c);
        screen.draw(f.frame());
        int[] label = textAt(f, "Pick");
        if (label == null) {
            out.add("screen_choice: the label was not drawn");
            return;
        }
        if (f.log.text().contains("Gamma")) out.add("screen_choice: the option list was drawn before a click");
        if (!openChoice(screen, f, label)) {
            out.add("screen_choice: a click on the choice did not open its list");
            return;
        }
        if (!events.isEmpty()) out.add("screen_choice: opening the list reached the input: " + events);
        screen.key(InputConstants.KEY_ESCAPE, 0);
        redraw(screen, f);
        if (f.log.text().contains("Gamma")) out.add("screen_choice: Escape left the list open");
        if (screen.closeRequested()) out.add("screen_choice: Escape with the list open closed the screen");
        openChoice(screen, f, label);
        int[] gamma = textAt(f, "Gamma");
        if (gamma == null) {
            out.add("screen_choice: the list did not open again");
            return;
        }
        screen.click(gamma[0] + 1, gamma[1] + 1, 0);
        if (!events.equals(List.of("choose:pick:2"))) out.add("screen_choice: picking Gamma gave " + events);
        redraw(screen, f);
        if (f.log.text().contains("Gamma")) out.add("screen_choice: the list stayed open after a pick");
        events.clear();
        openChoice(screen, f, label);
        screen.click(W - 1, H - 1, 0);
        redraw(screen, f);
        if (f.log.text().contains("Gamma")) out.add("screen_choice: a click outside left the list open");
        if (!events.isEmpty()) out.add("screen_choice: a click outside reached the input: " + events);
    }

    private static UiScreenModel canvasScreen(UiNode canvas) {
        return new UiScreenModel(
                Component.literal("Canvas"), List.of(), null, null, new UiNode.Panel(null, List.of(canvas)), List.of());
    }

    /** A press a canvas used starts a drag; the release reaches that canvas, in its coordinates, also outside it. */
    private static void screenRelease(UiHost host, List<String> out) {
        Fixture f = new Fixture(host);
        List<String> events = new ArrayList<>();
        UiInput input = new UiInput() {
            @Override
            public boolean click(String key, double x, double y, int button) {
                events.add("click:" + key);
                return true;
            }

            @Override
            public boolean drag(String key, double x, double y, int button, double dx, double dy) {
                events.add("drag:" + key);
                return true;
            }

            @Override
            public boolean release(String key, double x, double y, int button) {
                events.add("release:" + key + ":" + (x < 0 ? "outside" : "inside"));
                return true;
            }
        };
        UiContribution c = screenOf(
                "release",
                input,
                () -> canvasScreen(new UiNode.Canvas("cv", 40, 40, (p, w, h, t) -> p.fill(0, 0, 1, 1, INK))));
        f.registry.add(c);
        host.bind(f.registry);
        UiScreen screen = host.session(c);
        int[] at = canvasPoint(screen, f, events);
        if (at == null) {
            out.add("screen_release: no click reached the canvas");
            return;
        }
        events.clear();
        screen.click(at[0], at[1], 0);
        screen.drag(at[0] + 1, at[1] + 1, 0, 1, 1);
        screen.release(at[0] + 1, at[1] + 1, 0);
        if (!events.equals(List.of("click:cv", "drag:cv", "release:cv:inside")))
            out.add("screen_release: a press, drag and release inside gave " + events);
        events.clear();
        screen.click(at[0], at[1], 0);
        screen.drag(at[0] - 30, at[1] - 30, 0, -30, -30);
        screen.release(at[0] - 30, at[1] - 30, 0);
        if (!events.equals(List.of("click:cv", "drag:cv", "release:cv:outside")))
            out.add("screen_release: a release outside the canvas gave " + events);
        events.clear();
        screen.release(at[0], at[1], 0);
        if (!events.isEmpty()) out.add("screen_release: a release without a press reached the input: " + events);
    }

    /** A point on the screen where a click reaches a canvas (found by scanning), or null. */
    private static int @Nullable [] canvasPoint(UiScreen screen, Fixture f, List<String> events) {
        redraw(screen, f);
        for (int y = 0; y < H; y += 2) {
            for (int x = 0; x < W; x += 2) {
                events.clear();
                screen.click(x, y, 0);
                screen.release(x, y, 0);
                if (events.contains("click:cv")) return new int[] {x, y};
            }
        }
        return null;
    }

    /** With no field focused, typed characters reach the contribution under its own id; with one focused they go to the field. */
    private static void screenTypedUnfocused(UiHost host, List<String> out) {
        Fixture f = new Fixture(host);
        List<String> events = new ArrayList<>();
        UiNode.FieldState state = new UiNode.FieldState() {
            private String text = "";

            @Override
            public String text() {
                return text;
            }

            @Override
            public void set(String t) {
                text = t;
            }
        };
        UiInput input = new UiInput() {
            @Override
            public boolean typed(String key, int codePoint) {
                events.add("typed:" + key + ":" + (char) codePoint);
                return true;
            }
        };
        UiContribution c = screenOf("typing", input, () -> canvasScreen(new UiNode.Field("name", state)));
        f.registry.add(c);
        host.bind(f.registry);
        UiScreen screen = host.session(c);
        redraw(screen, f);
        screen.typed('a');
        if (!events.equals(List.of("typed:" + c.id() + ":a")))
            out.add("screen_typed_unfocused: a character with no field focused gave " + events);
        boolean focused = false;
        for (int y = 0; y < H && !focused; y += 2) {
            for (int x = 0; x < W && !focused; x += 2) {
                screen.click(x, y, 0);
                events.clear();
                screen.typed('b');
                focused = events.equals(List.of("typed:name:b"));
            }
        }
        if (!focused) out.add("screen_typed_unfocused: no click focused the field and sent it a character");
    }

    /** A full-window screen's body is wider than the standard 600 px window on a wide frame; a standard one is not. */
    private static void screenFullWindow(UiHost host, List<String> out) {
        int[] widest = {0};
        UiNode.Canvas probe =
                new UiNode.Canvas("fill", UiNode.Canvas.FILL, 20, (p, w, h, t) -> widest[0] = Math.max(widest[0], w));
        Fixture f = new Fixture(host);
        UiContribution wide =
                screenOf("wide", UiInput.NONE, () -> canvasScreen(probe)).asFullWindow();
        UiContribution normal = screenOf("normal", UiInput.NONE, () -> canvasScreen(probe));
        f.registry.add(wide);
        f.registry.add(normal);
        host.bind(f.registry);
        host.session(normal).draw(f.frameOf(1000, 600));
        int standard = widest[0];
        widest[0] = 0;
        host.session(wide).draw(f.frameOf(1000, 600));
        if (widest[0] <= 600) out.add("screen_full_window: the body was " + widest[0] + " wide on a 1000 frame");
        if (standard == 0 || standard > 600)
            out.add("screen_full_window: a standard screen's body was " + standard + " wide");
    }

    private static void redraw(UiScreen screen, Fixture f) {
        f.log.ops.clear();
        screen.draw(f.frame());
    }

    /** Clicks the label of the choice and reports whether its option list (the text "Gamma") is drawn after. */
    private static boolean openChoice(UiScreen screen, Fixture f, int[] label) {
        screen.click(label[0] + 1, label[1] + 1, 0);
        redraw(screen, f);
        return f.log.text().contains("Gamma");
    }

    private static void screenListKeys(UiHost host, List<String> out) {
        Fixture f = new Fixture(host);
        List<String> clicks = new ArrayList<>();
        int[] selected = {-1};
        UiNode.FieldState state = new UiNode.FieldState() {
            private String text = "";

            @Override
            public String text() {
                return text;
            }

            @Override
            public void set(String t) {
                text = t;
            }
        };
        UiInput input = new UiInput() {
            @Override
            public boolean click(String key, double x, double y, int button) {
                clicks.add(key);
                if (key.startsWith("r")) selected[0] = Integer.parseInt(key.substring(1));
                return true;
            }
        };
        UiContribution c = screenOf(
                "listkeys",
                input,
                () -> new UiScreenModel(
                        Component.literal("Keys"),
                        List.of(),
                        null,
                        null,
                        new UiNode.Stack(
                                new UiNode.Field("search", state),
                                new UiNode.ListView("list", rows(10), selected[0], 12)),
                        List.of()));
        f.registry.add(c);
        host.bind(f.registry);
        UiScreen screen = host.session(c);
        screen.tick();
        screen.draw(f.frame());
        screen.key(InputConstants.KEY_DOWN, 0);
        if (!clicks.equals(List.of("r0"))) out.add("screen_list_keys: Down from no selection gave " + clicks);
        clicks.clear();
        screen.tick();
        screen.draw(f.frame());
        screen.key(InputConstants.KEY_DOWN, 0);
        if (!clicks.equals(List.of("r1"))) out.add("screen_list_keys: Down from row 0 gave " + clicks);
        clicks.clear();
        screen.tick();
        screen.draw(f.frame());
        screen.key(InputConstants.KEY_UP, 0);
        if (!clicks.equals(List.of("r0"))) out.add("screen_list_keys: Up from row 1 gave " + clicks);
        boolean focused = false;
        for (int y = 0; y < H && !focused; y += 2) {
            for (int x = 0; x < W && !focused; x += 2) {
                screen.click(x, y, 0);
                clicks.clear();
                screen.key(InputConstants.KEY_DOWN, 0);
                focused = clicks.isEmpty();
            }
        }
        if (!focused) out.add("screen_list_keys: the list moved while a field had focus (or no field took focus)");
    }

    private static void screenTabs(UiHost host, List<String> out) {
        Fixture f = new Fixture(host);
        List<String> clicks = new ArrayList<>();
        UiContribution c = screenOf(
                "tabs",
                recording(clicks, new ArrayList<>()),
                () -> new UiScreenModel(
                        Component.literal("Tabs"),
                        List.of(
                                new UiScreenModel.Tab("tab_a", Component.literal("Alpha")),
                                new UiScreenModel.Tab("tab_b", Component.literal("Beta"))),
                        "tab_a",
                        null,
                        new UiNode.Panel(null, List.of(UiNode.Title.of("Body"))),
                        List.of()));
        f.registry.add(c);
        host.bind(f.registry);
        UiScreen screen = host.session(c);
        screen.draw(f.frame());
        if (!f.log.text().contains("Alpha") || !f.log.text().contains("Beta"))
            out.add("screen_tabs: a tab label was not drawn");
        Set<String> reached = clickable(screen, clicks);
        if (!reached.contains("tab_a") || !reached.contains("tab_b"))
            out.add("screen_tabs: a click never reached a tab key: " + reached);
    }

    private static void screenFooter(UiHost host, List<String> out) {
        Fixture f = new Fixture(host);
        List<String> clicks = new ArrayList<>();
        UiContribution c = screenOf(
                "footer",
                recording(clicks, new ArrayList<>()),
                () -> new UiScreenModel(
                        Component.literal("Footer"),
                        List.of(),
                        null,
                        null,
                        new UiNode.Panel(null, List.of(UiNode.Title.of("Body"))),
                        List.of(
                                new UiNode.Button("ok", Component.literal("Okay")),
                                new UiNode.Button("no", Component.literal("Nope")),
                                new UiNode.Button(UiScreenModel.CLOSE, Component.literal("Shut")))));
        f.registry.add(c);
        host.bind(f.registry);
        UiScreen screen = host.session(c);
        screen.draw(f.frame());
        if (!f.log.text().contains("Okay") || !f.log.text().contains("Nope"))
            out.add("screen_footer: a footer label was not drawn");
        Set<String> reached = clickable(screen, clicks);
        if (!reached.contains("ok") || !reached.contains("no"))
            out.add("screen_footer: a click never reached a footer key: " + reached);
        if (reached.contains(UiScreenModel.CLOSE))
            out.add("screen_footer: the close button's click reached the handler");
        if (!screen.closeRequested()) out.add("screen_footer: a click on the close button did not ask to close");
    }

    private static UiContribution rel(Id id, UiAnchor anchor, String text) {
        return UiContribution.of(id, UiSurface.OVERLAY, anchor, 0, () -> label(text));
    }

    // ---- fixtures

    private static UiContribution overlay(String name, int order, Supplier<UiNode> model) {
        return UiContribution.of(
                Id.of("ui_conformance", name), UiSurface.OVERLAY, UiAnchor.at(UiAnchor.Edge.TOP_LEFT), order, model);
    }

    private static UiNode label(String text) {
        return new UiNode.Panel(null, List.of(UiNode.Title.of(text)));
    }

    /** A host under test, its registry and the log its painter writes. */
    private static final class Fixture {
        final UiHost host;
        final FakeRegistry registry = new FakeRegistry();
        final Log log = new Log();

        Fixture(UiHost host) {
            this.host = host;
        }

        UiFrame frame() {
            return frame(0, 0);
        }

        UiFrame frame(int mouseX, int mouseY) {
            return new FakeFrame(new RecordingPainter(log, 0, 0, W, H, 0), null, mouseX, mouseY);
        }

        /** A frame {@code w x h} (a screen wider than the standard window). */
        UiFrame frameOf(int w, int h) {
            return new FakeFrame(new RecordingPainter(log, 0, 0, w, h, 0), null, 0, 0, w, h);
        }

        /** A standard-size frame whose HUD margin is {@code margin}. */
        UiFrame frameWithMargin(int margin) {
            return new FakeFrame(new RecordingPainter(log, 0, 0, W, H, 0), null, 0, 0, W, H, margin);
        }

        /** A standard-size frame with {@code open} on screen, in the layout editor when {@code editing}. */
        UiFrame frameUnder(@Nullable Screen open, boolean editing) {
            return new FakeFrame(new RecordingPainter(log, 0, 0, W, H, 0), null, 0, 0, W, H, 4, open, editing);
        }

        void drawOverlay() {
            for (Id phase : HudPhase.ORDER) host.renderOverlay(phase, frame());
        }
    }

    private static final class Log {
        final List<String> ops = new ArrayList<>();

        String text() {
            return String.join("\n", ops);
        }
    }

    /** A {@link Painter} that records what it is asked to draw, with the clip of its region. */
    private static final class RecordingPainter implements Painter {
        final Log log;
        final int ox;
        final int oy;
        final int clipW;
        final int clipH;
        final int depth;

        RecordingPainter(Log log, int ox, int oy, int clipW, int clipH, int depth) {
            this.log = log;
            this.ox = ox;
            this.oy = oy;
            this.clipW = clipW;
            this.clipH = clipH;
            this.depth = depth;
        }

        private void rec(String op) {
            log.ops.add(op);
        }

        @Override
        public void fill(int x, int y, int w, int h, ColourToken colour) {
            rec("fill " + (ox + x) + "," + (oy + y) + " " + w + "x" + h);
        }

        @Override
        public void outline(int x, int y, int w, int h, ColourToken colour) {
            rec("outline " + (ox + x) + "," + (oy + y) + " " + w + "x" + h);
        }

        @Override
        public void line(int x1, int y1, int x2, int y2, ColourToken colour) {
            rec("line " + (ox + x1) + "," + (oy + y1) + " " + (ox + x2) + "," + (oy + y2));
        }

        @Override
        public void text(Component text, int x, int y, ColourToken colour) {
            rec("text " + text.getString() + " @" + (ox + x) + "," + (oy + y));
        }

        @Override
        public int width(Component text) {
            return text.getString().length() * 6;
        }

        @Override
        public int lineHeight() {
            return 9;
        }

        @Override
        public void item(Id item, int x, int y) {
            rec("item " + item + " @" + (ox + x) + "," + (oy + y));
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
            rec("texture " + texture + " @" + (ox + x) + "," + (oy + y));
        }

        @Override
        public void pushClip(int x, int y, int w, int h) {
            rec("pushClip");
        }

        @Override
        public void popClip() {
            rec("popClip");
        }

        @Override
        public Painter region(int x, int y, int w, int h) {
            rec("region " + (ox + x) + "," + (oy + y) + " " + w + "x" + h);
            return new RecordingPainter(log, ox + x, oy + y, w, h, depth + 1);
        }
    }

    /** Where the fake camera sees a world point: the screen point, or null for behind it. */
    private interface Projector {
        double @Nullable [] at(double x, double y, double z);
    }

    private record FakeFrame(
            Painter painter,
            @Nullable Projector projector,
            int mx,
            int my,
            int w,
            int h,
            int margin,
            @Nullable Screen open,
            boolean edit)
            implements UiFrame {
        FakeFrame(Painter painter, @Nullable Projector projector, int mx, int my, int w, int h, int margin) {
            this(painter, projector, mx, my, w, h, margin, null, false);
        }

        FakeFrame(Painter painter, @Nullable Projector projector, int mx, int my, int w, int h) {
            this(painter, projector, mx, my, w, h, 4);
        }

        @Override
        public boolean editing() {
            return edit;
        }

        FakeFrame(Painter painter, @Nullable Projector projector, int mx, int my) {
            this(painter, projector, mx, my, W, H);
        }

        @Override
        public int hudMargin() {
            return margin;
        }

        FakeFrame(Painter painter, @Nullable Projector projector) {
            this(painter, projector, 0, 0);
        }

        @Override
        public double @Nullable [] project(double x, double y, double z) {
            return projector == null ? null : projector.at(x, y, z);
        }

        @Override
        public int @Nullable [] bounds(Id part) {
            if (part.equals(VanillaPart.CROSSHAIR)) return new int[] {W / 2, H / 2, 0, 0};
            if (part.equals(VanillaPart.SCREEN)) return new int[] {0, 0, W, H};
            return part.equals(VanillaPart.HOTBAR) ? new int[] {100, 200, 120, 22} : null;
        }

        @Override
        public int width() {
            return w;
        }

        @Override
        public int height() {
            return h;
        }

        @Override
        public int mouseX() {
            return mx;
        }

        @Override
        public int mouseY() {
            return my;
        }

        @Override
        public float partialTick() {
            return 0;
        }

        @Override
        public @Nullable Screen screen() {
            return open;
        }

        @Override
        public int containerX() {
            return 80;
        }

        @Override
        public int containerY() {
            return 40;
        }

        @Override
        public int containerWidth() {
            return 160;
        }

        @Override
        public int containerHeight() {
            return 160;
        }
    }

    private static final class FakeRegistry implements UiRegistry {
        private final Map<Id, List<UiContribution>> bySurface = new HashMap<>();
        private final Set<Id> hidden = new HashSet<>();
        final List<Id> layoutChanged = new ArrayList<>();

        void add(UiContribution c) {
            List<UiContribution> list = bySurface.computeIfAbsent(c.surface(), k -> new ArrayList<>());
            list.add(c);
            list.sort(java.util.Comparator.comparingInt(UiContribution::order));
        }

        void hide(UiContribution c) {
            hidden.add(c.id());
        }

        @Override
        public List<UiContribution> contributions(Id surface) {
            return List.copyOf(bySurface.getOrDefault(surface, List.of()));
        }

        @Override
        public List<UiContribution> sidePanels(@Nullable Screen screen) {
            return contributions(UiSurface.SCREEN_SIDE);
        }

        @Override
        public boolean isVisible(UiContribution c) {
            return !hidden.contains(c.id());
        }

        @Override
        public boolean takeDirty(Id id) {
            return false;
        }

        @Override
        public boolean isReplaced(Id part) {
            return false;
        }

        @Override
        public void layoutChanged(Id contribution) {
            layoutChanged.add(contribution);
        }

        @Override
        public void scaleChanged(Id contribution) {}
    }
}
