package com.drtheory.companion.app.host;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.api.v0.DrtModule;
import com.drtheory.companion.api.v0.Issue;
import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.api.v0.ModuleDescriptor;
import com.drtheory.companion.api.v0.ui.ThemeRole;
import com.drtheory.companion.core.config.ModuleSwitches;
import com.drtheory.companion.core.diag.ModLog;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.core.io.DataDirs;
import com.drtheory.companion.core.io.Guard;
import com.drtheory.companion.platform.session.SessionHooks;
import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.entrypoint.EntrypointContainer;
import org.jspecify.annotations.Nullable;

/**
 * Finds the modules ({@code drtcompanion:module} entrypoints) and runs their lifecycle in two phases: every
 * {@link DrtModule#register} first, then validation, then activation. A throw in a constructor, {@code descriptor()} or
 * {@code register()} marks only that module CRASHED (its registrations are removed). The base is the pseudo-module
 * {@code drtcompanion:core}: always active, never disabled; its id is taken, so a module with that id is UNSATISFIED
 * (a duplicate id: the first module with an id wins, a later one is UNSATISFIED and does not register).
 * Validation: a {@code requires} that is unknown, or not active, or on a cycle makes the module UNSATISFIED (with its
 * registrations removed); an unknown {@code uses} is only a warning.
 */
public final class ModuleHost {

    /** The entrypoint of the modules in {@code fabric.mod.json}. */
    public static final String ENTRYPOINT = "drtcompanion:module";

    /** The pseudo-module of the base. */
    public static final Id CORE = Id.of("core");

    private static final String OFF = "registered, switched off";
    private static final String OFF_DEFAULT = "registered, off by default";

    private static final ModLog LOG = ModLog.of(CORE);

    /** One discovered entrypoint: {@code create} constructs the module and may throw. */
    public record Candidate(String origin, Supplier<DrtModule> create) {}

    private static final class Mod {
        final String origin;

        @Nullable
        Id id;

        @Nullable
        DrtModule module;

        @Nullable
        ModuleDescriptor descriptor;

        ModuleState state = ModuleState.DISCOVERED;
        String reason = "";

        /** Registered at launch while switched off: its registrations exist and wait for the switch. */
        boolean registered;

        /** The player's switch now (read at load, refreshed by {@link ModuleHost#switchesChanged}). */
        volatile boolean on = true;

        Mod(String origin) {
            this.origin = origin;
        }

        void fail(ModuleState to, String why) {
            state = to;
            reason = why;
        }
    }

    private final Supplier<List<Candidate>> discovery;
    private final Map<Id, Mod> byId = new LinkedHashMap<>();
    private final List<Mod> all = new ArrayList<>();
    private final ServiceRegistry services = new ServiceRegistry(this::isActive);
    private final Contributions contributions;

    private final BooleanSupplier inSession;
    private final UiHosts uiHosts;
    private final UiSurfaces uiSurfaces;
    private final Health health = new Health(this::isActive, System::currentTimeMillis);

    /** A host whose session signal is always on (tests and tools). */
    public ModuleHost(Supplier<List<Candidate>> discovery) {
        this(discovery, () -> true);
    }

    /**
     * {@code inSession} says whether a game session is under way (a world is joined): a {@code SESSION} module runs
     * only while it is, an {@code ALWAYS} module whenever it is switched on.
     */
    public ModuleHost(Supplier<List<Candidate>> discovery, BooleanSupplier inSession) {
        this(discovery, inSession, FabricKeys::make);
    }

