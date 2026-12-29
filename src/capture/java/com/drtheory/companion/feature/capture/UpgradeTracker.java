package com.drtheory.companion.feature.capture;

import com.drtheory.companion.core.domain.event.EnchantFailed;
import com.drtheory.companion.core.domain.upgrade.UpgradeAttempt;
import com.drtheory.companion.core.domain.upgrade.UpgradeItem;
import com.drtheory.companion.core.domain.upgrade.UpgradeLog;
import com.drtheory.companion.core.domain.upgrade.UpgradeWatch;
import com.drtheory.companion.core.io.DataDirs;
import com.drtheory.companion.core.io.DataLayout;
import com.drtheory.companion.core.text.Strip;
import com.drtheory.companion.platform.input.Inputs;
import com.drtheory.companion.platform.item.DrTags;
import com.drtheory.companion.platform.item.ItemRecord;
import com.drtheory.companion.platform.item.ItemSnbt;
import com.drtheory.companion.platform.session.Session;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Feeds the {@link UpgradeWatch} from the held items, the Orb of Chaos stacks and the chat, when "Track upgrades" is on, and writes
 * each attempt it settles to {@code capture/upgrades.jsonl} and publishes it as a fact. Client thread.
 */
public final class UpgradeTracker {

    private static final UpgradeWatch WATCH = new UpgradeWatch(UpgradeTracker::record);

    private UpgradeTracker() {}

    static void reset() {
        WATCH.reset();
    }

    static UpgradeItem item(ItemRecord r) {
        List<String> lore = new ArrayList<>();
        for (String l : r.lore) lore.add(Strip.strip(l).strip());
        return new UpgradeItem(
                r.drType,
                r.tier,
                r.rarity,
                r.num(DrTags.ENCHANT_LEVEL, 0),
                r.num(DrTags.ENCHANT_PROTECTED, 0) > 0,
                r.num(DrTags.ITEM_FLAGS, 0),
                r.num(DrTags.LEVEL, 0),
                r.num(DrTags.MYTHIC, 0),
                lore);
    }

    /** A held item changed (same dupe id, other data). */
    public static void changed(ItemRecord before, ItemRecord after) {
        if (!RunSettings.TRACK_UPGRADES.get() || before.dupe == null) return;
        UpgradeItem previous = item(before);
        UpgradeItem current = item(after);
        long now = System.currentTimeMillis();
        String snapshot = current.level() > previous.level() ? ItemSnbt.encode(after.icon) : null;
        WATCH.changed(before.dupe, previous, current, now, snapshot);
    }

    /**
     * A dupe item left the inventory (with no container open). The loss row keeps the whole item ({@link ItemSnbt}, the
     * form the Runs list decodes for its icon and hover), or DR's custom data when it cannot be encoded.
     */
    public static void gone(ItemRecord before) {
        if (!RunSettings.TRACK_UPGRADES.get() || before.dupe == null) return;
        String full = ItemSnbt.encode(before.icon);
        WATCH.gone(before.dupe, item(before), System.currentTimeMillis(), full != null ? full : before.snbt);
    }

    /** The Orb of Chaos stacks lost an orb (with no container open). */
    public static void orbUsed() {
        if (RunSettings.TRACK_UPGRADES.get()) WATCH.orbUsed(System.currentTimeMillis());
    }

    /** A system line (colour codes removed). */
    static void onChat(String clean) {
        EnchantFailed f = EnchantFailed.parse(clean);
        if (f == null || !RunSettings.TRACK_UPGRADES.get()) return;
        WATCH.onChat(f, System.currentTimeMillis());
    }

    public static void tick() {
        WATCH.tick(System.currentTimeMillis());
    }

    private static void record(UpgradeAttempt a) {
        File dir = DataDirs.of(DataLayout.CAPTURE);
        if (dir != null && Session.saving()) {
            dir.mkdirs();
            UpgradeLog.append(new File(dir, "upgrades.jsonl").toPath(), a);
        }
        Inputs.dispatcher().publish(a);
    }
}
