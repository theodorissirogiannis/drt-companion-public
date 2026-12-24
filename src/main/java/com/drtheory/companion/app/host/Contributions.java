package com.drtheory.companion.app.host;

import com.drtheory.companion.api.v0.MapPackSource;
import com.drtheory.companion.api.v0.MapPackSources;
import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.api.v0.TickGate;
import com.drtheory.companion.core.diag.ModLog;
import com.drtheory.companion.core.diag.Perf;
import com.drtheory.companion.core.id.Id;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.resources.ResourceManager;
import org.jspecify.annotations.Nullable;

/**
 * The owner-tracked tick, reset and stop contributions. A module registers through its {@link Owner}; an owner that
 * is not active (disabled, crashed, unsatisfied) contributes nothing, and {@link #removeOwner} drops what a module
 * registered before it failed. Ticks run in ascending order (ties keep registration order); resets and stops run in
 * registration order. The computed tick list is cached until a registration or {@link #invalidate} changes it.
 */
public final class Contributions {

    private static final ModLog LOG = ModLog.of(ModuleHost.CORE);

    private record TickReg(Id owner, int order, long seq, TickEntry entry) {}

    private record Hook(Id owner, String id, Runnable run) {}

    private record PackReg(Id owner, int order, long seq, MapPackSource source) {}

    private final Predicate<Id> active;
    private final HudPhases hud;
    private final ScreenHooks screens;
    private final KeyRegistry keys;
    private final ChatHooks chat;
    private final UiContributions ui;
    private final ResourceReloads reloads;
    private final MenuRegistry menus = new MenuRegistry();
    private final SettingsRegistry settingsPages = new SettingsRegistry();
    private final InputRows inputs = new InputRows();
    private final FactRows facts = new FactRows();
    private final List<TickReg> ticks = new ArrayList<>();
    private final List<Hook> resets = new ArrayList<>();
    private final List<Hook> stops = new ArrayList<>();
    private final List<PackReg> packs = new ArrayList<>();
    private final Set<String> tickIds = new HashSet<>();
    private long seq;

    @Nullable
    private List<TickEntry> computed;

    /** {@code active} says whether an owner may contribute now. */
    public Contributions(Predicate<Id> active) {
        this(
                active,
                new HudPhases(),
                ScreenHooks.running(active),
                KeyRegistry.running(active),
                ResourceReloads.running(active));
    }

    /** With a HUD registry of its own (tests). */
    public Contributions(Predicate<Id> active, HudPhases hud) {
        this(active, hud, ScreenHooks.running(active), KeyRegistry.running(active), ResourceReloads.running(active));
    }

    /** With every registry of its own (tests). */
    public Contributions(
            Predicate<Id> active, HudPhases hud, ScreenHooks screens, KeyRegistry keys, ResourceReloads reloads) {
        this.active = active;
        this.hud = hud;
        this.screens = screens;
        this.keys = keys;
        this.chat = ChatHooks.running(active);
        this.ui = new UiContributions(
                active,
                f -> com.drtheory.companion.platform.input.Inputs.dispatcher().publish(f),
                id -> false);
        this.reloads = reloads;
    }

    /** The chat hooks of every module. */
    public ChatHooks chat() {
        return chat;
    }

    /** The UI contributions, vanilla replacements and host offers of every module. */
    public UiContributions ui() {
        return ui;
    }

    /** The screen hooks of every module. */
    public ScreenHooks screens() {
        return screens;
    }

    /** The key mappings of every module. */
    public KeyRegistry keys() {
        return keys;
    }

    /** The Modules menu entries of every module. */
    public MenuRegistry menus() {
        return menus;
    }

    /** The Settings pages of every module. */
    public SettingsRegistry settingsPages() {
        return settingsPages;
    }

    /** The input rows of every module. */
    public InputRows inputs() {
        return inputs;
    }

    /** The fact subscribers of every module. */
    public FactRows facts() {
        return facts;
    }

    /** The core's draw per HUD phase. */
    public HudPhases hud() {
        return hud;
    }

    /** The registrar of {@code owner}. */
    public Owner forOwner(Id owner) {
        return new Owner(owner);
    }

    /** Drops everything {@code owner} registered. */
    public synchronized void removeOwner(Id owner) {
        ticks.removeIf(t -> {
            boolean mine = t.owner().equals(owner);
            if (mine) tickIds.remove(t.entry().id());
            return mine;
        });
        resets.removeIf(h -> h.owner().equals(owner));
        stops.removeIf(h -> h.owner().equals(owner));
        computed = null;
        packs.removeIf(p -> p.owner().equals(owner));
        screens.removeOwner(owner);
        chat.removeOwner(owner);
        ui.removeOwner(owner);
        menus.removeOwner(owner);
        settingsPages.removeOwner(owner);
        inputs.removeOwner(owner);
        facts.removeOwner(owner);
    }

    /** The map pack sources of the active owners, in precedence order (the service the map reads). */
    public MapPackSources packSources() {
        return () -> {
            synchronized (this) {
                return packs.stream()
                        .filter(p -> active.test(p.owner()))
                        .sorted(Comparator.comparingInt(PackReg::order).thenComparingLong(PackReg::seq))
                        .map(PackReg::source)
                        .toList();
            }
        };
    }

