package com.drtheory.companion.feature.shopping;

import com.drtheory.companion.api.v0.SettingsEntry;
import com.drtheory.companion.api.v0.SettingsPage;
import com.drtheory.companion.core.config.CompanionConfig;
import com.drtheory.companion.core.config.Setting;
import com.drtheory.companion.core.config.Settings;
import java.util.List;

/** Settings → Shopping (section "shopping" of drtcompanion.json); the flags themselves are in {@link ShopFlagStore}. */
public final class ShopSettings {

    public static final int MAX_PRICE = 999_999_999;

    /** shopping.floatingFrames: the item frames floating over shops that hold flagged items (off hides them all and keeps them). */
    public static final Setting<Boolean> FRAMES =
            Setting.bool("shopping", "floatingFrames", true).gatedBy(Settings.MODULE_SHOPPING);
    /** shopping.priceHelp: the lowest / median / highest price of similar items beside DR's "Price" dialog when stocking an item. */
    public static final Setting<Boolean> PRICE_HELP =
            Setting.bool("shopping", "priceHelp", true).gatedBy(Settings.MODULE_SHOPPING);
    /** shopping.trackTrades: the purchases and sales you make in player shops, written to the shop log. */
    public static final Setting<Boolean> TRADES =
            Setting.bool("shopping", "trackTrades", true).gatedBy(Settings.MODULE_SHOPPING);
    /** shopping.flagPrices: the price drawn on each flagged item inside a shop. */
    public static final Setting<Boolean> FLAG_PRICES =
            Setting.bool("shopping", "flagPrices", true).gatedBy(Settings.MODULE_SHOPPING);

    /** The Shopping tab of the Settings screen: the module's switch and its four rows. */
    static SettingsPage page() {
        return SettingsPage.tab(
                ShoppingDrtModule.ID,
                ShoppingDrtModule.ID,
                Settings.MODULE_SHOPPING,
                "modules",
                10,
                List.of(
                        new SettingsEntry.Toggle("shopFrames", FRAMES),
                        new SettingsEntry.Toggle("shopPriceHelp", PRICE_HELP),
                        new SettingsEntry.Toggle("shopTrades", TRADES),
                        new SettingsEntry.Toggle("shopFlagPrices", FLAG_PRICES)));
    }

    /** Registers the settings and the page with the host. */
    public static void register(com.drtheory.companion.api.v0.ModuleContext ctx) {
        ctx.settings().register(FRAMES, PRICE_HELP, TRADES, FLAG_PRICES);
        ctx.settings().page(page());
    }

    /** The inventory panel starts collapsed so it does not push Orbing's odds box away; the shop panel starts open. */
    public static boolean collapsed(boolean inShop) {
        return CompanionConfig.getBool("shopping", inShop ? "shopCollapsed" : "collapsed", !inShop);
    }

    public static void setCollapsed(boolean inShop, boolean v) {
        CompanionConfig.setBool("shopping", inShop ? "shopCollapsed" : "collapsed", v);
    }

    private ShopSettings() {}
}
