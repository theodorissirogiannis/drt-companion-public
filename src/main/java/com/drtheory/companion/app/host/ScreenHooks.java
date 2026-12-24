package com.drtheory.companion.app.host;

import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.api.v0.ScreenHook;
import com.drtheory.companion.api.v0.ScreenInputs;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.core.io.Guard;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.client.gui.screens.Screen;
import org.jspecify.annotations.Nullable;

/**
 * The screen hooks of every module. The host registers one listener for a screen's {@code init} ({@link
 * FabricScreens}), which calls {@link #afterInit}: every hook of an active owner runs in registration order, and the
 * inputs it hooks are guarded and answer neutrally ({@code true}: the screen handles the input) while the owner is
 * not active or after a failure.
 */
public final class ScreenHooks {

    private record Reg(Id owner, String id, ScreenHook hook) {}

    private final Predicate<Id> active;
    private final Guard guard;
    private final Function<Screen, ScreenInputs> wire;
    private final List<Reg> hooks = new ArrayList<>();
    /**
     * The init count of each screen. Fabric makes a screen's input events once, when the screen is built, and never clears
     * them, while {@code init} runs again on every resize or re-layout: the listeners of an earlier init stay registered.
     * Each listener remembers the init it came from and does nothing once the screen was initialised again, so an input
     * reaches each hook once (a click delivered twice expanded a panel and collapsed it again).
     */
    private final Map<Screen, int[]> inits = new WeakHashMap<>();

    /** {@code wire} hooks the raw (unguarded) events of one screen; the host's own listener in the running game. */
    public ScreenHooks(Predicate<Id> active, Guard guard, Function<Screen, ScreenInputs> wire) {
        this.active = active;
        this.guard = guard;
        this.wire = wire;
    }

    /** The hooks of the running game. */
    static ScreenHooks running(Predicate<Id> active) {
        return new ScreenHooks(active, Guard.shared(), FabricScreens::wire);
    }

    /** The module-facing registrar of {@code owner}. */
    public ModuleContext.Screens forOwner(Id owner) {
        return (id, hook) -> {
            synchronized (this) {
                hooks.add(new Reg(owner, id, hook));
            }
        };
    }

    /** Drops what {@code owner} registered. */
    synchronized void removeOwner(Id owner) {
        hooks.removeIf(r -> r.owner().equals(owner));
    }

    /** The ids of the registered hooks, in call order. */
    public synchronized List<String> ids() {
        return hooks.stream().map(Reg::id).toList();
    }

    /** A screen has been initialised: runs every active hook; a hook that throws is logged and the others still run. */
    public void afterInit(Screen screen) {
        List<Reg> snapshot;
        synchronized (this) {
            snapshot = List.copyOf(hooks);
        }
        if (snapshot.isEmpty()) return;
        ScreenInputs raw = wire.apply(screen);
        int gen;
        synchronized (inits) {
            gen = ++inits.computeIfAbsent(screen, k -> new int[1])[0];
        }
        for (Reg r : snapshot) {
            if (!active.test(r.owner())) continue;
            guard.run("hook:screen:" + r.id(), () -> r.hook().init(screen, guarded(r, raw, screen, gen)));
        }
    }

    /** Whether {@code gen} is the latest init of {@code screen}. */
    private boolean current(@Nullable Screen screen, int gen) {
        synchronized (inits) {
            int[] n = inits.get(screen);
            return n != null && n[0] == gen;
        }
    }

    private ScreenInputs guarded(Reg r, ScreenInputs raw, @Nullable Screen screen, int gen) {
        String gid = "hook:screen:" + r.id();
        return new ScreenInputs() {
            @Override
            public void allowClick(Click h) {
                raw.allowClick((s, e) -> !current(screen, gen) || allow(gid, r, () -> h.allow(s, e)));
            }

            @Override
            public void allowRelease(Click h) {
                raw.allowRelease((s, e) -> !current(screen, gen) || allow(gid, r, () -> h.allow(s, e)));
            }

            @Override
            public void allowDrag(Drag h) {
                raw.allowDrag((s, e, dx, dy) -> !current(screen, gen) || allow(gid, r, () -> h.allow(s, e, dx, dy)));
            }

            @Override
            public void allowScroll(Scroll h) {
                raw.allowScroll(
                        (s, x, y, sx, sy) -> !current(screen, gen) || allow(gid, r, () -> h.allow(s, x, y, sx, sy)));
            }

            @Override
            public void allowKey(Key h) {
                raw.allowKey((s, e) -> !current(screen, gen) || allow(gid, r, () -> h.allow(s, e)));
            }

            @Override
            public void allowChar(Char h) {
                raw.allowChar((s, e) -> !current(screen, gen) || allow(gid, r, () -> h.allow(s, e)));
            }

            @Override
            public void afterKey(Key h) {
                raw.afterKey((s, e) -> {
                    if (current(screen, gen) && active.test(r.owner())) guard.run(gid, () -> h.allow(s, e));
                    return true;
                });
            }

            @Override
            public void onRemove(Runnable h) {
                raw.onRemove(() -> {
                    if (current(screen, gen) && active.test(r.owner())) guard.run(gid, h);
                });
            }
        };
    }

    private boolean allow(String gid, Reg r, java.util.function.BooleanSupplier body) {
        if (!active.test(r.owner())) return true;
        return guard.call(gid, body::getAsBoolean, () -> true);
    }
}
