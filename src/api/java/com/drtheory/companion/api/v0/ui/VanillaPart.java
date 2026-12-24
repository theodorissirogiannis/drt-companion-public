package com.drtheory.companion.api.v0.ui;

import com.drtheory.companion.core.id.Id;
import java.util.List;

/** The parts of the vanilla (and Dungeon Realms) HUD a module may replace with {@code ui().replaces(part, active)}. */
public final class VanillaPart {

    public static final Id HOTBAR = Id.of("ui", "vanilla/hotbar");
    public static final Id HELD_ITEM_NAME = Id.of("ui", "vanilla/held_item_name");
    public static final Id ACTION_BAR = Id.of("ui", "vanilla/action_bar");
    public static final Id AIR_BAR = Id.of("ui", "vanilla/air_bar");
    public static final Id MOUNT_HEALTH = Id.of("ui", "vanilla/mount_health");
    public static final Id HEALTH_BAR = Id.of("ui", "vanilla/health_bar");
    public static final Id FOOD_BAR = Id.of("ui", "vanilla/food_bar");
    public static final Id EXPERIENCE_LEVEL = Id.of("ui", "vanilla/experience_level");
    public static final Id ARMOR_BAR = Id.of("ui", "vanilla/armor_bar");
    public static final Id INFO_BAR = Id.of("ui", "vanilla/info_bar");
    public static final Id CHAT_TOP = Id.of("ui", "vanilla/chat_top");
    public static final Id BOSS_BARS = Id.of("ui", "vanilla/boss_bars");
    public static final Id OFFHAND_SLOT = Id.of("ui", "vanilla/offhand_slot");
    public static final Id NAMEPLATES = Id.of("ui", "vanilla/nameplates");

    /**
     * The crosshair: the screen's centre, a zero-size point ({@code width / 2, height / 2}); only a UI anchor target, so
     * replacing it hides nothing.
     */
    public static final Id CROSSHAIR = Id.of("ui", "vanilla/crosshair");

    /**
     * The free area under the action buttons of a server dialog, above its footer button when there is one (only while the open
     * screen is such a dialog with room for a box, else the part has no bounds); only a UI anchor target, so replacing it hides
     * nothing. A {@link UiSurface#SCREEN_SIDE} contribution anchored to it sits in that area and is capped to its height; with
     * no bounds it docks beside the screen as usual.
     */
    public static final Id DIALOG_BODY = Id.of("ui", "vanilla/dialog_body");

    /**
     * The free area of the restyled player inventory where the crafting grid was (only while that screen is open, else the part
     * has no bounds); only a UI anchor target, so replacing it hides nothing. The host puts the collapsed tabs of the side panels
     * in it, one under the other; an expanded panel docks beside the screen as usual.
     */
    public static final Id INVENTORY_TABS = Id.of("ui", "vanilla/inventory_tabs");

    /**
     * The whole frame ({@code 0, 0, width, height}); only a UI anchor target (see {@link UiAnchor#fill()}), so replacing it
     * hides nothing.
     */
    public static final Id SCREEN = Id.of("ui", "vanilla/screen");

    /** Every part. */
    public static final List<Id> ALL = List.of(
            HOTBAR,
            HELD_ITEM_NAME,
            ACTION_BAR,
            AIR_BAR,
            MOUNT_HEALTH,
            HEALTH_BAR,
            FOOD_BAR,
            EXPERIENCE_LEVEL,
            ARMOR_BAR,
            INFO_BAR,
            CHAT_TOP,
            BOSS_BARS,
            OFFHAND_SLOT,
            NAMEPLATES,
            CROSSHAIR,
            DIALOG_BODY,
            INVENTORY_TABS,
            SCREEN);

    private VanillaPart() {}
}
