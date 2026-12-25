package com.drtheory.companion.feature.dungeon;

import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.api.v0.SettingsEntry;
import com.drtheory.companion.api.v0.SettingsPage;
import com.drtheory.companion.core.config.CompanionConfig;
import com.drtheory.companion.core.config.Setting;
import java.util.List;

/** The dungeon module's settings: section {@code dungeon} of drtcompanion.json. A line and its sound are on by default. */
public final class DungeonSettings {

    /** The T5 helper window (layout key {@code drtcompanion:dungeon/t5}). */
    public static final Setting<Boolean> T5_HUD = Setting.bool("dungeon", "t5Hud", true);

    /** The key builder beside the Dungeoneer modifier page. */
    public static final Setting<Boolean> KEY_BUILDER = Setting.bool("dungeon", "keyBuilder", true);

    /** What the key message starts with (DR's party chat command); Copy puts it on the clipboard, the mod never sends it. */
    public static final Setting<String> KEY_PREFIX = Setting.string("dungeon", "keyPrefix", "/p ");

    public static final Setting<Boolean> T5_GLACIALS = Setting.bool("dungeon", "t5Glacials", true);
    public static final Setting<Boolean> T5_CRYSTALS = Setting.bool("dungeon", "t5Crystals", true);
    public static final Setting<Boolean> T5_RAMPAGE = Setting.bool("dungeon", "t5Rampage", true);
    public static final Setting<Boolean> T5_CYCLONE = Setting.bool("dungeon", "t5Cyclone", true);

    public static final Setting<Boolean> T5_GLACIALS_SOUND = Setting.bool("dungeon", "t5GlacialsSound", true);
    public static final Setting<Boolean> T5_CRYSTALS_SOUND = Setting.bool("dungeon", "t5CrystalsSound", true);
    public static final Setting<Boolean> T5_RAMPAGE_SOUND = Setting.bool("dungeon", "t5RampageSound", true);
    public static final Setting<Boolean> T5_CYCLONE_SOUND = Setting.bool("dungeon", "t5CycloneSound", true);

    /** The line's switch. */
    /**
     * Not shown: 1 once the T5 sounds were turned on for a config that 3.2.1 saved with them off (the default was off then). Later
     * changes by the player stay.
     */
    static final Setting<Integer> T5_SOUNDS_REV = Setting.integer("dungeon", "t5SoundsRev", 0, 0, 9);

    /** Once per config: turns the four T5 sounds on; true when it changed the file. */
    static boolean soundsOnOnce() {
        if (T5_SOUNDS_REV.get() >= 1) return false;
        for (Setting<Boolean> s : List.of(T5_GLACIALS_SOUND, T5_CRYSTALS_SOUND, T5_RAMPAGE_SOUND, T5_CYCLONE_SOUND))
            s.set(true);
        T5_SOUNDS_REV.set(1);
        CompanionConfig.save();
        return true;
    }

    static Setting<Boolean> line(T5Helper.Kind k) {
        return switch (k) {
            case GLACIALS -> T5_GLACIALS;
            case CRYSTALS -> T5_CRYSTALS;
            case RAMPAGE -> T5_RAMPAGE;
            case CYCLONE -> T5_CYCLONE;
        };
    }

    /** The line's sound switch. */
    static Setting<Boolean> sound(T5Helper.Kind k) {
        return switch (k) {
            case GLACIALS -> T5_GLACIALS_SOUND;
            case CRYSTALS -> T5_CRYSTALS_SOUND;
            case RAMPAGE -> T5_RAMPAGE_SOUND;
            case CYCLONE -> T5_CYCLONE_SOUND;
        };
    }

    /** The module's settings, for the host to register. */
    public static Setting<?>[] all() {
        return new Setting<?>[] {
            KEY_BUILDER,
            KEY_PREFIX,
            T5_HUD,
            T5_GLACIALS,
            T5_CRYSTALS,
            T5_RAMPAGE,
            T5_CYCLONE,
            T5_GLACIALS_SOUND,
            T5_CRYSTALS_SOUND,
            T5_RAMPAGE_SOUND,
            T5_CYCLONE_SOUND,
            T5_SOUNDS_REV
        };
    }

    /** The module's own tab of the Settings screen. */
    static SettingsPage page() {
        return SettingsPage.tab(
                DungeonDrtModule.ID,
                DungeonDrtModule.ID,
                null,
                "modules",
                16,
                List.of(
                        new SettingsEntry.Header("keys"),
                        new SettingsEntry.Toggle("keyBuilder", KEY_BUILDER),
                        new SettingsEntry.Text("keyPrefix", KEY_PREFIX, 16),
                        new SettingsEntry.Header("t5"),
                        new SettingsEntry.Toggle("t5Hud", T5_HUD),
                        new SettingsEntry.Toggle("t5Glacials", T5_GLACIALS),
                        new SettingsEntry.Toggle("t5GlacialsSound", T5_GLACIALS_SOUND),
                        new SettingsEntry.Toggle("t5Crystals", T5_CRYSTALS),
                        new SettingsEntry.Toggle("t5CrystalsSound", T5_CRYSTALS_SOUND),
                        new SettingsEntry.Toggle("t5Rampage", T5_RAMPAGE),
                        new SettingsEntry.Toggle("t5RampageSound", T5_RAMPAGE_SOUND),
                        new SettingsEntry.Toggle("t5Cyclone", T5_CYCLONE),
                        new SettingsEntry.Toggle("t5CycloneSound", T5_CYCLONE_SOUND)));
    }

    /** Registers the settings and the page with the host. */
    public static void register(ModuleContext ctx) {
        ctx.settings().register(all());
        ctx.settings().page(page());
    }

    private DungeonSettings() {}
}
