package com.drtheory.companion.feature.dry;

import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.api.v0.SettingsEntry;
import com.drtheory.companion.api.v0.SettingsPage;
import com.drtheory.companion.core.config.Setting;
import com.drtheory.companion.core.dry.DrySwitch;
import java.util.List;

/** The dry module's settings: section {@code dry} of drtcompanion.json (the upgrade step {@code drtcompanion:core/settings-modules} copies the 3.1.x values). */
public final class DrySettings {

    /** The tracker switch, registered by the Capture module (it keeps the config section's place). */
    static final Setting<Boolean> DRY_TRACKER = DrySwitch.TRACKER;

    /** The module's settings, for the host to register. */
    public static Setting<?>[] all() {
        return new Setting<?>[] {};
    }

    /** The module's own tab of the Settings screen (it was a group of the QoL tab). */
    static SettingsPage page() {
        return SettingsPage.tab(
                DryDrtModule.ID,
                DryDrtModule.ID,
                null,
                "modules",
                16,
                List.of(new SettingsEntry.Header("dryGroup"), new SettingsEntry.Toggle("dryTracker", DRY_TRACKER)));
    }

    /** Registers the settings and the page with the host. */
    public static void register(ModuleContext ctx) {
        ctx.settings().register(all());
        ctx.settings().page(page());
    }

    private DrySettings() {}
}