    /** Recomputes the tick sequence on next use (an owner's state changed). */
    public synchronized void invalidate() {
        computed = null;
    }

    /** The tick sequence of the active owners, in run order. */
    public synchronized List<TickEntry> ticks() {
        List<TickEntry> c = computed;
        if (c == null) {
            c = ticks.stream()
                    .filter(t -> active.test(t.owner()))
                    .sorted(Comparator.comparingInt(TickReg::order).thenComparingLong(TickReg::seq))
                    .map(TickReg::entry)
                    .toList();
            computed = c;
        }
        return c;
    }

    /** The ids of the active owners' reset hooks, in run order. */
    public synchronized List<String> resetIds() {
        return resets.stream().filter(h -> active.test(h.owner())).map(Hook::id).toList();
    }

    /** Runs every active owner's reset hook, in registration order; a hook that throws is logged and skipped. */
    public void reset() {
        runAll(resets, "reset");
    }

    /** Runs every active owner's stop hook, in registration order; a hook that throws is logged and skipped. */
    public void stop() {
        runAll(stops, "stop");
    }

    private void runAll(List<Hook> hooks, String what) {
        List<Hook> snapshot;
        synchronized (this) {
            snapshot = hooks.stream().filter(h -> active.test(h.owner())).toList();
        }
        for (Hook h : snapshot) {
            try {
                h.run().run();
            } catch (RuntimeException | LinkageError e) {
                LOG.error("modules", "{} hook {} of {} failed", what, h.id(), h.owner(), e);
            }
        }
    }

    /**
     * What one owner registers. The host's own code uses {@link #tick} (a body that takes the client and a shared perf
     * timer); a module uses {@link #ticks()} and {@link #lifecycle()}, which name no Minecraft type.
     */
    public final class Owner {
        private final Id id;

        private Owner(Id id) {
            this.id = id;
        }

        /** Registers a tick entry; a second entry with the same {@code id} throws. */
        public void tick(String entryId, int order, TickGate gate, Perf.@Nullable Key perf, Consumer<Minecraft> body) {
            synchronized (Contributions.this) {
                if (!tickIds.add(entryId)) throw new IllegalArgumentException("tick id already registered: " + entryId);
                ticks.add(new TickReg(
                        id,
                        order,
                        seq++,
                        new TickEntry(entryId, gate, perf, body, Perf.contribution("tick", id.path(), entryId))));
                computed = null;
            }
        }

        /** Registers a disconnect hook. */
        public void onReset(String hookId, Runnable run) {
            synchronized (Contributions.this) {
                resets.add(new Hook(id, hookId, run));
            }
        }

        /** Registers a game-exit hook. */
        public void onStop(String hookId, Runnable run) {
            synchronized (Contributions.this) {
                stops.add(new Hook(id, hookId, run));
            }
        }

        /** The module-facing tick registrar. */
        public ModuleContext.Ticks ticks() {
            return new ModuleContext.Ticks() {
                @Override
                public void every(String entryId, int order, TickGate gate, Runnable body) {
                    tick(entryId, order, gate, null, mc -> body.run());
                }

                @Override
                public void every(String entryId, int order, TickGate gate, @Nullable String timer, Runnable body) {
                    tick(entryId, order, gate, timer == null ? null : Perf.keyById(timer), mc -> body.run());
                }
            };
        }

        /** The module-facing map pack source registrar. */
        public ModuleContext.MapPacks mapPacks() {
            return (order, source) -> {
                synchronized (Contributions.this) {
                    packs.add(new PackReg(id, order, seq++, source));
                }
            };
        }

        /** The module-facing UI registrar. */
        public ModuleContext.Ui ui() {
            return ui.forOwner(id);
        }

        /** The module-facing screen registrar. */
        public ModuleContext.Screens screens() {
            return screens.forOwner(id);
        }

        /** The module-facing chat registrar. */
        public ModuleContext.Chat chat() {
            return chat.forOwner(id);
        }

        /** The module-facing menu registrar. */
        public ModuleContext.Menus menus() {
            return menus.forOwner(id);
        }

        /** The module-facing Settings page registrar. */
        public ModuleContext.SettingsPages settings() {
            return settingsPages.forOwner(id);
        }

        /** The module-facing input row registrar. */
        public ModuleContext.Inputs inputs() {
            return inputs.forOwner(id);
        }

        /** The module-facing fact subscriber registrar. */
        public ModuleContext.Facts facts() {
            return facts.forOwner(id);
        }

        /** The module-facing key registrar. */
        public ModuleContext.Keys keys() {
            return keys.forOwner(id);
        }

        /** The module-facing lifecycle registrar. */
        public ModuleContext.Lifecycle lifecycle() {
            return new ModuleContext.Lifecycle() {
                @Override
                public void onReset(String hookId, Runnable reset) {
                    Owner.this.onReset(hookId, reset);
                }

                @Override
                public void onStop(String hookId, Runnable stop) {
                    Owner.this.onStop(hookId, stop);
                }

                @Override
                public void onResourceReload(String reloadId, Consumer<ResourceManager> reload) {
                    reloads.add(id, reloadId, reload);
                }
            };
        }
    }
}