    /** As above, with {@code maker} registering the key mappings with the game (tests pass a recording one). */
    ModuleHost(Supplier<List<Candidate>> discovery, BooleanSupplier inSession, KeyRegistry.Maker maker) {
        this.discovery = discovery;
        this.inSession = inSession;
        this.contributions = new Contributions(
                this::isActive,
                new HudPhases(),
                ScreenHooks.running(this::isActive),
                new KeyRegistry(this::isActive, Guard.shared(), maker),
                ResourceReloads.running(this::isActive));
        this.uiHosts = new UiHosts(contributions.ui(), ModuleHost::configuredUiHost);
        contributions.ui().screenFactory(uiHosts::screen);
        this.uiSurfaces = UiSurfaces.running(uiHosts);
        contributions.hud().afterPhase(uiSurfaces::overlay);
        contributions.hud().onlyWhen(() -> uiHosts.bound() != null);
        contributions.screens().forOwner(CORE).afterInit("ui-host", uiSurfaces::hookScreen);
        health.condition(
                CORE, UiHosts.NO_HOST_ISSUE, () -> uiHosts.unshown() > 0, () -> UiHosts.noHostIssue(uiHosts.unshown()));
    }

    /** Where the core calls the bound UI host (install its screen and slot hooks with {@code GameHooks}). */
    public UiSurfaces uiSurfaces() {
        return uiSurfaces;
    }

    /** The UI host binding (one host, chosen at launch). */
    public UiHosts uiHosts() {
        return uiHosts;
    }

