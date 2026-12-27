package com.drtheory.companion.feature.augment;

import com.drtheory.companion.core.config.GameState;
import com.drtheory.companion.core.config.StateSlot;
import com.drtheory.companion.feature.augment.model.AugmentRules;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * What the Augment page remembers between openings, relogs and launches: the target sets of the items last in the smith, kept in
 * {@code state/augment-costs.json} under {@code helper.augment} ({@code cur}: the dupe id of the item the live rules belong to;
 * {@code items}: dupe id to {@link AugmentRules#toJson()}, the oldest dropped past {@value #MAX_ITEMS}). An empty smith changes
 * nothing; another item gets its own sets (empty the first time). The gem limit and "No cap" are settings and are not stored here.
 */
final class AugmentHelperState {

    static final int MAX_ITEMS = 20;

    private static final StateSlot SLOT = new StateSlot(GameState::augmentCosts, "helper.augment");

    private static String current = "";

    private AugmentHelperState() {}

    private static JsonObject root() {
        JsonElement e = GameState.augmentCosts().element("helper.augment");
        return e != null && e.isJsonObject() ? e.getAsJsonObject() : new JsonObject();
    }

    private static JsonObject items(JsonObject root) {
        JsonElement i = root.get("items");
        if (i != null && i.isJsonObject()) return i.getAsJsonObject();
        JsonObject out = new JsonObject();
        root.add("items", out);
        return out;
    }

    /** Takes the stored sets into {@code rules} when the file holds something this session has not read or written. */
    private static void load(AugmentRules rules) {
        JsonElement e = SLOT.changed();
        if (e == null) return;
        rules.clear();
        current = "";
        if (!e.isJsonObject()) return;
        JsonObject o = e.getAsJsonObject();
        JsonElement cur = o.get("cur");
        if (cur == null || !cur.isJsonPrimitive()) return;
        current = cur.getAsString();
        JsonElement mine = items(o).get(current);
        if (mine != null && mine.isJsonObject()) rules.fromJson(mine.getAsJsonObject());
    }

    /**
     * The smith shows {@code dupe} ("" for none). Returns true when it is another item than the rules belong to: the old item's
     * sets are stored and the new item's come in.
     */
    static boolean onItem(AugmentRules rules, String dupe) {
        load(rules);
        if (dupe.isEmpty() || dupe.equals(current)) return false;
        store(rules);
        rules.clear();
        current = dupe;
        JsonObject root = root();
        JsonElement mine = items(root).get(dupe);
        if (mine != null && mine.isJsonObject()) rules.fromJson(mine.getAsJsonObject());
        store(rules);
        return true;
    }

    /** Writes the live sets under the current item (after an edit; the panel has read the file when it drew). */
    static void save(AugmentRules rules) {
        store(rules);
    }

    private static void store(AugmentRules rules) {
        JsonObject root = root();
        JsonObject items = items(root);
        if (!current.isEmpty()) {
            items.remove(current);
            if (rules.anyTargets()) items.add(current, rules.toJson());
            while (items.size() > MAX_ITEMS)
                items.remove(items.keySet().iterator().next());
        }
        root.addProperty("cur", current);
        SLOT.write(root);
    }

    /** Reset: the sets of the current item go back to empty (the other items keep theirs). */
    static void reset(AugmentRules rules) {
        load(rules);
        rules.clear();
        store(rules);
    }
}
