package com.drtheory.companion.feature.protection;

import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.api.v0.SettingsEntry;
import com.drtheory.companion.api.v0.SettingsPage;
import com.drtheory.companion.core.config.Setting;
import com.drtheory.companion.core.config.Settings;
import java.util.List;

/** Settings → Protection (section "protection" of drtcompanion.json): the item lock. */
public final class ProtectionSettings {

    /** protection.itemLock: while on, no orb, scroll or merchant action goes onto any item (also a switch in the panel). */
    public static final Setting<Boolean> ITEM_LOCK =
            Setting.bool("protection", "itemLock", false).gatedBy(Settings.MODULE_PROTECTION);

    /** The Protection tab of the Settings screen: the module's switch and the lock row. */
    static SettingsPage page() {
        return SettingsPage.tab(
                ProtectionDrtModule.ID,
                ProtectionDrtModule.ID,
                Settings.MODULE_PROTECTION,
                "modules",
                20,
                List.of(new SettingsEntry.Toggle("itemLock", ITEM_LOCK)));
    }

    /** Registers the setting and the page with the host. */
    public static void register(ModuleContext ctx) {
        ctx.settings().register(ITEM_LOCK);
        ctx.settings().page(page());
    }

    private ProtectionSettings() {}
}
