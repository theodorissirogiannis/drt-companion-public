package com.drtheory.companion.feature.qol.death;

import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.api.v0.SettingsEntry;
import com.drtheory.companion.api.v0.SettingsPage;
import com.drtheory.companion.core.config.Setting;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.feature.qol.QolDrtModule;
import java.util.List;

/** The death messages' settings (a group of the QoL tab): section {@code death} of drtcompanion.json (the upgrade step {@code drtcompanion:core/settings-modules} copies the 3.1.x values). */
public final class DeathSettings {

    /** Death messages: one line of banter in the middle of your own screen when you die (never sent to chat). */
    public static final Setting<Boolean> DEATH_MESSAGES = Setting.bool("death", "deathMessages", true);

    /** Rampage alerts: a line and a pentakill sound when a player gets 5 kills within 5 minutes. */
    public static final Setting<Boolean> RAMPAGE_ALERTS = Setting.bool("death", "rampageAlerts", true);

    /** The module's settings, for the host to register. */
    public static Setting<?>[] all() {
        return new Setting<?>[] {DEATH_MESSAGES, RAMPAGE_ALERTS};
    }

    /** The module's page of the Settings screen. */
    static SettingsPage page() {
        return SettingsPage.group(
                Id.of("death"),
                QolDrtModule.ID,
                "qol",
                null,
                List.of(
                        new SettingsEntry.Header("deathGroup"),
                        new SettingsEntry.Toggle("deathMessages", DEATH_MESSAGES),
                        new SettingsEntry.Toggle("rampageAlerts", RAMPAGE_ALERTS)));
    }

    /** Registers the settings and the page with the host. */
    public static void register(ModuleContext ctx) {
        ctx.settings().register(all());
        ctx.settings().page(page());
    }

    private DeathSettings() {}
}
