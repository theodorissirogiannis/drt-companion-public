package com.drtheory.companion.app;

import com.drtheory.companion.api.v0.MapPackSources;
import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.api.v0.TickGate;
import com.drtheory.companion.app.host.Contributions;
import com.drtheory.companion.app.host.FabricHost;
import com.drtheory.companion.app.host.KeyRegistry;
import com.drtheory.companion.app.host.ModuleHost;
import com.drtheory.companion.app.host.ModuleStates;
import com.drtheory.companion.app.host.TickEntry;
import com.drtheory.companion.core.config.AdvancedMapSettings;
import com.drtheory.companion.core.config.CompanionConfig;
import com.drtheory.companion.core.diag.Perf;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.core.io.Guard;
import com.drtheory.companion.platform.hudtext.BarDescriber;
import com.drtheory.companion.platform.hudtext.DrBarsState;
import com.drtheory.companion.platform.hudtext.DrHudText;
import com.drtheory.companion.platform.hudtext.PlayerArea;
import com.drtheory.companion.platform.input.Inputs;
import com.drtheory.companion.platform.item.ItemRefusal;
import com.drtheory.companion.platform.item.ItemRefusals;
import com.drtheory.companion.platform.session.SessionHooks;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.util.profiling.Profiler;
import org.jspecify.annotations.Nullable;

/**
 * The composition root: what starts, in which order ({@link #INIT}), and the loops that run the modules' tick, reset
 * and stop contributions ({@link Contributions}; the official ones are in {@link CoreContributions}). The order is
 * the behaviour (several callbacks share Fabric events and state), so a test pins it.
 */
public final class Features {

    /**
     * One startup entry.
     *
     * @param id name shown in the pinned sequence
     */
    record Init(String id, Consumer<ModuleContext> run) {}

    /**
     * Startup, in order: what needs Fabric (each {@code init} registers the feature's own callbacks). What does not is
     * in {@link Wiring}.
     */
    static final List<Init> INIT = List.of(
            new Init("session", ctx -> SessionControl.init()),
            new Init("key-actions", ctx -> KeyActions.register(ctx, keys())),
            new Init("dr-glyph-table", DrHudText::init));

    /** The contributions of the running game; set by {@link #init}. */
    private static volatile @Nullable Contributions contributions;

    private Features() {}

    /** The exclusive end of the run of consecutive entries from {@code i} that share its timer (i + 1 when untimed). */
    static int groupEnd(List<TickEntry> ticks, int i) {
        Perf.Key perf = ticks.get(i).perf();
        int end = i + 1;
        while (perf != null && end < ticks.size() && ticks.get(end).perf() == perf) end++;
        return end;
    }

    private static KeyRegistry keys() {
        return Objects.requireNonNull(contributions).keys();
    }

    /** Forgets every feature's world: the last listener of {@code SessionLeft} (see {@code InputTable}). */
    static void resetAll() {
        Contributions c = contributions;
        if (c != null) c.reset();
    }

    /**
     * Registers the official features' hooks through the core's module context ({@link #INIT}, in order: the stops
     * they register run before the core's own), then the core's contributions (before the modules', so a failing
     * module never shadows them), starts the modules, and hooks the host's listeners (screens, stop, tick) into
     * Fabric. Only the host registers Fabric events for a module: its screen hooks, keys and reload listeners go
     * through the context.
     */
    public static void init(ModuleHost host) {
        Contributions c = host.contributions();
        contributions = c;
        ModuleContext core = host.coreContext();
        core.services().provide(MapPackSources.class, c.packSources());
        core.services().provide(BarDescriber.class, bar -> DrHudText.parse(bar).describe(true));
        core.services().provide(PlayerArea.class, () -> {
            DrBarsState.Player pl = DrBarsState.player();
            return pl == null || pl.area == null ? "" : pl.area;
        });
        Perf.zones(new Perf.Zones() {
            @Override
            public void push(String name) {
                Profiler.get().push(name);
            }

            @Override
            public void pop() {
                Profiler.get().pop();
            }
        });
        FabricHost.installScreens(c.screens());
        // The item modules ask the protection module's veto; a protection that is present but did not come up refuses.
        ItemRefusals.bind(
                core.services().ref(ItemRefusal.class), () -> ModuleStates.state(Id.of("protection")) != null);
        for (Init i : INIT) i.run().accept(core);
        CoreContributions.register(c.forOwner(ModuleHost.CORE));
        CompanionConfig.extend(new CompanionConfig.Extension() {
            @Override
            public void synced() {
                host.switchesChanged();
            }
        });
        SessionHooks.gate(host::isActive);
        host.start();
        SessionHooks.launched(); // what the modules open once the game's data folder is known (the map's stores)
        SessionControl.initRun(); // the run recorder the run module installed opens its folder
        ModuleStates.install(host);
        FabricHost.installLifecycle(c::stop);
        ClientTickEvents.END_CLIENT_TICK.register(Features::tick);
    }

