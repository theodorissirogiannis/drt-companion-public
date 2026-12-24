package com.drtheory.companion.app.host;

import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.api.v0.SettingRef;
import com.drtheory.companion.api.v0.SettingsPage;
import com.drtheory.companion.core.config.Setting;
import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.core.id.Id;
import java.util.ArrayList;
import java.util.List;

/**
 * The Settings pages of every module, in registration order. A page is dropped with the module that registered it; the
 * Settings screen builds its tabs from the pages of the modules that are present (and greys or hides them by the owner's
 * state, as it does the host's own tabs).
 */
public final class SettingsRegistry {

    private final List<SettingsPage> pages = new ArrayList<>();
    private final List<Switchable> switchables = new ArrayList<>();

    /** A switch that is not a module (see {@link ModuleContext.SettingsPages#switchable}), with the module that declared it. */
    public record Switchable(Id owner, Id id, String slug, int order, boolean defaultEnabled) {}

    /** The module-facing registrar of {@code registrant}. */
    public ModuleContext.SettingsPages forOwner(Id registrant) {
        return new ModuleContext.SettingsPages() {
            @Override
            public void page(SettingsPage page) {
                if (!page.owner().equals(registrant))
                    throw new IllegalArgumentException("settings page " + page.id() + " is not of " + registrant);
                synchronized (SettingsRegistry.this) {
                    for (SettingsPage p : pages)
                        if (p.id().equals(page.id()))
                            throw new IllegalArgumentException("settings page already registered: " + page.id());
                    pages.add(page);
                }
            }

            @Override
            public void switchable(Id id, String slug, int order, boolean defaultEnabled) {
                synchronized (SettingsRegistry.this) {
                    for (Switchable s : switchables)
                        if (s.id().equals(id)) throw new IllegalArgumentException("switch already declared: " + id);
                    switchables.add(new Switchable(registrant, id, slug, order, defaultEnabled));
                }
            }

            @Override
            public void register(SettingRef... settings) {
                for (SettingRef s : settings) {
                    if (!(s instanceof Setting<?> setting))
                        throw new IllegalArgumentException("not a host setting: " + s.category() + "." + s.key());
                    Settings.register(setting);
                }
            }
        };
    }

    /** Drops what {@code registrant} registered. */
    synchronized void removeOwner(Id registrant) {
        pages.removeIf(p -> p.owner().equals(registrant));
        switchables.removeIf(s -> s.owner().equals(registrant));
    }

    /** The declared switches that are not modules, in declaration order. */
    public synchronized List<Switchable> switchables() {
        return List.copyOf(switchables);
    }

    /** Whether some module declared the switch {@code id}. */
    public synchronized boolean hasSwitchable(Id id) {
        for (Switchable s : switchables) if (s.id().equals(id)) return true;
        return false;
    }

    /** Every page, in registration order. */
    public synchronized List<SettingsPage> pages() {
        return List.copyOf(pages);
    }
}
