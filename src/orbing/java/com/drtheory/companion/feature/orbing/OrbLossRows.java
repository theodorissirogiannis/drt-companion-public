package com.drtheory.companion.feature.orbing;

import com.drtheory.companion.core.domain.Rarity;
import com.drtheory.companion.core.domain.upgrade.UpgradeAttempt;
import com.drtheory.companion.core.domain.upgrade.UpgradeLosses;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The Runs list's rows for lost items (pure): one row for every Chaos attempt that cost the player an item, see
 * {@link UpgradeLosses#isLoss}. A row is an {@link OrbLog.Run} with {@link OrbLog.Run#loss} set, so the list sorts and groups it like a
 * run; it is not a run (the totals ignore it) and it is read-only.
 */
final class OrbLossRows {

    private OrbLossRows() {}

    /** The rows of the lost items among {@code attempts}, newest first. */
    static List<OrbLog.Run> rows(List<UpgradeAttempt> attempts) {
        List<OrbLog.Run> out = new ArrayList<>();
        for (UpgradeAttempt a : UpgradeLosses.losses(attempts))
            if (a.kind() == UpgradeAttempt.Kind.CHAOS) out.add(row(a));
        return out;
    }

    static OrbLog.Run row(UpgradeAttempt a) {
        OrbLog.Run r = new OrbLog.Run();
        r.t = a.t();
        r.item = OrbUpgradeRows.kindName(a.itemType());
        r.snbt = a.snbt();
        r.result = UpgradeLosses.reason(a);
        r.loss = a;
        return r;
    }

    /** "T5 · Legendary · +8": the tier, the rarity (left out when unknown) and the level the item had. */
    static String meta(UpgradeAttempt a) {
        StringBuilder b = new StringBuilder();
        if (a.tier() > 0) b.append('T').append(a.tier());
        String tag = Rarity.effective(a.mythic(), a.rarity());
        if (!tag.isEmpty()) {
            if (b.length() > 0) b.append(" · ");
            Rarity known = Rarity.parse(tag);
            String r = tag.toLowerCase(Locale.ROOT);
            b.append(known != null ? known.display() : Character.toUpperCase(r.charAt(0)) + r.substring(1));
        }
        if (b.length() > 0) b.append(" · ");
        return b.append('+').append(a.levelAfter()).toString();
    }

    /** The two lines of a row: the title (the item's name, else its type) with {@link #meta}, and the result. */
    static String title(OrbLog.Run r, String name) {
        return "§c✘ §f" + (name == null || name.isEmpty() ? r.item : name) + " §8· §7" + meta(r.loss);
    }
}
