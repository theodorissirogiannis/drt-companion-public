package com.drtheory.companion.app.menu;

import com.drtheory.companion.api.v0.SettingsEntry;
import com.drtheory.companion.api.v0.ui.UiHost;
import com.drtheory.companion.app.host.ModuleStates;
import com.drtheory.companion.app.host.UiHosts;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.core.io.Lang;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/**
 * The "UI host" row of the Modules tab: the name of the bound host as text. It has no switch (the standard host cannot be
 * switched off). While more than one host is offered it is a picker: a click cycles the offered hosts and writes the config
 * {@code ui.host}, and the row says the choice applies at the next launch.
 */
final class UiHostRow implements SettingsEntry.Custom.Cell {

    private final Supplier<List<UiHost>> offered;
    private final Supplier<@Nullable UiHost> bound;
    private final Supplier<@Nullable String> configured;
    private final Consumer<Id> write;

    UiHostRow(
            Supplier<List<UiHost>> offered,
            Supplier<@Nullable UiHost> bound,
            Supplier<@Nullable String> configured,
            Consumer<Id> write) {
        this.offered = offered;
        this.bound = bound;
        this.configured = configured;
        this.write = write;
    }

    /** The row of the running game. */
    static UiHostRow running() {
        return new UiHostRow(
                () -> {
                    UiHosts h = ModuleStates.uiHosts();
                    return h == null ? List.of() : h.offeredHosts();
                },
                () -> {
                    UiHosts h = ModuleStates.uiHosts();
                    return h == null ? null : h.bound();
                },
                UiHosts::configuredHost,
                UiHosts::choose);
    }

    private List<UiHost> offered() {
        return offered.get();
    }

    /** Whether the row is a picker (more than one host is offered). */
    boolean picker() {
        return offered().size() > 1;
    }

    @Override
    public @Nullable String label() {
        return Lang.get("drtcompanion.settings.modules.uiHost.name");
    }

    @Override
    public @Nullable String desc() {
        return Lang.get(
                picker()
                        ? "drtcompanion.settings.modules.uiHost.descPick"
                        : "drtcompanion.settings.modules.uiHost.desc");
    }

    @Override
    public String value() {
        UiHost bound = this.bound.get();
        String name = bound == null
                ? Lang.get("drtcompanion.settings.modules.uiHost.none")
                : bound.displayName().getString();
        if (!picker()) return name;
        UiHost chosen = chosen();
        if (chosen != null && chosen != bound)
            return chosen.displayName().getString() + " (" + Lang.get("drtcompanion.settings.modules.uiHost.next")
                    + ")";
        return name;
    }

    private @Nullable UiHost chosen() {
        String want = configured.get();
        if (want == null) return null;
        for (UiHost x : offered()) if (x.id().toString().equals(want)) return x;
        return null;
    }

    @Override
    public void click(boolean up, boolean shift) {
        List<UiHost> all = offered();
        if (all.size() < 2) return;
        UiHost current = chosen() != null ? chosen() : bound.get();
        int at = current == null ? -1 : all.indexOf(current);
        int step = up ? -1 : 1;
        write.accept(all.get(Math.floorMod(at + step, all.size())).id());
    }
}