    static @Nullable String configuredUiHost() {
        com.google.gson.JsonObject ui = com.drtheory.companion.core.config.CompanionConfig.peek("ui");
        try {
            return ui == null || !ui.has("host") ? null : ui.get("host").getAsString();
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** The open health issues: what the modules report and what the host raises for a module that did not come up. */
    public Health health() {
        return health;
    }

    /** The tick, reset and stop contributions of every module (and of the core, which is always active). */
    public Contributions contributions() {
        return contributions;
    }

    /** The discovery of the running game: every {@code drtcompanion:module} entrypoint of every mod. */
    public static List<Candidate> fabricCandidates() {
        List<Candidate> out = new ArrayList<>();
        for (EntrypointContainer<DrtModule> c :
                FabricLoader.getInstance().getEntrypointContainers(ENTRYPOINT, DrtModule.class)) {
            out.add(new Candidate(c.getProvider().getMetadata().getId(), c::getEntrypoint));
        }
        return out;
    }

    /** Runs the whole lifecycle once and logs one line per module. */
    public List<ModuleInfo> start() {
        List<Candidate> candidates;
        try {
            candidates = discovery.get();
        } catch (RuntimeException | LinkageError e) {
            LOG.error("modules", "module discovery failed", e);
            candidates = List.of();
        }
        for (Candidate c : candidates) discover(c);
        for (Mod m : all) if (m.state == ModuleState.DISCOVERED) register(m);
        for (Mod m : all) {
            if (m.state == ModuleState.REGISTERED && !m.on) {
                m.registered = true;
                m.fail(
                        ModuleState.DISABLED,
                        m.descriptor != null && !m.descriptor.defaultEnabled() ? OFF_DEFAULT : OFF);
            }
        }
        validate();
        for (Mod m : all) if (m.state == ModuleState.REGISTERED) m.state = ModuleState.ACTIVE;
        contributions.invalidate();
        uiHosts.bind();
        syncIssues();
        List<ModuleInfo> out = infos();
        for (ModuleInfo i : out) {
            LOG.info(
                    "module",
                    "{} {} {}",
                    i.id() == null ? "(unknown, from " + i.origin() + ")" : i.id(),
                    i.state(),
                    i.reason());
        }
        return out;
    }

    /** The outcome of every module as it is now (the core first). */
    public List<ModuleInfo> infos() {
        List<ModuleInfo> out = new ArrayList<>();
        out.add(new ModuleInfo(CORE, "drtcompanion", ModuleState.ACTIVE, ""));
        for (Mod m : all)
            out.add(new ModuleInfo(m.id, m.origin, m.state, m.reason.isEmpty() ? waitingReason(m) : m.reason));
        return out;
    }

    /** Why a module is not holding although it came up: its parent or a required module is off ("" when it holds). */
    private String waitingReason(Mod m) {
        if (m.state != ModuleState.ACTIVE || !m.on || m.id == null) return "";
        Waiting w = waiting(m.id);
        if (w == null) return "";
        StringBuilder sb = new StringBuilder(w.parent() ? "waiting for parent " : "waiting for ");
        for (int i = 0; i < w.ids().size(); i++)
            sb.append(i == 0 ? "" : ", ").append(w.ids().get(i));
        return sb.toString();
    }

    private boolean switchDefault(Id id) {
        for (SettingsRegistry.Switchable s : contributions.settingsPages().switchables())
            if (s.id().equals(id)) return s.defaultEnabled();
        return true;
    }

    /**
     * What keeps a module from running: its parent ({@code parent}) or the required modules that are not active.
     * {@code absent}: the parent is neither a loaded module nor a declared switch (the jar does not have it).
     */
    public record Waiting(boolean parent, List<Id> ids, boolean absent) {
        public Waiting(boolean parent, List<Id> ids) {
            this(parent, ids, false);
        }
    }

    /** What {@code id} waits for, or null (the core, an unknown id, or nothing is missing). */
    public @Nullable Waiting waiting(Id id) {
        Mod m = byId.get(id);
        ModuleDescriptor d = m == null ? null : m.descriptor;
        if (d == null) return null;
        Id parent = d.parent();
        if (parent != null && !parentHolds(parent, new HashSet<>(), false))
            return new Waiting(
                    true,
                    List.of(parent),
                    !byId.containsKey(parent) && !contributions.settingsPages().hasSwitchable(parent));
        List<Id> missing = new ArrayList<>();
        for (Id r : d.requires()) if (!CORE.equals(r) && !isActive(r)) missing.add(r);
        return missing.isEmpty() ? null : new Waiting(false, missing);
    }

    /** The language key of the module's name from its descriptor, or null. */
    public @Nullable String nameKey(Id id) {
        Mod m = byId.get(id);
        return m == null || m.descriptor == null ? null : m.descriptor.nameKey();
    }

    /** The descriptor of the module {@code id}, or null (the core, an unknown id, a module that crashed while loading). */
    public @Nullable ModuleDescriptor descriptor(Id id) {
        Mod m = byId.get(id);
        return m == null ? null : m.descriptor;
    }

    /**
     * Gives a CRASHED module another go for this session: it registers again and, when that works and its requirements
     * are active, becomes ACTIVE. Returns the state after; any other state is left alone.
     */
    public @Nullable ModuleState reenable(Id id) {
        Mod m = byId.get(id);
        if (m == null) return null;
        if (m.state == ModuleState.CRASHED && m.module != null) {
            m.state = ModuleState.DISCOVERED;
            m.reason = "";
            register(m);
            activate(m);
            contributions.invalidate();
            syncIssues();
        }
        return m.state;
    }

    private void activate(Mod m) {
        if (m.state != ModuleState.REGISTERED) return;
        String why = m.descriptor == null ? null : missing(m.descriptor);
        if (why != null) unsatisfy(m, why);
        else m.state = ModuleState.ACTIVE;
    }

    /**
     * The player changed a module switch (the config was synced): a module that was off at launch and is now on
     * registers and becomes ACTIVE; the others pick the new switch up at once. Nothing is torn down: a module that is
     * switched off keeps its registrations and its data, and contributes nothing until it is switched on again.
     */
    public void switchesChanged() {
        for (Mod m : all) {
            Id id = m.id;
            ModuleDescriptor d = m.descriptor;
            if (id == null || d == null) continue;
            m.on = switchedOn(id.toString(), d);
            if (m.on && m.state == ModuleState.DISABLED && m.module != null) {
                m.reason = "";
                if (m.registered) {
                    m.state = ModuleState.REGISTERED;
                } else {
                    m.state = ModuleState.DISCOVERED;
                    register(m);
                }
                activate(m);
            }
        }
        contributions.invalidate();
        syncIssues();
        for (Mod m : all) {
            if (m.id != null && m.registered && m.state == ModuleState.ACTIVE) SessionHooks.activated(m.id);
        }
    }

    /**
     * The issues the host raises for the modules (owner: the core, so they stay visible): a module that crashed (with Re-enable)
     * and one that is unsatisfied (a note with what it waits for). A module that is off or came up has none.
     */
    private void syncIssues() {
        for (Mod m : all) {
            Id crashed = issueId("crashed", m);
            Id unsatisfied = issueId("unsatisfied", m);
            String name = m.id == null ? m.origin : ModuleNames.of(m.id, nameKey(m.id));
            if (m.state == ModuleState.CRASHED) {
                Id module = m.id;
                Issue.Fix[] fixes = module == null || m.module == null
                        ? new Issue.Fix[0]
                        : new Issue.Fix[] {new Issue.Fix("drtcompanion.menu.modReenable", () -> reenable(module))};
                health.raise(new Issue(
                        crashed,
                        CORE,
                        Issue.Severity.ERROR,
                        "drtcompanion.health.module.crashed.title",
                        List.of(name),
                        "drtcompanion.health.module.crashed.detail",
                        List.of(m.reason),
                        List.of(fixes)));
            } else {
                health.clear(crashed);
            }
            if (m.state == ModuleState.UNSATISFIED && m.id != null) {
                health.raise(new Issue(
                        unsatisfied,
                        CORE,
                        Issue.Severity.INFO,
                        "drtcompanion.health.module.unsatisfied.title",
                        List.of(name),
                        "drtcompanion.health.module.unsatisfied.detail",
                        List.of(ModuleNames.waiting(waiting(m.id))),
                        List.of()));
            } else {
                health.clear(unsatisfied);
            }
        }
        health.touch();
    }

    /** {@code drtcompanion:core/<kind>/<module>}: the module's id with the colon and slashes as underscores. */
    private static Id issueId(String kind, Mod m) {
        String of =
                m.id == null ? m.origin : m.id.namespace() + "_" + m.id.path().replace('/', '_');
        return Id.of("core", kind, of.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9_]", "_"));
    }

    /**
     * Whether {@code id} is active now (registered, satisfied and switched on); the core always is. A module whose
     * {@code requires} is switched off after launch stops with it and starts again with it.
     */
    public boolean isActive(Id id) {
        return isActive(id, new HashSet<>());
    }

    private boolean isActive(Id id, Set<Id> path) {
        if (CORE.equals(id)) return true;
        Mod m = byId.get(id);
        return m != null && m.state == ModuleState.ACTIVE && m.on && requiresHold(m, path, false);
    }

    /**
     * Whether every module {@code m} requires holds now (active, or running) and its parent (if any) is on; cycle-safe
     * (a requires cycle never registers; a parent cycle is cut by the path).
     */
    private boolean requiresHold(Mod m, Set<Id> path, boolean forRuns) {
        ModuleDescriptor d = m.descriptor;
        if (d == null || m.id == null || !path.add(m.id)) return true;
        try {
            for (Id r : d.requires()) {
                if (CORE.equals(r)) continue;
                if (!(forRuns ? runs(r, path) : isActive(r, path))) return false;
            }
            Id parent = d.parent();
            return parent == null || parentHolds(parent, path, forRuns);
        } finally {
            path.remove(m.id);
        }
    }

    /**
     * Whether a parent holds: a module is active (or runs); any other switch id (a contribution such as
     * {@code drtcompanion:hud/chat_feed}) is on in the config.
     */
    private boolean parentHolds(Id parent, Set<Id> path, boolean forRuns) {
        if (byId.containsKey(parent)) return forRuns ? runs(parent, path) : isActive(parent, path);
        if (!contributions.settingsPages().hasSwitchable(parent))
            return false; // neither a module nor a declared switch
        return ModuleSwitches.enabled(parent.toString(), switchDefault(parent));
    }

    /** Whether the switch {@code id} (a module or a switchable contribution) is on and, for a module, runs now. */
    public boolean switchRuns(Id id) {
        return byId.containsKey(id) ? runs(id) : parentHolds(id, new HashSet<>(), true);
    }

    /**
     * Whether the input rows and mixin policies owned by {@code id} may run. Switched off or unsatisfied: no. A
     * module that crashed in {@code register} still answers yes: its rows are base code and do not depend on what
     * registration declared, and a fail-closed row (the protection lock) must never silently drop. An id the host does
     * not know (a base owner) always runs. A module whose activation is {@code SESSION} also needs a session; this
     * gates input rows and mixin policies only (ticks and HUD need a world anyway, and disconnect and exit hooks
     * must still run when the session is already gone).
     */
    public boolean runs(Id id) {
        return runs(id, new HashSet<>());
    }

    private boolean runs(Id id, Set<Id> path) {
        Mod m = byId.get(id);
        if (m == null) return true;
        if (!m.on || m.state == ModuleState.UNSATISFIED) return false;
        ModuleDescriptor d = m.descriptor;
        boolean session = d == null || d.activation() == ModuleDescriptor.Activation.ALWAYS || inSession.getAsBoolean();
        return session && requiresHold(m, path, true);
    }

    /** The state of {@code id} after {@link #start}, or null for an unknown id. */
    public @Nullable ModuleState state(Id id) {
        if (CORE.equals(id)) return ModuleState.ACTIVE;
        Mod m = byId.get(id);
        return m == null ? null : m.state;
    }

    /** A required module (the standard UI host) is on whatever the file says and whatever safe mode or a bisect holds off. */
    private static boolean switchedOn(String id, ModuleDescriptor d) {
        return d.required() || ModuleSwitches.enabled(id, d.defaultEnabled());
    }

    private void discover(Candidate c) {
        Mod m = new Mod(c.origin());
        all.add(m);
        try {
            m.module = c.create().get();
            m.descriptor = m.module.descriptor();
            m.id = m.descriptor.id();
            m.on = switchedOn(m.id.toString(), m.descriptor);
        } catch (RuntimeException | LinkageError e) {
            LOG.error("modules", "module from {} crashed while loading", c.origin(), e);
            m.fail(ModuleState.CRASHED, "load: " + e);
            return;
        }
        Id id = m.id;
        if (CORE.equals(id) || byId.containsKey(id)) {
            m.fail(ModuleState.UNSATISFIED, "duplicate id " + id);
        } else {
            byId.put(id, m);
        }
    }

    private void register(Mod m) {
        Id id = m.id;
        DrtModule module = m.module;
        if (id == null || module == null) return;
        try {
            module.register(context(id));
            m.state = ModuleState.REGISTERED;
        } catch (RuntimeException | LinkageError e) {
            LOG.error("modules", "module {} crashed in register", id, e);
            services.removeOwner(id);
            contributions.removeOwner(id);
            m.fail(ModuleState.CRASHED, "register: " + e);
        }
    }

    /** The context of the core's own contributions (always active); the official features register through it. */
    public ModuleContext coreContext() {
        return context(CORE);
    }

    private ModuleContext context(Id id) {
        ModuleContext.Services s = services.forOwner(id);
        Contributions.Owner owner = contributions.forOwner(id);
        java.util.Set<String> tokenNames = new java.util.HashSet<>();
        ModuleContext.Health healthOwner = health.forOwner(id);
        return new ModuleContext() {
            @Override
            public Id module() {
                return id;
            }

            @Override
            public @org.jspecify.annotations.Nullable File dataDir() {
                return DataDirs.of(id.module());
            }

            @Override
            public Services services() {
                return s;
            }

            @Override
            public Ticks ticks() {
                return owner.ticks();
            }

            @Override
            public Lifecycle lifecycle() {
                return owner.lifecycle();
            }

            @Override
            public Ui ui() {
                return owner.ui();
            }

            @Override
            public Screens screens() {
                return owner.screens();
            }

            @Override
            public Chat chat() {
                return owner.chat();
            }

            @Override
            public Keys keys() {
                return owner.keys();
            }

            @Override
            public Inputs inputs() {
                return owner.inputs();
            }

            @Override
            public Facts facts() {
                return owner.facts();
            }

            @Override
            public Menus menus() {
                return owner.menus();
            }

            @Override
            public SettingsPages settings() {
                return owner.settings();
            }

            @Override
            public MapPacks mapPacks() {
                return owner.mapPacks();
            }

            @Override
            public Health health() {
                return healthOwner;
            }

            @Override
            public Theme theme() {
                return new Theme() {
                    @Override
                    public ColourToken colour(String name, int defaultArgb) {
                        declare(name);
                        return ColourToken.of(id, name, defaultArgb);
                    }

                    @Override
                    public ColourToken colour(String name, int defaultArgb, ThemeRole role) {
                        declare(name);
                        return ColourToken.of(id, name, defaultArgb, role);
                    }

                    private void declare(String name) {
                        if (!tokenNames.add(name)) {
                            throw new IllegalStateException(id + " already declared the colour token " + name);
                        }
                    }
                };
            }
        };
    }

    private void validate() {
        Set<Id> onCycle = cycles();
        for (Mod m : all) {
            if (m.state == ModuleState.REGISTERED && m.id != null && onCycle.contains(m.id)) {
                unsatisfy(m, "requires cycle");
            }
        }
        boolean changed = true;
        while (changed) {
            changed = false;
            for (Mod m : all) {
                if (m.state != ModuleState.REGISTERED || m.descriptor == null) continue;
                String why = missing(m.descriptor);
                if (why != null) {
                    unsatisfy(m, why);
                    changed = true;
                }
            }
        }
        for (Mod m : all) {
            if (m.state != ModuleState.REGISTERED || m.descriptor == null) continue;
            for (Id u : m.descriptor.uses()) {
                if (!CORE.equals(u) && !byId.containsKey(u))
                    LOG.warn("modules", "module {} uses unknown {}", m.descriptor.id(), u);
            }
        }
    }

    private @Nullable String missing(ModuleDescriptor d) {
        Id parent = d.parent();
        if (parent != null
                && !byId.containsKey(parent)
                && !contributions.settingsPages().hasSwitchable(parent)) return "parent missing " + parent;
        for (Id r : d.requires()) {
            if (CORE.equals(r)) continue;
            Mod dep = byId.get(r);
            if (dep == null) return "requires unknown " + r;
            if (dep.state != ModuleState.REGISTERED && dep.state != ModuleState.ACTIVE)
                return "requires " + r + " which is " + dep.state;
        }
        return null;
    }

    private void unsatisfy(Mod m, String why) {
        if (m.id != null) {
            services.removeOwner(m.id);
            contributions.removeOwner(m.id);
        }
        m.fail(ModuleState.UNSATISFIED, why);
    }

    /** The registered modules that are on a {@code requires} cycle (each can reach itself). */
    private Set<Id> cycles() {
        Map<Id, List<Id>> edges = new HashMap<>();
        for (Mod m : all) {
            if (m.state == ModuleState.REGISTERED && m.id != null && m.descriptor != null) {
                edges.put(m.id, m.descriptor.requires());
            }
        }
        Set<Id> out = new HashSet<>();
        for (Id start : edges.keySet()) {
            Set<Id> seen = new HashSet<>();
            List<Id> stack = new ArrayList<>(edges.get(start));
            while (!stack.isEmpty()) {
                Id next = stack.remove(stack.size() - 1);
                if (next.equals(start)) {
                    out.add(start);
                    break;
                }
                if (seen.add(next)) stack.addAll(edges.getOrDefault(next, List.of()));
            }
        }
        return out;
    }
}
