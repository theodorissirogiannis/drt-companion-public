package com.drtheory.companion.feature.shopping;

import com.drtheory.companion.core.config.CompanionConfig;

/** Settings → Shopping (section "shopping" of drtcompanion.json); the flags themselves are in {@link ShopFlagStore}. */
public final class ShopSettings {

    public static final int MAX_PRICE = 999_999_999;

    /** The inventory panel starts collapsed so it does not push Orbing's odds box away; the shop panel starts open. */
    public static boolean collapsed(boolean inShop) {
        return CompanionConfig.getBool("shopping", inShop ? "shopCollapsed" : "collapsed", !inShop);
    }

    public static void setCollapsed(boolean inShop, boolean v) {
        CompanionConfig.setBool("shopping", inShop ? "shopCollapsed" : "collapsed", v);
    }

    private ShopSettings() {}
}
