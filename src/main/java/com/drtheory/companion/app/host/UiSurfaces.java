package com.drtheory.companion.app.host;

import com.drtheory.companion.api.v0.HudPhase;
import com.drtheory.companion.api.v0.ScreenInputs;
import com.drtheory.companion.api.v0.ui.UiFrame;
import com.drtheory.companion.api.v0.ui.UiHost;
import com.drtheory.companion.api.v0.ui.UiSlot;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.platform.Screens;
import com.drtheory.companion.platform.item.DrawnSlot;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * Where the core calls the bound UI host: after each HUD phase (overlay; the world and toast surfaces follow the last phase),
 * with a container screen's panels, on each slot, and for the input of a container screen. Every call goes through {@link
 * UiHosts#call} (guarded, timed under the host's zone); with no host bound nothing is drawn and the Diagnostics issue
 * shows. The core builds every frame, so a host never touches the game's renderer.
 */
public final class UiSurfaces {

    /** Builds the frame of one call; {@code g} is null when the call only measures. */
    @FunctionalInterface
    public interface Frames {
        UiFrame frame(@Nullable GuiGraphicsExtractor g, @Nullable Screen screen, int mouseX, int mouseY, float pt);
    }

    private final UiHosts hosts;
    private final Frames frames;
    private final Predicate<Screen> container;
    private final Supplier<@Nullable Screen> open;

    /** {@code container} says whether a screen is a container screen (the only ones side panels dock to). */
    public UiSurfaces(UiHosts hosts, Frames frames, Predicate<Screen> container) {
        this(hosts, frames, container, () -> null);
    }

    /** As above; {@code open} is the screen open now, which the overlay frames carry so the host can apply its screen rule. */
    public UiSurfaces(UiHosts hosts, Frames frames, Predicate<Screen> container, Supplier<@Nullable Screen> open) {
        this.hosts = hosts;
        this.frames = frames;
        this.container = container;
        this.open = open;
    }

    /** The surfaces of the running game. */
    static UiSurfaces running(UiHosts hosts) {
        return new UiSurfaces(
                hosts,
                GuiFrame::running,
                Screens::docks,
                () -> net.minecraft.client.Minecraft.getInstance().gui.screen());
    }

    private static final Id LAST_PHASE = HudPhase.ORDER.get(HudPhase.ORDER.size() - 1);

    /** A HUD phase was drawn: the host draws the overlay contributions of the phase; after the last one, the world and toasts. */
    public void overlay(Id phase, GuiGraphicsExtractor g, @Nullable DeltaTracker dt) {
        if (hosts.bound() == null) return;
        float pt = dt == null ? 0f : dt.getGameTimeDeltaPartialTick(false);
        UiFrame f = frames.frame(g, open.get(), 0, 0, pt);
        hosts.call("overlay", h -> h.renderOverlay(phase, f));
        if (phase.equals(LAST_PHASE)) {
            hosts.call("world", h -> h.renderWorld(f));
            hosts.call("toasts", h -> h.renderToasts(f));
        }
    }

    /** A container screen drew its content: the host draws the side panels. */
    public void screenSide(Screen screen, GuiGraphicsExtractor g, int mouseX, int mouseY, float pt) {
        if (hosts.bound() == null || !container.test(screen)) return;
        UiFrame f = frames.frame(g, screen, mouseX, mouseY, pt);
        hosts.call("screenSide", h -> h.renderScreenSide(f));
    }

    /** A container slot (number {@code index}) is about to draw its item at {@code (x, y)}: the host decorates it. */
    public void slot(GuiGraphicsExtractor g, ItemStack stack, int index, int x, int y) {
        if (hosts.bound() == null) return;
        UiSlot slot = new UiSlot(
                index, Id.parse(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString()), stack.getCount());
        UiFrame f = frames.frame(g, null, 0, 0, 0f);
        DrawnSlot.set(stack);
        try {
            hosts.call("slot", h -> h.renderSlot(f, slot, x, y));
        } finally {
            DrawnSlot.set(null);
        }
    }

    /**
     * Routes the input of a screen to the host, which answers whether a contribution used it. A server dialog only
     * docks once its title is known (after the screen's init), so the handlers are always installed and each call
     * checks whether the screen docks at that moment.
     */
    public void hookScreen(Screen screen, ScreenInputs in) {
        in.allowClick((s, e) -> !ask(
                "mouseClicked", s, (int) e.x(), (int) e.y(), (h, f) -> h.mouseClicked(f, e.x(), e.y(), e.button())));
        in.allowDrag((s, e, dx, dy) -> !ask(
                "mouseDragged",
                s,
                (int) e.x(),
                (int) e.y(),
                (h, f) -> h.mouseDragged(f, e.x(), e.y(), e.button(), dx, dy)));
        in.allowRelease((s, e) -> !ask(
                "mouseReleased", s, (int) e.x(), (int) e.y(), (h, f) -> h.mouseReleased(f, e.x(), e.y(), e.button())));
        in.allowKey((s, e) -> !ask("keyPressed", s, 0, 0, (h, f) -> h.keyPressed(f, e.key(), e.modifiers())));
        in.allowChar((s, e) -> !ask("charTyped", s, 0, 0, (h, f) -> h.charTyped(f, e.codepoint())));
        in.allowScroll((s, mx, my, sx, sy) ->
                !ask("mouseScrolled", s, (int) mx, (int) my, (h, f) -> h.mouseScrolled(f, mx, my, sy)));
    }

    private boolean ask(
            String what, Screen screen, int mx, int my, java.util.function.BiFunction<UiHost, UiFrame, Boolean> body) {
        if (hosts.bound() == null || !container.test(screen)) return false;
        UiFrame f = frames.frame(null, screen, mx, my, 0f);
        boolean[] used = {false};
        hosts.call(what, h -> used[0] = body.apply(h, f));
        return used[0];
    }
}