    /** What the tick loop asks of the outside world; the loop's decisions are tested against a recording one. */
    interface TickEnv {
        /** Whether "Pause world sampling" is off; read at most once per tick, before the first SAMPLING entry. */
        boolean sampling();

        /** Whether the EVERY_200 gate is open (a world is loaded and the game time is a multiple of 200). */
        boolean every200();

        /** Starts a perf measurement. */
        long perfStart();

        /** Ends the measurement of {@code sub} begun at {@code start}. */
        void perfEnd(Perf.Key sub, long start);

        /** Runs one entry. */
        void run(TickEntry t);
    }

    /** One client tick: every entry in order; an exception ends the tick (as before, nothing catches it here). */
    static void tick(Minecraft mc) {
        Inputs.tick();
        PerfWindow.tick();
        ModuleStates.health().tick(); // the modules' conditions, at most once a second
        Contributions c = contributions;
        if (c == null) return;
        run(c.ticks(), new TickEnv() {
            @Override
            public boolean sampling() {
                return AdvancedMapSettings.sampling();
            }

            @Override
            public boolean every200() {
                return mc.level != null && mc.level.getGameTime() % 200 == 0;
            }

            @Override
            public long perfStart() {
                return Perf.start();
            }

            @Override
            public void perfEnd(Perf.Key sub, long start) {
                Perf.end(sub, start);
            }

            @Override
            public void run(TickEntry t) {
                long s = Perf.begin(t.key());
                try {
                    t.body().accept(mc);
                } finally {
                    Perf.finish(t.key(), s);
                }
            }
        });
    }

    /** The tick loop: gates, perf start / end around a group of entries sharing a timer, and the entry calls. */
    static void run(List<TickEntry> ticks, TickEnv env) {
        run(ticks, env, Guard.shared());
    }

    /** The tick loop with its own failure counts: an entry that throws is logged and skipped, and off after repeated failures. */
    static void run(List<TickEntry> ticks, TickEnv env, Guard guard) {
        int sampling = -1; // read on first use: 1 sampling, 0 paused
        long start = 0L;
        for (int i = 0; i < ticks.size(); i++) {
            TickEntry t = ticks.get(i);
            boolean timed = t.perf() != null && (i == 0 || ticks.get(i - 1).perf() != t.perf());
            if (t.gate() == TickGate.SAMPLING && sampling < 0) sampling = env.sampling() ? 1 : 0;
            if (timed) start = env.perfStart();
            boolean open = switch (t.gate()) {
                case NONE -> true;
                case SAMPLING -> sampling == 1;
                case EVERY_200 -> env.every200();
            };
            if (open) runGuarded(t, env, guard);
            boolean lastOfGroup = t.perf() != null
                    && (i + 1 == ticks.size() || ticks.get(i + 1).perf() != t.perf());
            if (lastOfGroup) env.perfEnd(t.perf(), start);
        }
    }

    private static void runGuarded(TickEntry t, TickEnv env, Guard guard) {
        guard.run("tick:" + t.id(), Guard.Kind.TICK, Guard.FailMode.PASS, () -> env.run(t));
    }
}
