package com.drtheory.companion.feature.orbing;

import com.drtheory.companion.core.config.OrbSettings;
import com.drtheory.companion.core.domain.OrbType;
import com.drtheory.companion.core.text.DrDialogs;
import com.drtheory.companion.feature.orbing.planner.api.Planner;
import com.drtheory.companion.platform.dialog.DialogState;
import java.util.Map;

/**
 * The Enchanter's Upgrades page names the village's orb buffs ("Orb of Divinity Buff … Now 30% Minimum"): seeing it sets Settings →
 * Orbing's Reforge / Divinity minimum, which the orbing odds use, so the player no longer types it in. The imprint page
 * ("Imprint for 750 gems" over an item) sets the orbing planner's imprint price for that item's tier and rarity.
 */
public final class EnchanterUpgrades {

    /** A dialog was read: an Enchanter's page sets the minimums. */
    public static void onShown(DialogState.Shown s) {
        if (!DrDialogs.isEnchanter(s.title())) return;
        seen(s.visible());
        long price = DrDialogs.imprintCost(s.visible());
        PlanItemReader.Gear g = price > 0 ? PlanItemReader.read(s.item()) : null;
        if (g != null && g.tier() > 0 && price <= Integer.MAX_VALUE)
            Planner.get().setImprintPrice(g.tier(), g.rarity(), (int) price);
    }

    /** The visible text of an Enchanter dialog. */
    static void seen(String visible) {
        Map<String, Integer> b = DrDialogs.buffs(visible);
        Integer d = b.get("divinity"), r = b.get("reforging");
        if (d != null && d != OrbSettings.minimumPct(OrbType.DIVINITY)) OrbSettings.setMinimumPct(OrbType.DIVINITY, d);
        if (r != null && r != OrbSettings.minimumPct(OrbType.REFORGE)) OrbSettings.setMinimumPct(OrbType.REFORGE, r);
    }

    private EnchanterUpgrades() {}
}
