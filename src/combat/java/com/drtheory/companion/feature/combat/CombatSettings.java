package com.drtheory.companion.feature.combat;

import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.api.v0.SettingsEntry;
import com.drtheory.companion.api.v0.SettingsPage;
import com.drtheory.companion.core.config.Setting;
import com.drtheory.companion.core.config.Settings;
import java.util.List;

/** The combat module's settings: section {@code combat} of drtcompanion.json (the upgrade step {@code drtcompanion:core/settings-modules} copies the 3.1.x values). */
public final class CombatSettings {

    /** Beta: combat records are kept until the player clears them; off = records that ended over 7 days ago are deleted. */
    public static final Setting<Boolean> COMBAT_KEEP = Setting.bool("combat", "combatKeep", false);

    /** The DPS meter window (layout key {@code dps}); the key it had on the HUD module's page, and shown whenever the combat module runs. */
    public static final Setting<Boolean> DPS_HUD = Setting.bool("hud", "dpsHud", true);

    /** The module's settings, for the host to register. */
    public static Setting<?>[] all() {
        return new Setting<?>[] {COMBAT_KEEP, DPS_HUD};
    }

    /** The module's own tab of the Settings screen (it was a group of the Capture tab while combat needed the run module). */
    static SettingsPage page() {
        return SettingsPage.tab(
                CombatDrtModule.ID,
                CombatDrtModule.ID,
                null,
                "modules",
                15,
                List.of(
                        new SettingsEntry.Header("combatLog"),
                        new SettingsEntry.Choice("combatDetail", Settings.COMBAT_DETAIL, List.of("basic", "full")),
                        new SettingsEntry.Toggle("combatKeep", COMBAT_KEEP),
                        new SettingsEntry.Toggle("dpsHud", DPS_HUD),
                        new SettingsEntry.Toggle("combatSounds", Settings.COMBAT_SOUNDS)));
    }

    /** Registers the settings and the page with the host. */
    public static void register(ModuleContext ctx) {
        ctx.settings().register(all());
        ctx.settings().page(page());
    }

    private CombatSettings() {}
}
