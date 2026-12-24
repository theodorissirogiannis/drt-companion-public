package com.drtheory.companion.app.host;

import com.drtheory.companion.api.v0.Issue;
import com.drtheory.companion.api.v0.ui.UiHost;
import com.drtheory.companion.core.diag.ModLog;
import com.drtheory.companion.core.diag.Perf;
import com.drtheory.companion.core.id.Id;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.client.gui.screens.Screen;
import org.jspecify.annotations.Nullable;

/**
 * Binds exactly one of the offered UI hosts, at launch. The choice: the config {@code ui.host} when it names an offered
 * host; else {@link UiHost#STANDARD} when offered; else the only host offered; else none. The binding does not change until
 * the next launch. Every call into the host is guarded (a throw is logged and swallowed) and timed under the profiler zone
 * {@code drtcompanion:<host module>/ui}. With no host bound and contributions registered, Diagnostics shows "No UI host".
 */
public final class UiHosts {

    private static final ModLog LOG = ModLog.of(ModuleHost.CORE);
    public static final Id NO_HOST_ISSUE = Id.of("core", "ui", "no_host");

    private final UiContributions registry;
    private final Supplier<@Nullable String> configured;
    private volatile @Nullable UiHost bound;
    private volatile Perf.@Nullable Key zone;

    /** {@code configured} reads the config {@code ui.host} (null when unset). */
    public UiHosts(UiContributions registry, Supplier<@Nullable String> configured) {
        this.registry = registry;
        this.configured = configured;
    }

    /** Picks and binds the host (once, after every module has registered); the host's {@code bind} is guarded. */
    public void bind() {
        if (bound != null) return;
        List<UiHost> offered = registry.offered();
        UiHost pick = choose(offered);
        if (pick == null) {
            if (!offered.isEmpty()) LOG.warn("ui", "several UI hosts offered and none chosen: {}", ids(offered));
            return;
        }
        bound = pick;
        zone = Perf.contribution("ui", registry.ownerOf(pick).path(), "ui");
        LOG.info("ui", "UI host {} bound", pick.id());
        call("bind", h -> h.bind(registry));
        com.drtheory.companion.hud.HostLayout.bind(pick.layout());
    }

    private @Nullable UiHost choose(List<UiHost> offered) {
        String want = configured.get();
        if (want != null) {
            for (UiHost h : offered) if (h.id().toString().equals(want)) return h;
            LOG.warn("ui", "the configured UI host {} is not offered", want);
        }
        for (UiHost h : offered) if (h.id().equals(UiHost.STANDARD)) return h;
        return offered.size() == 1 ? offered.get(0) : null;
    }

    private static String ids(List<UiHost> hosts) {
        return hosts.stream().map(h -> h.id().toString()).toList().toString();
    }

    /** The Move HUD editor of the bound host, shown over {@code from}; {@code from} itself when there is none. */
    public Screen layoutEditor(Screen from) {
        Screen[] out = {from};
        call("layoutEditor", h -> {
            Screen s = h.layoutEditor(from);
            if (s != null) out[0] = s;
        });
        return out[0];
    }

    /** Opens the Move HUD editor of the bound host over the current screen (nothing when there is no host). */
    public void openLayoutEditor() {
        call("openLayoutEditor", UiHost::openLayoutEditor);
    }

    /** The game screen of the SCREEN contribution {@code c} in the bound host; null when there is no host (the Diagnostics issue shows). */
    public @Nullable Screen screen(com.drtheory.companion.api.v0.ui.UiContribution c, @Nullable Screen parent) {
        java.util.List<Screen> out = new java.util.ArrayList<>();
        call("screen", h -> {
            Screen s = h.screen(c, parent);
            if (s != null) out.add(s);
        });
        return out.isEmpty() ? null : out.get(0);
    }

    /** The bound host, or null. */
    public @Nullable UiHost bound() {
        return bound;
    }

    /** The ids of the hosts offered by the modules that run (what the Modules tab lets the player pick from). */
    public List<Id> offeredIds() {
        return registry.offered().stream().map(UiHost::id).toList();
    }

    /** The hosts offered by the modules that run, in registration order. */
    public List<UiHost> offeredHosts() {
        return registry.offered();
    }

    /** The host the config {@code ui.host} names (an id string such as {@code drtcompanion:ui_host}), or null when unset. */
    public static @Nullable String configuredHost() {
        return ModuleHost.configuredUiHost();
    }

    /** Writes the config {@code ui.host}: the host bound at the next launch. */
    public static void choose(Id host) {
        com.drtheory.companion.core.config.CompanionConfig.cat("ui").addProperty("host", host.toString());
        com.drtheory.companion.core.config.CompanionConfig.save();
    }

    /** The contributions no host shows: their number while no host is bound, else 0. */
    public int unshown() {
        return bound == null ? registry.count() : 0;
    }

    /** The Diagnostics issue for {@code unshown} contributions: "No UI host: N elements not shown". */
    public static Issue noHostIssue(int unshown) {
        return new Issue(
                NO_HOST_ISSUE,
                ModuleHost.CORE,
                Issue.Severity.WARN,
                "drtcompanion.health.ui.noHost.title",
                List.of(Integer.toString(unshown)),
                "drtcompanion.health.ui.noHost.detail",
                List.of(),
                List.of());
    }

    /**
     * Runs {@code body} on the bound host under the guard and the profiler zone; false when there is no host or it threw.
     * The core calls the host only through this.
     */
    public boolean call(String what, Consumer<UiHost> body) {
        UiHost h = bound;
        Perf.Key key = zone;
        if (h == null || key == null) return false;
        long t = Perf.begin(key);
        try {
            body.accept(h);
            return true;
        } catch (RuntimeException | LinkageError e) {
            LOG.error("ui", "UI host {} failed in {}", h.id(), what, e);
            return false;
        } finally {
            Perf.finish(key, t);
        }
    }
}
