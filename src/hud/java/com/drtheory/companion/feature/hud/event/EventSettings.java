package com.drtheory.companion.feature.hud.event;

import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.api.v0.SettingsEntry;
import com.drtheory.companion.api.v0.SettingsPage;
import com.drtheory.companion.core.config.CompanionConfig;
import com.drtheory.companion.core.config.Setting;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.feature.hud.HudDrtModule;
import com.drtheory.companion.platform.hudtext.EventMinTier;
import java.util.List;

/**
 * The event module's settings: section {@code event} of drtcompanion.json (the upgrade step {@code
 * drtcompanion:core/settings-modules} copies the 3.1.x {@code map.eventMinTier}). The row sits in the map's tab when the map module
 * is there; the map reads the tier through the {@link EventMinTier} service.
 */
public final class EventSettings {

    /** Rifts and gateways below this tier get no waypoint: Lesser T1, Greater T2, Grand T3, Exceptional T4, Mythic T5. */
    public static final Setting<Integer> EVENT_MIN_TIER = Setting.integer("event", "eventMinTier", 1, 1, 5);

    /** The tab the row joins when it is there. */
    static final String MAP_TAB = "map";

    /** The module's settings, for the host to register. */
    public static Setting<?>[] all() {
        return new Setting<?>[] {EVENT_MIN_TIER};
    }

    /** The tier after a click: up one (right-click down) in 1..5, wrapping round. */
    static int next(int current, boolean right) {
        int v = current + (right ? -1 : 1);
        return v > 5 ? 1 : v < 1 ? 5 : v;
    }

    /** The module's group of the map's tab. */
    static SettingsPage page() {
        return new SettingsPage(
                Id.of("event"),
                HudDrtModule.ID,
                null,
                MAP_TAB,
                "advancedMap",
                10,
                List.of(new SettingsEntry.Custom(
                        "eventMinTier",
                        new SettingsEntry.Custom.Cell() {
                            @Override
                            public String value() {
                                return "T" + EVENT_MIN_TIER.get();
                            }

                            @Override
                            public void click(boolean up, boolean shift) {
                                CompanionConfig.update(EVENT_MIN_TIER, next(EVENT_MIN_TIER.get(), !up));
                            }
                        },
                        HudDrtModule.ID)));
    }

    /** The proc sounds and where DR's proc lines go: a group of the HUD tab, not a tab of its own. */
    static SettingsPage effectsPage() {
        return SettingsPage.group(Id.of("event", "effects"), HudDrtModule.ID, "hud", null, ProcEffectRows.entries());
    }

    /** Registers the settings, the page and the tier service with the host. */
    public static void register(ModuleContext ctx) {
        ctx.settings().register(all());
        ctx.settings().page(page());
        ctx.settings().page(effectsPage());
        ctx.services().provide(EventMinTier.class, EVENT_MIN_TIER::get);
    }

    private EventSettings() {}
}
