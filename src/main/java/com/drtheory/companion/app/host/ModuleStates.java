package com.drtheory.companion.app.host;

import com.drtheory.companion.core.id.Id;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** The running {@link ModuleHost} for the Modules settings tab: the state of each module and the re-enable of a crashed one. */
public final class ModuleStates {

    private ModuleStates() {}

    private static @Nullable ModuleHost host;

    /** Where the issues go before the host exists (and in tests that never start one): nothing shows them. */
    private static final Health DETACHED = new Health(id -> true, System::currentTimeMillis);

    /** Called once by {@code Features.init}. */
    public static void install(ModuleHost h) {
        host = h;
    }

    /** The UI host binding of the running host; null before it started. */
    public static @Nullable UiHosts uiHosts() {
        ModuleHost h = host;
        return h == null ? null : h.uiHosts();
    }

    /** The module infos of the host, empty before it started. */
    public static List<ModuleInfo> infos() {
        ModuleHost h = host;
        return h == null ? List.of() : h.infos();
    }

    /** The state of {@code id}; null for an unknown module or before the host started. */
    public static @Nullable ModuleState state(Id id) {
        ModuleHost h = host;
        return h == null ? null : h.state(id);
    }

    /** The reason {@code id} is not active ("" when it is or is unknown). */
    public static String reason(Id id) {
        for (ModuleInfo i : infos()) if (id.equals(i.id())) return i.reason();
        return "";
    }

    /** Whether the input rows and mixin policies of {@code id} may run; true before the host started and for unknown ids. */
    public static boolean runs(Id id) {
        ModuleHost h = host;
        return h == null || h.runs(id);
    }

    /** Whether {@code id} is active now (registered, satisfied and switched on); true for the core and before the host started. */
    public static boolean isActive(Id id) {
        ModuleHost h = host;
        return h == null || h.isActive(id);
    }

    /** The main menu's module tabs of the modules that are present, by ascending order (empty before the host started). */
    public static List<MenuRegistry.OwnedTab> menuTabs() {
        ModuleHost h = host;
        return h == null ? List.of() : h.contributions().menus().tabs();
    }

    /** Whether the Modules menu lists {@code entry} (a tab entry follows its tab's own "shown" rule). */
    public static boolean menuEntryShown(com.drtheory.companion.api.v0.MenuEntry entry) {
        ModuleHost h = host;
        return h == null || h.contributions().menus().shown(entry);
    }

    /** The Settings pages of the modules that are present, in registration order (empty before the host started). */
    public static List<com.drtheory.companion.api.v0.SettingsPage> settingsPages() {
        ModuleHost h = host;
        return h == null ? List.of() : h.contributions().settingsPages().pages();
    }

    /** Hands a clean system line to the chat listeners of the active modules (a no-op before the host started). */
    public static void systemLine(String clean) {
        ModuleHost h = host;
        if (h != null) h.contributions().chat().systemLine(clean);
    }

    /** Hands a clean chat or system line (not the action bar) to the every-line listeners of the active modules (a no-op before the host started). */
    public static void line(String clean) {
        ModuleHost h = host;
        if (h != null) h.contributions().chat().line(clean);
    }

    /** Adds the input rows and fact subscribers the modules registered to {@code inputs} (the composition root, once the table is built); a no-op before the host started. */
    public static void attachInputs(com.drtheory.companion.platform.input.Inputs inputs) {
        ModuleHost h = host;
        if (h == null) return;
        h.contributions().inputs().attach(inputs);
        h.contributions().facts().attach(inputs);
    }

    /** A module switch changed: tells the host (a no-op before it started). */
    public static void switchesChanged() {
        ModuleHost h = host;
        if (h != null) h.switchesChanged();
    }

    /** The open health issues of the running host (a detached registry before it started). */
    public static Health health() {
        ModuleHost h = host;
        return h == null ? DETACHED : h.health();
    }

    /** Re-enables a crashed module for this session. */
    public static @Nullable ModuleState reenable(Id id) {
        ModuleHost h = host;
        return h == null ? null : h.reenable(id);
    }

    /** Whether the hosted module {@code id} is on until the player turns it off (true when unknown). */
    public static boolean defaultEnabled(Id id) {
        ModuleHost h = host;
        var d = h == null ? null : h.descriptor(id);
        if (d == null && h != null)
            for (var s : h.contributions().settingsPages().switchables())
                if (s.id().equals(id)) return s.defaultEnabled();
        return d == null || d.defaultEnabled();
    }

    /** What {@code id} waits for (its parent or required modules); null when nothing or before the host started. */
    public static ModuleHost.@Nullable Waiting waiting(Id id) {
        ModuleHost h = host;
        return h == null ? null : h.waiting(id);
    }

    /** The descriptor's name key of a hosted module; null for an unknown module. */
    public static @Nullable String nameKey(Id id) {
        ModuleHost h = host;
        return h == null ? null : h.nameKey(id);
    }

    /** The requires of a hosted module, empty for the others. */
    public static List<Id> requires(Id id) {
        ModuleHost h = host;
        var d = h == null ? null : h.descriptor(id);
        return d == null ? List.of() : d.requires();
    }

    /** The uses of a hosted module, empty for the others. */
    public static List<Id> uses(Id id) {
        ModuleHost h = host;
        var d = h == null ? null : h.descriptor(id);
        return d == null ? List.of() : d.uses();
    }

    /** The descriptor of the module {@code id}, or null (the core, a switch, an unknown id, a module that crashed while loading). */
    public static com.drtheory.companion.api.v0.@Nullable ModuleDescriptor descriptor(Id id) {
        ModuleHost h = host;
        return h == null ? null : h.descriptor(id);
    }

    /** The switches that are not modules, declared by the modules (the Modules menu lists them). */
    public static List<SettingsRegistry.Switchable> switchables() {
        ModuleHost h = host;
        return h == null ? List.of() : h.contributions().settingsPages().switchables();
    }
}
