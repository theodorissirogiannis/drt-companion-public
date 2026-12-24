package com.drtheory.companion.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * Collapsible side panels that share one place beside a screen (pure). Panels register with an order; at most one is expanded
 * (the first in order whose state says present, open and with room), and while one is expanded every other panel is completely
 * hidden: no handle, no hit box. With none expanded the present panels' handles stack in order ({@link #handleSlot}).
 * {@code C} is whatever a frame's state is computed from (screen size, container position, ...).
 */
public final class PanelGroup<C> {

    /** A panel's state for one frame: {@code present} (module on and relevant here), {@code collapsed}, {@code room} to be expanded. */
    public record State(boolean present, boolean collapsed, boolean room) {}

    private record Panel<C>(String id, int order, Function<C, State> state, Runnable collapse) {}

    private final List<Panel<C>> panels = new ArrayList<>();

    /** Adds a panel (or replaces the one with the same id); lower {@code order} comes first and wins when several want to be open. */
    public synchronized void register(String id, int order, Function<C, State> state) {
        register(id, order, state, () -> {});
    }

    /** As {@link #register(String, int, Function)}; {@code collapse} collapses the panel when another one opens ({@link #collapseOthers}). */
    public synchronized void register(String id, int order, Function<C, State> state, Runnable collapse) {
        panels.removeIf(p -> p.id().equals(id));
        panels.add(new Panel<C>(id, order, state, collapse));
        panels.sort((a, b) -> Integer.compare(a.order(), b.order()));
    }

    /** Only one panel is open: collapses every panel but {@code id}, in order. */
    public void collapseOthers(String id) {
        List<Runnable> others = new ArrayList<>();
        synchronized (this) {
            for (Panel<C> p : panels) if (!p.id().equals(id)) others.add(p.collapse());
        }
        others.forEach(Runnable::run);
    }

    /** The ids {@link #collapseOthers} collapses for {@code id}, in the order it does it (the wiring test pins it). */
    public synchronized List<String> othersOf(String id) {
        return panels.stream().map(Panel::id).filter(p -> !p.equals(id)).toList();
    }

    /** The id of the expanded panel, or null when none is. */
    public synchronized String expanded(C ctx) {
        for (Panel<C> p : panels) {
            State s = p.state().apply(ctx);
            if (s.present() && !s.collapsed() && s.room()) return p.id();
        }
        return null;
    }

    /**
     * Whether {@code id} is drawn and clickable (its panel when expanded, else its handle): present, and no other panel is
     * expanded, unless {@code tabsStay} (the tabs have a place of their own): then a collapsed panel's tab stays.
     */
    public synchronized boolean visible(String id, C ctx) {
        return visible(id, ctx, false);
    }

    /** As {@link #visible(String, Object)}; {@code tabsStay}: another panel being open does not hide this one's collapsed tab. */
    public synchronized boolean visible(String id, C ctx, boolean tabsStay) {
        State s = state(id, ctx);
        if (s == null || !s.present()) return false;
        String open = expanded(ctx);
        return open == null || open.equals(id) || tabsStay && s.collapsed();
    }

    /** The handle's place in the stack (0 = top): its index among the present panels; 0 when a panel is expanded. */
    public synchronized int handleSlot(String id, C ctx) {
        if (expanded(ctx) != null) return 0;
        int n = 0;
        for (Panel<C> p : panels) {
            if (p.id().equals(id)) return n;
            if (p.state().apply(ctx).present()) n++;
        }
        return 0;
    }

    private State state(String id, C ctx) {
        for (Panel<C> p : panels) if (p.id().equals(id)) return p.state().apply(ctx);
        return null;
    }
}
