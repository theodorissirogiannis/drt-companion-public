package com.drtheory.companion.feature.qol;

import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.api.v0.SettingsEntry;
import com.drtheory.companion.api.v0.SettingsPage;
import com.drtheory.companion.core.config.Setting;
import com.drtheory.companion.core.config.Settings;
import java.util.List;

/**
 * The Quality of Life module's settings. The keys stay in section {@code ui} of drtcompanion.json (they were there in
 * 3.1.x; no migration). The gates are the modules a setting's behaviour also needs (HUD for the fish glow and the held
 * name, Chats for the equip lines), as before.
 */
public final class QolSettings {

    /** Tier fill and rarity outline on every container slot. */
    public static final Setting<Boolean> SLOT_GLOW = Setting.bool("qol", "slotGlow", true);
    /** Roll quality (% of each stat's range) on item tooltips. */
    public static final Setting<Boolean> QUALITY_ROLL = Setting.bool("ui", "qualityRoll", true);
    /** The item's custom data (NBT) under its tooltip while Alt is held. */
    public static final Setting<Boolean> NBT_TOOLTIP = Setting.bool("ui", "nbtTooltip", false);
    /** The gear item one level higher, at +1 and at +3 enchant, beside its tooltip while Shift is held. */
    public static final Setting<Boolean> UPGRADE_PREVIEW = Setting.bool("ui", "upgradePreview", false);
    /** Fish glow white while holding a fishing spear / rod. */
    public static final Setting<Boolean> FISH_GLOW =
            Setting.bool("ui", "fishGlow", true).gatedBy(Settings.MODULE_HUD);
    /** Vanilla's held-item name above the hotbar is not drawn. */
    public static final Setting<Boolean> HIDE_HELD_NAME =
            Setting.bool("ui", "hideHeldName", true).gatedBy(Settings.MODULE_HUD);
    /** The "old item -> new item" line DR prints when gear changes, and the stat lines under it, leave the main chat. */
    public static final Setting<Boolean> HIDE_EQUIP_LINES =
            Setting.bool("ui", "hideEquipLines", true).gatedBy(Settings.MODULE_CHATS);

    /** The crosshair becomes an X while it is on a mob within reach. */
    public static final Setting<Boolean> TARGET_CROSSHAIR = Setting.bool("qol", "targetCrosshair", true);
    /** How many pixels each arm of that X spans. */
    public static final Setting<Integer> TARGET_CROSSHAIR_SIZE =
            Setting.integer("qol", "targetCrosshairSize", 9, 5, 31);

    /** The module's settings, for the host to register (the file's order: the base ones first). */
    public static Setting<?>[] all() {
        return new Setting<?>[] {
            FISH_GLOW,
            SLOT_GLOW,
            QUALITY_ROLL,
            NBT_TOOLTIP,
            UPGRADE_PREVIEW,
            HIDE_EQUIP_LINES,
            HIDE_HELD_NAME,
            TARGET_CROSSHAIR,
            TARGET_CROSSHAIR_SIZE
        };
    }

    /** The module's tab of the Settings screen, between Display and Chats; Death and Dry join it as groups. */
    static SettingsPage page() {
        return SettingsPage.tab(
                QolDrtModule.ID,
                QolDrtModule.ID,
                null,
                "modules",
                -200, // created before the HUD tab (-100), which is placed before it
                List.of(
                        new SettingsEntry.Header("qolInventory"),
                        new SettingsEntry.Toggle("slotGlow", SLOT_GLOW),
                        new SettingsEntry.Toggle("qualityRoll", QUALITY_ROLL),
                        new SettingsEntry.Toggle("nbtTooltip", NBT_TOOLTIP),
                        new SettingsEntry.Toggle("upgradePreview", UPGRADE_PREVIEW),
                        new SettingsEntry.Header("qolWorld"),
                        new SettingsEntry.Toggle("fishGlow", FISH_GLOW),
                        new SettingsEntry.Toggle("targetCrosshair", TARGET_CROSSHAIR),
                        new SettingsEntry.Stepper("targetCrosshairSize", TARGET_CROSSHAIR_SIZE, 5, 31, 2, "px"),
                        new SettingsEntry.Header("qolScreen"),
                        new SettingsEntry.Toggle("hideHeldName", HIDE_HELD_NAME),
                        new SettingsEntry.Header("qolChat"),
                        new SettingsEntry.Toggle("hideEquipLines", HIDE_EQUIP_LINES),
                        new SettingsEntry.Header("qolFun")));
    }

    /** Registers the settings and the page with the host. */
    public static void register(ModuleContext ctx) {
        ctx.settings().register(all());
        ctx.settings().page(page());
    }
}
