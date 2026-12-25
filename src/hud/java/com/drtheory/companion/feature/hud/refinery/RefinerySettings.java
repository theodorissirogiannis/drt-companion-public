package com.drtheory.companion.feature.hud.refinery;

import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.api.v0.SettingsEntry;
import com.drtheory.companion.api.v0.SettingsPage;
import com.drtheory.companion.core.config.Setting;
import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.feature.hud.HudDrtModule;
import java.util.List;

/**
 * Settings → HUD → Refinery block (section "refinery" of drtcompanion.json; before 3.2.0 they were {@code ui.refineryHud},
 * {@code ui.refineryOres} and {@code ui.refineryChat}, moved by the upgrade step {@code drtcompanion:core/settings-refinery}).
 */
public final class RefinerySettings {

    /** The refinery timers (orbs, ore): the HUD element that shows the divinity / reforge refinement and the stored ore. */
    public static final Setting<Boolean> HUD =
            Setting.bool("refinery", "refineryHud", true).gatedBy(Settings.MODULE_HUD);
    /** The stored ore of the Village Refinery (and the smelting time, once measured) in the refinery element. */
    public static final Setting<Boolean> ORES =
            Setting.bool("refinery", "refineryOres", true).gatedBy(Settings.MODULE_HUD);
    /** The guild village bakery's restock timer, in its own block under the refinery's. */
    public static final Setting<Boolean> BAKERY =
            Setting.bool("refinery", "bakeryHud", true).gatedBy(Settings.MODULE_HUD);
    /** A note in the DRT chat when an orb refinement of yours is ready. */
    public static final Setting<Boolean> CHAT = Setting.bool("refinery", "refineryChat", true);

    /** The "Refinery block" group of the HUD tab, before the event group. */
    static SettingsPage page() {
        return SettingsPage.group(
                Id.of("refinery"),
                HudDrtModule.ID,
                "hud",
                "eventGroup",
                List.of(
                        new SettingsEntry.Header("refineryGroup"),
                        new SettingsEntry.Toggle("refineryHud", HUD),
                        new SettingsEntry.Toggle("refineryOres", ORES),
                        new SettingsEntry.Toggle("refineryChat", CHAT),
                        new SettingsEntry.Toggle("bakeryHud", BAKERY)));
    }

    /** Registers the settings and the page with the host. */
    public static void register(ModuleContext ctx) {
        ctx.settings().register(HUD, ORES, CHAT, BAKERY);
        ctx.settings().page(page());
    }

    private RefinerySettings() {}
}
