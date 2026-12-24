package com.drtheory.companion.app.host;

import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.api.v0.SettingRef;
import com.drtheory.companion.api.v0.fact.Fact;
import com.drtheory.companion.api.v0.fact.UiLayoutChanged;
import com.drtheory.companion.api.v0.fact.UiScaleChanged;
import com.drtheory.companion.api.v0.ui.UiContribution;
import com.drtheory.companion.api.v0.ui.UiHost;
import com.drtheory.companion.api.v0.ui.UiLayout;
import com.drtheory.companion.api.v0.ui.UiRegistry;
import com.drtheory.companion.api.v0.ui.UiSurface;
import com.drtheory.companion.core.config.Setting;
import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.core.diag.ModLog;
import com.drtheory.companion.core.id.Id;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.client.gui.screens.Screen;
import org.jspecify.annotations.Nullable;

/**
 * The UI contributions, vanilla replacements and host offers of every module, and the read-only {@link UiRegistry} the
 * bound host sees. A module that is not active contributes nothing: its contributions, replacements and offered hosts are
 * skipped, and {@link #removeOwner} drops what a module registered before it failed.
 */
public final class UiContributions implements UiRegistry {

    private static final ModLog LOG = ModLog.of(ModuleHost.CORE);

    private record Reg(Id owner, UiContribution c, long seq) {}

    private record Repl(Id owner, Id part, BooleanSupplier on) {}

    private record Offer(Id owner, UiHost host) {}

    private final Predicate<Id> active;
    private final Consumer<Fact> publisher;
    private final Predicate<Id> legacyReplaced;
    private final List<Reg> regs = new ArrayList<>();
    private final List<Repl> repls = new ArrayList<>();
    private final List<Offer> offers = new ArrayList<>();
    private final Set<Id> ids = new HashSet<>();
    private final Set<Id> dirty = new HashSet<>();
    private long seq;
    private volatile java.util.function.BiFunction<UiContribution, @Nullable Screen, @Nullable Screen> screenFactory =
            (c, parent) -> null;

    /**
     * {@code active} says whether an owner may contribute now; {@code publisher} takes the facts the core publishes for
     * the host; {@code legacyReplaced} answers for parts the core replaces itself (none now: the HUD
     * module declares its parts through {@code replaces}).
     */
    public UiContributions(Predicate<Id> active, Consumer<Fact> publisher, Predicate<Id> legacyReplaced) {
        this.active = active;
        this.publisher = publisher;
        this.legacyReplaced = legacyReplaced;
    }

    /** The module-facing registrar of {@code owner}. */
    ModuleContext.Ui forOwner(Id owner) {
        return new ModuleContext.Ui() {
            @Override
            public void contribute(UiContribution contribution) {
                register(owner, contribution);
            }

            @Override
            public void replaces(Id part, BooleanSupplier on) {
                synchronized (UiContributions.this) {
                    repls.add(new Repl(owner, part, on));
                }
            }

            @Override
            public void markDirty(Id contribution) {
                synchronized (UiContributions.this) {
                    dirty.add(contribution);
                }
            }

            @Override
            public void openScreen(Id contribution, @Nullable Screen parent) {
                Screen s = screen(contribution, parent);
                if (s != null) net.minecraft.client.Minecraft.getInstance().gui.setScreen(s);
            }

            @Override
            public @Nullable Screen screen(Id contribution, @Nullable Screen parent) {
                UiContribution c = screenOf(contribution);
                if (c == null) {
                    LOG.warn("ui", "{} opens the screen {}, which no running module contributes", owner, contribution);
                    return null;
                }
                return screenFactory.apply(c, parent);
            }

            @Override
            public UiLayout layout() {
                return com.drtheory.companion.hud.HostLayout.view();
            }

            @Override
            public void host(UiHost host) {
                synchronized (UiContributions.this) {
                    offers.add(new Offer(owner, host));
                }
            }
        };
    }

