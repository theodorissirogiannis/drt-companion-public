package com.drtheory.companion.app.host;

import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.core.io.Lang;
import org.jspecify.annotations.Nullable;

/** How a module is named and why it waits, in the player's language (the Modules menu and the Diagnostics tab share it). */
public final class ModuleNames {

    private ModuleNames() {}

    /** The module's name from its descriptor, else the name its Modules tab row has, else the id. */
    public static String of(Id id) {
        return of(id, ModuleStates.nameKey(id));
    }

    /** As {@link #of(Id)} with the descriptor's name key already known (the host asks before it is installed). */
    static String of(Id id, @Nullable String key) {
        String t = key == null ? null : Lang.find(key);
        if (t != null) return t;
        String m = Lang.find("drtcompanion.settings.modules.m." + id.module() + ".name"); // a module the jar lacks
        return m != null ? m : id.toString();
    }

    /** "Parent off: X" when the parent does not hold, "Needs X, Y" for required modules that are not active. */
    public static String waiting(Id id) {
        return waiting(ModuleStates.waiting(id));
    }

    /** As {@link #waiting(Id)} with what the module waits for already known. */
    static String waiting(ModuleHost.@Nullable Waiting w) {
        if (w == null) return Lang.get("drtcompanion.menu.mod.missing");
        String names = String.join(", ", w.ids().stream().map(ModuleNames::of).toList());
        if (w.absent()) return Lang.get("drtcompanion.menu.mod.parentMissing", names);
        return Lang.get(w.parent() ? "drtcompanion.menu.mod.parentOff" : "drtcompanion.menu.mod.needs", names);
    }
}
