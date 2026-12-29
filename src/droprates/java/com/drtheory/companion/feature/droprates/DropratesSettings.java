package com.drtheory.companion.feature.droprates;

import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.api.v0.SettingsEntry;
import com.drtheory.companion.api.v0.SettingsPage;
import com.drtheory.companion.core.config.Setting;
import java.util.List;

/** The drop-rate sampler's settings: section {@code droprates} of drtcompanion.json. */
public final class DropratesSettings {

    /** The run stops when this many legendary items were counted. */
    public static final Setting<Integer> LEGENDARY_CAP = Setting.integer("droprates", "legendaryCap", 100, 1, 5000);

    /** The fewest ticks from one click to the next; the next click also waits until the redraw is read. */
    public static final Setting<Integer> INTERVAL = Setting.integer("droprates", "clickTicks", 2, 1, 200);

    /** The re-roll method: {@code auto}, {@code level} or {@code rarity}. */
    public static final Setting<String> METHOD = Setting.string("droprates", "method", "auto");

    private DropratesSettings() {}

    /** The module's settings, for the host to register. */
    public static Setting<?>[] all() {
        return new Setting<?>[] {LEGENDARY_CAP, INTERVAL, METHOD};
    }

    /** The run's settings as the sampler reads them. */
    static Sampler.Config config() {
        return new Sampler.Config(LEGENDARY_CAP.get(), INTERVAL.get(), Reroll.Method.parse(METHOD.get()));
    }

    /** The module's own tab of the Settings screen. */
    static SettingsPage page() {
        return SettingsPage.tab(
                DropratesDrtModule.ID,
                DropratesDrtModule.ID,
                null,
                "modules",
                17,
                List.of(
                        new SettingsEntry.Header("sampler"),
                        new SettingsEntry.Stepper("legendaryCap", LEGENDARY_CAP, 1, 5000, 10, ""),
                        new SettingsEntry.Stepper("clickTicks", INTERVAL, 1, 200, 1, " ticks"),
                        new SettingsEntry.Choice("method", METHOD, List.of("auto", "level", "rarity"))));
    }

    /** Registers the settings and the page with the host. */
    public static void register(ModuleContext ctx) {
        ctx.settings().register(all());
        ctx.settings().page(page());
    }
}