    /** Where {@code screen} and {@code openScreen} go: the core's bound-host call (set once by the module host). */
    void screenFactory(java.util.function.BiFunction<UiContribution, @Nullable Screen, @Nullable Screen> factory) {
        screenFactory = factory;
    }

    private synchronized @Nullable UiContribution screenOf(Id id) {
        for (Reg r : regs)
            if (r.c().id().equals(id) && r.c().surface().equals(UiSurface.SCREEN) && active.test(r.owner()))
                return r.c();
        return null;
    }

    private synchronized void register(Id owner, UiContribution c) {
        if (!ids.add(c.id())) throw new IllegalArgumentException("UI contribution already registered: " + c.id());
        regs.add(new Reg(owner, c, seq++));
    }

    /** Drops what {@code owner} registered. */
    synchronized void removeOwner(Id owner) {
        regs.removeIf(r -> {
            boolean mine = r.owner().equals(owner);
            if (mine) ids.remove(r.c().id());
            return mine;
        });
        repls.removeIf(r -> r.owner().equals(owner));
        offers.removeIf(o -> o.owner().equals(owner));
    }

    /** The hosts offered by the modules that run, in registration order. */
    synchronized List<UiHost> offered() {
        return offers.stream()
                .filter(o -> active.test(o.owner()))
                .map(Offer::host)
                .toList();
    }

    /** The module that offered {@code host} (the host's own module for the profiler zone), or the core. */
    synchronized Id ownerOf(UiHost host) {
        for (Offer o : offers) if (o.host() == host) return o.owner();
        return ModuleHost.CORE;
    }

    /** How many contributions the running modules have registered (what a missing host leaves unshown). */
    synchronized int count() {
        int n = 0;
        for (Reg r : regs) if (active.test(r.owner())) n++;
        return n;
    }

    @Override
    public synchronized List<UiContribution> contributions(Id surface) {
        return regs.stream()
                .filter(r -> r.c().surface().equals(surface) && active.test(r.owner()))
                .sorted(Comparator.comparingInt((Reg r) -> r.c().order()).thenComparingLong(Reg::seq))
                .map(Reg::c)
                .toList();
    }

    @Override
    public List<UiContribution> sidePanels(@Nullable Screen screen) {
        List<UiContribution> out = new ArrayList<>();
        for (UiContribution c : contributions(UiSurface.SCREEN_SIDE)) {
            Predicate<Screen> p = c.screen();
            try {
                if (screen == null || p == null || p.test(screen)) out.add(c);
            } catch (RuntimeException | LinkageError e) {
                LOG.error("ui", "screen predicate of {} failed", c.id(), e);
            }
        }
        return out;
    }

    @Override
    public boolean isVisible(UiContribution c) {
        SettingRef s = c.visible();
        return s == null || settingOn(s);
    }

    private static boolean settingOn(SettingRef ref) {
        if (ref instanceof Setting<?> s) return Boolean.TRUE.equals(s.get());
        for (Setting<?> s : Settings.all()) {
            if (s.category().equals(ref.category()) && s.key().equals(ref.key())) return Boolean.TRUE.equals(s.get());
        }
        return true;
    }

    @Override
    public synchronized boolean takeDirty(Id id) {
        return dirty.remove(id);
    }

    @Override
    public boolean isReplaced(Id part) {
        if (legacyReplaced.test(part)) return true;
        List<Repl> snapshot;
        synchronized (this) {
            snapshot = repls.stream()
                    .filter(r -> r.part().equals(part) && active.test(r.owner()))
                    .toList();
        }
        for (Repl r : snapshot) {
            try {
                if (r.on().getAsBoolean()) return true;
            } catch (RuntimeException | LinkageError e) {
                LOG.error("ui", "replaces({}) of {} failed", part, r.owner(), e);
            }
        }
        return false;
    }

    @Override
    public void layoutChanged(Id contribution) {
        publisher.accept(new UiLayoutChanged(contribution));
    }

    @Override
    public void scaleChanged(Id contribution) {
        publisher.accept(new UiScaleChanged(contribution));
    }
}
