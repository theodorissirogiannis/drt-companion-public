package com.drtheory.companion.app.host;

import com.drtheory.companion.api.v0.MenuEntry;
import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.core.id.Id;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.BooleanSupplier;
import org.jspecify.annotations.Nullable;

/**
 * The Modules menu's entries of every module, in registration order, and the main menu's module tabs. An entry is dropped
 * with the module that registered it; whether it is shown greyed is decided where it is drawn, from the state of the
 * entry's owner.
 */
public final class MenuRegistry {

    /** A module tab of the main menu's strip: the entry it opens, its id, its place and its own "shown" rule. */
    public record Tab(MenuEntry entry, String id, int order, BooleanSupplier shown) {}

    private record Reg(
            Id registrant, MenuEntry entry, @Nullable Tab tab) {}

    private final List<Reg> entries = new ArrayList<>();

    /** The module-facing registrar of {@code registrant}. */
    public ModuleContext.Menus forOwner(Id registrant) {
        return new ModuleContext.Menus() {
            @Override
            public void entry(MenuEntry entry) {
                add(registrant, entry, null);
            }

            @Override
            public void tab(MenuEntry entry, String tabId, int order, BooleanSupplier shown) {
                if (!tabId.matches("[a-z0-9_]+")) throw new IllegalArgumentException("tab id: " + tabId);
                add(registrant, entry, new Tab(entry, tabId, order, shown));
            }
        };
    }

    private synchronized void add(Id registrant, MenuEntry entry, @Nullable Tab tab) {
        for (Reg r : entries) {
            if (r.entry().id().equals(entry.id()))
                throw new IllegalArgumentException("menu entry already registered: " + entry.id());
            if (tab != null && r.tab() != null && r.tab().id().equals(tab.id()))
                throw new IllegalArgumentException("menu tab already registered: " + tab.id());
        }
        entries.add(new Reg(registrant, entry, tab));
    }

    /** Drops what {@code registrant} registered. */
    synchronized void removeOwner(Id registrant) {
        entries.removeIf(r -> r.registrant().equals(registrant));
    }

    /** Every entry, in registration order. */
    public synchronized List<MenuEntry> entries() {
        return entries.stream().map(Reg::entry).toList();
    }

    /** The owner of the entry {@code id}; null when none is registered. */
    public synchronized @Nullable Id ownerOf(Id id) {
        for (Reg r : entries) if (r.entry().id().equals(id)) return r.entry().owner();
        return null;
    }

    /** Whether the Modules menu lists {@code entry}: false only for a tab entry whose own rule hides it (an entry with none is listed). */
    public synchronized boolean shown(MenuEntry entry) {
        for (Reg r : entries)
            if (r.tab() != null && r.entry().id().equals(entry.id()))
                return r.tab().shown().getAsBoolean();
        return true;
    }

    /** Every module tab with its owner, by ascending order (ties in registration order). */
    public synchronized List<OwnedTab> tabs() {
        return entries.stream()
                .filter(r -> r.tab() != null)
                .map(r -> new OwnedTab(r.entry().owner(), r.tab()))
                .sorted(Comparator.comparingInt(t -> t.tab().order()))
                .toList();
    }

    /** A tab and the module that owns it. */
    public record OwnedTab(Id owner, Tab tab) {}
}
