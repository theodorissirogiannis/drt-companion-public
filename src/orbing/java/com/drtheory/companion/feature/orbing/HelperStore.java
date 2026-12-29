package com.drtheory.companion.feature.orbing;

import com.drtheory.companion.core.config.GameState;
import com.drtheory.companion.core.config.StateSlot;
import com.drtheory.companion.core.domain.OrbType;
import com.drtheory.companion.feature.orbing.imprint.api.AutoImprints;
import com.drtheory.companion.feature.orbing.model.MarkQueue;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * What the Reforge, Divinity, Planner and Imprint pages remember between openings, relogs and launches, kept in the orbing state
 * file ({@code state/orbing.json}) under {@code helper.*}:
 * <ul>
 *   <li>{@code helper.page}: the open tab ({@code type}, its name, and {@code set}, the rule set being edited) and the orb limit.
 *   <li>{@code helper.rules.<dupe>|<TYPE>}: the target sets of one item on one page ({@link OrbRules#toJson()}); {@code helper.ruleKeys}
 *       lists them, the oldest dropped past {@value #MAX_RULES}.
 *   <li>{@code helper.queue}: the marked items ({@link MarkQueue#toJson()}); the first is the item being worked on.
 * </ul>
 * The planner's and the imprint step's own keys are written by {@link Planner} and {@link AutoImprints} through {@link #slot}.
 * A run's own state (counts, a paused step) is never stored. Each value is re-read when the file holds something other than what
 * was last written here, so a bound character folder shows its own setup.
 */
public final class HelperStore {

    static final int MAX_RULES = 40;

    private static final StateSlot PAGE = slot("helper.page"),
            QUEUE = slot("helper.queue"),
            KEYS = slot("helper.ruleKeys");

    private static OrbType type = OrbType.REFORGE;
    private static int set;
    private static int limit = -1;
    private static final MarkQueue QUEUE_VALUE = new MarkQueue();
    private static final Map<String, StateSlot> RULE_SLOTS = new HashMap<>();
    private static final Map<String, OrbRules> RULES = new HashMap<>();

    private HelperStore() {}

    public static StateSlot slot(String key) {
        return new StateSlot(GameState::orbing, key);
    }

    // ------------------------------------------------------------------ page

    private static void loadPage() {
        JsonElement e = PAGE.changed();
        if (e == null) return;
        type = OrbType.REFORGE;
        set = 0;
        limit = -1;
        if (!e.isJsonObject()) return;
        JsonObject o = e.getAsJsonObject();
        try {
            if (o.has("type")) type = OrbType.valueOf(o.get("type").getAsString());
            if (o.has("set"))
                set = Math.max(0, Math.min(OrbRules.SETS - 1, o.get("set").getAsInt()));
            if (o.has("limit")) limit = Math.max(-1, o.get("limit").getAsInt());
        } catch (RuntimeException bad) {
            // values are read in order: the first unreadable one and those after it keep the defaults above
        }
    }

    private static void savePage() {
        JsonObject o = new JsonObject();
        o.addProperty("type", type.name());
        o.addProperty("set", set);
        o.addProperty("limit", limit);
        PAGE.write(o);
    }

    static OrbType type() {
        loadPage();
        return type;
    }

    static void setType(OrbType t) {
        loadPage();
        type = t;
        savePage();
    }

    static int set() {
        loadPage();
        return set;
    }

    static void setSet(int i) {
        loadPage();
        set = i;
        savePage();
    }

    /** The orb limit the player set, -1 when none (the setting's default applies). */
    static int limit() {
        loadPage();
        return limit;
    }

    static void setLimit(int v) {
        loadPage();
        limit = v;
        savePage();
    }

    // ------------------------------------------------------------------ rules

    /** The rule sets of an item on a page ({@code key}: {@code <dupe>|<TYPE>}); the live object, saved by {@link #saveRules}. */
    static OrbRules rules(String key) {
        OrbRules r = RULES.computeIfAbsent(key, k -> new OrbRules());
        JsonElement e =
                RULE_SLOTS.computeIfAbsent(key, k -> slot("helper.rules." + k)).changed();
        if (e != null) {
            r.clear();
            if (e.isJsonObject()) r.fromJson(e.getAsJsonObject());
        }
        return r;
    }

    /** The queue moved on: the finished item's sets ({@code from}) become the next item's ({@code to}), saved under its own key. */
    static void carryRules(String from, String to) {
        if (from.equals(to)) return;
        OrbRules src = rules(from);
        OrbRules dst = rules(to);
        dst.clear();
        dst.fromJson(src.toJson());
        saveRules(to, dst);
    }

    static void saveRules(String key, OrbRules r) {
        StateSlot s = RULE_SLOTS.computeIfAbsent(key, k -> slot("helper.rules." + k));
        List<String> keys = ruleKeys();
        if (!r.anyTargets()) {
            s.remove();
            if (keys.remove(key)) writeKeys(keys);
            return;
        }
        s.write(r.toJson());
        keys.remove(key);
        keys.add(key);
        while (keys.size() > MAX_RULES) {
            String old = keys.remove(0);
            RULE_SLOTS.computeIfAbsent(old, k -> slot("helper.rules." + k)).remove();
            RULES.remove(old);
        }
        writeKeys(keys);
    }

    private static List<String> ruleKeys() {
        List<String> out = new ArrayList<>();
        JsonElement e = KEYS.changed();
        JsonElement cur = e != null ? e : GameState.orbing().element("helper.ruleKeys");
        if (cur != null && cur.isJsonArray())
            for (JsonElement k : cur.getAsJsonArray()) if (k.isJsonPrimitive()) out.add(k.getAsString());
        return out;
    }

    private static void writeKeys(List<String> keys) {
        JsonArray a = new JsonArray();
        keys.forEach(a::add);
        KEYS.write(a);
    }

    // ------------------------------------------------------------------ queue

    /** The marked items; the live object, saved by {@link #saveQueue}. */
    static MarkQueue queue() {
        JsonElement e = QUEUE.changed();
        if (e != null) QUEUE_VALUE.fromJson(e);
        return QUEUE_VALUE;
    }

    static void saveQueue() {
        if (QUEUE_VALUE.size() == 0) QUEUE.remove();
        else QUEUE.write(QUEUE_VALUE.toJson());
    }

    // ------------------------------------------------------------------ reset

    /**
     * Forgets everything the page {@code t} remembers: the rule sets of every item on it, the shared tab state (set, limit) and the
     * queue. The other pages keep their rules.
     */
    static void resetPage(OrbType t) {
        for (String k : ruleKeys()) if (k.endsWith("|" + t)) saveRulesCleared(k);
        queue().clear();
        saveQueue();
        loadPage();
        set = 0;
        limit = -1;
        savePage();
    }

    private static void saveRulesCleared(String key) {
        OrbRules r = rules(key);
        r.clear();
        saveRules(key, r);
    }

    /** Reads a string array under a JSON object member, as a list. */
    public static List<String> strings(@Nullable JsonElement a) {
        List<String> out = new ArrayList<>();
        if (a != null && a.isJsonArray())
            for (JsonElement e : a.getAsJsonArray()) if (e.isJsonPrimitive()) out.add(e.getAsString());
        return out;
    }

    public static JsonArray array(List<String> l) {
        JsonArray a = new JsonArray();
        for (String s : l) a.add(new JsonPrimitive(s));
        return a;
    }
}
