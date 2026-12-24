package com.drtheory.companion.feature.maptools;

import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.api.v0.SettingsEntry;
import com.drtheory.companion.api.v0.SettingsPage;
import com.drtheory.companion.core.config.AdvancedMapSettings;
import com.drtheory.companion.core.io.Lang;
import java.util.List;

/** The two switches of the maintainer tools, as a group of the Map tab (their keys are the map's {@code advanced.*} ones, unchanged). */
public final class MaptoolsSettings {

    private MaptoolsSettings() {}

    /** The group joining the map tab; it is only there when this module is in the jar. */
    static SettingsPage page() {
        return SettingsPage.group(
                MaptoolsDrtModule.ID,
                MaptoolsDrtModule.ID,
                "map",
                null,
                List.of(
                        new SettingsEntry.Header("mapTools"),
                        row(AdvancedMapSettings.PAINT_TOOL),
                        row(AdvancedMapSettings.MAP_TOOLS)));
    }

    private static SettingsEntry row(AdvancedMapSettings s) {
        return new SettingsEntry.Custom(s.rowKey(), new SettingsEntry.Custom.Cell() {
            @Override
            public String value() {
                return Lang.get(s.on() ? "drtcompanion.menu.on" : "drtcompanion.menu.off");
            }

            @Override
            public String label() {
                return s.label();
            }

            @Override
            public String desc() {
                return s.desc();
            }

            @Override
            public void click(boolean up, boolean shift) {
                s.set(!s.on());
            }
        });
    }

    public static void register(ModuleContext ctx) {
        ctx.settings().page(page());
    }
}
