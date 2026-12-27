package com.drtheory.companion.feature.orbing;

import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.api.v0.SettingsEntry;
import com.drtheory.companion.api.v0.SettingsPage;
import com.drtheory.companion.core.config.CompanionConfig;
import com.drtheory.companion.core.config.OrbSettings;
import com.drtheory.companion.core.config.Setting;
import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.core.io.Lang;
import java.util.List;

/**
 * The orbing module's Settings tab (modular C6a2): its switch, the Enchanter buff minimums and the default orb limit. The values
 * stay in section {@code orbing} of drtcompanion.json, read through {@link OrbSettings}.
 */
public final class OrbingSettings {

    static final Setting<Boolean> PART_REFORGE = Setting.bool("orbing", OrbSettings.PART_REFORGE, true),
            PART_DIVINITY = Setting.bool("orbing", OrbSettings.PART_DIVINITY, true),
            PART_PLANNER = Setting.bool("orbing", OrbSettings.PART_PLANNER, true),
            PART_IMPRINT = Setting.bool("orbing", OrbSettings.PART_IMPRINT, true),
            PRICE_FROM_SHOPS = Setting.bool("orbing", OrbSettings.PRICE_FROM_SHOPS, true);

    private OrbingSettings() {}

    /** The module's tab of the Settings screen. */
    static SettingsPage page() {
        return SettingsPage.tab(
                OrbingDrtModule.ID,
                OrbingDrtModule.ID,
                Settings.MODULE_ORBING,
                "modules",
                25,
                List.of(
                        new SettingsEntry.Header("parts"),
                        new SettingsEntry.Toggle("partReforge", PART_REFORGE),
                        new SettingsEntry.Toggle("partDivinity", PART_DIVINITY),
                        new SettingsEntry.Toggle("partPlanner", PART_PLANNER),
                        new SettingsEntry.Toggle("partImprint", PART_IMPRINT),
                        new SettingsEntry.Header("prices"),
                        new SettingsEntry.Toggle("priceFromShops", PRICE_FROM_SHOPS),
                        new SettingsEntry.Header("minimums"),
                        new SettingsEntry.Custom("reforgeMin", new Minimum("reforgeMin")),
                        new SettingsEntry.Custom("divinityMin", new Minimum("divinityMin")),
                        new SettingsEntry.Header("limit"),
                        new SettingsEntry.Custom("defaultLimit", new Limit())));
    }

    /** A buff minimum: click cycles 0 / 15 / 30 % (right half forward, the other half back). */
    private record Minimum(String key) implements SettingsEntry.Custom.Cell {
        @Override
        public String value() {
            return OrbSettings.minimumPctOf(key) + " %";
        }

        @Override
        public void click(boolean up, boolean shift) {
            OrbSettings.cycleMinimum(key, !up);
        }
    }

    /** The default orb limit: click steps it up (the other half down), Shift by 100; 0 = no limit. */
    private static final class Limit implements SettingsEntry.Custom.Cell {
        @Override
        public String value() {
            int v = OrbSettings.defaultLimit();
            return v == 0 ? Lang.get("drtcompanion.menu.noLimit") : String.valueOf(v);
        }

        @Override
        public void click(boolean up, boolean shift) {
            CompanionConfig.setInt(
                    "orbing", "defaultLimit", OrbSettings.stepLimit(OrbSettings.defaultLimit(), up, shift));
        }
    }

    /** Registers the page with the host. */
    public static void register(ModuleContext ctx) {
        ctx.settings().page(page());
    }
}
