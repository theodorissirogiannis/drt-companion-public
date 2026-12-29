package com.drtheory.companion.feature.capture.drops;

import com.drtheory.companion.platform.item.ItemRecord;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The comparison half of {@link InventoryWatcher}: two snapshots of what the player holds in, a list of {@link Change}s out,
 * in the order the watcher applies them (it writes the rows, counts the drops, posts the chat lines). Nothing here touches
 * Minecraft: an item is a {@link Held} (the few values the decisions read), a snapshot is {@link Snapshot}. The state that
 * lives across ticks (which dupe ids were seen, which stack kinds were baselined) is {@link State}.
 *
 * Identity: an item with a dupe id is tracked on its own by that id; everything else is a "kind" (item + damage + custom
 * data hash) with a total count.
 */
final class InventoryDiff {

    /** More than this many unseen dupe items appearing in one tick with no GUI open = inventory resync. */
    static final int BULK_SYNC_THRESHOLD = 4;

    private InventoryDiff() {}

    /**
     * What the decisions need of one item.
     *
     * @param key      {@link ItemRecord#key()}: {@code dupe:<id>} or {@code kind:<item>@<damage>#<semHash>}
     * @param slot     where the player holds it (the last slot of a kind)
     * @param dupe     the dupe id, or null for a stackable kind
     * @param semHash  hash of the data without durability and tool xp
     * @param nbtHash  hash of the data as received
     * @param count    stack size
     * @param drType   {@code dr:type}, or null (menu and UI items)
     * @param xp       {@code dr:xp}, or -1
     */
    record Held(
            String key, String slot, String dupe, String semHash, String nbtHash, int count, String drType, int xp) {
        static Held of(ItemRecord r, String slot) {
            return new Held(r.key(), slot, r.dupe, r.semHash, r.nbtHash, r.count, r.drType, r.xp);
        }

        String base() {
            return key.substring(0, key.lastIndexOf('#'));
        }
    }

    /** Everything held at one tick: dupe items by key, the slots each dupe sits in, stack kinds by key with their totals. */
    static final class Snapshot {
        static final Snapshot EMPTY = new Snapshot();

        final Map<String, Held> dupes = new HashMap<>();
        final Map<String, List<String>> dupeSlots = new HashMap<>();
        final Map<String, Integer> kinds = new HashMap<>();
        final Map<String, Held> kindHeld = new HashMap<>();

        /** Adds one occupied slot. Slots are added in the snapshot's slot order. */
        void add(Held h) {
            if (h.dupe() != null) {
                dupes.put(h.key(), h);
                dupeSlots.computeIfAbsent(h.key(), k -> new ArrayList<>()).add(h.slot());
            } else {
                kinds.merge(h.key(), h.count(), Integer::sum);
                kindHeld.put(h.key(), h);
            }
        }
    }

    /** What the watcher remembers between ticks. */
    static final class State {
        /** dupe id -> last semHash seen this session (survives world changes, cleared on disconnect). */
        final Map<String, String> known = new HashMap<>();

        final Set<String> baselinedKinds = new HashSet<>();
        final Set<String> censusedKinds = new HashSet<>();
        final Set<String> flaggedDuplicates = new HashSet<>();

        void clearSession() {
            known.clear();
            baselinedKinds.clear();
            flaggedDuplicates.clear();
        }
    }

    /**
     * The inputs that are not in the snapshots.
     *
     * @param capturing    a capture is running (otherwise nothing is written; the memory still moves)
     * @param grace        ticks left of the join grace (items appearing now are baseline)
     * @param screenOpen   a GUI screen is open
     * @param logRemovals  {@code RunSettings.LOG_REMOVALS}
     * @param logStackables {@code RunSettings.LOG_STACKABLES}
     */
    record Context(boolean capturing, int grace, boolean screenOpen, boolean logRemovals, boolean logStackables) {}

    /** One thing the watcher has to act on. */
    sealed interface Change {}

    /** The same dupe id in several slots at once (first time this session). */
    record Duplicate(String key, List<String> slots) implements Change {}

    /**
     * A dupe item that was not held a tick ago. {@code baselineReason} is "join_grace" or "bulk_sync" when it is not a drop (only
     * sent for an id never seen); {@code lastHash} is the semHash last seen for the id, null for a first sight.
     */
    record Appeared(Held now, String lastHash, String baselineReason) implements Change {}

    /** A tool's xp went up and nothing else changed. */
    record ToolXp(Held now, int gained) implements Change {}

    /** A dupe item whose data changed beyond durability and tool xp (orb, enchant, augment). */
    record Modified(Held before, Held now) implements Change {}

    /** A dupe item left the inventory; {@code inWorld} = no GUI was open (dropped, used or handed in). */
    record Removed(Held before, boolean inWorld) implements Change {}

    /** A stack kind present at join / resync (not a drop). */
    record KindBaseline(Held now, int total, String reason) implements Change {}

    /** A stack kind's total went up by {@code delta} (after offsetting in-place data changes). */
    record KindGain(Held now, int delta, int total, boolean firstCensus) implements Change {}

    /** Stack losses left after offsetting in-place data changes: items handed in or placed (altar offerings). */
    record ItemLeft(Held kind, int count) implements Change {}

    /** The changes between {@code prev} and {@code cur}, in the order they are applied. {@code state} is updated. */
    static List<Change> diff(Snapshot prev, Snapshot cur, State state, Context ctx) {
        List<Change> out = new ArrayList<>();
        duplicates(cur, state, ctx, out);
        List<String> appeared = appeared(prev, cur);
        boolean asBaseline = ctx.grace() > 0 || bulk(appeared, cur, state, ctx);
        arrivals(appeared, cur, state, ctx, asBaseline, out);
        modifications(prev, cur, state, ctx, out);
        removals(prev, cur, ctx, out);
        kinds(prev, cur, state, ctx, asBaseline, out);
        return out;
    }

    private static void duplicates(Snapshot cur, State state, Context ctx, List<Change> out) {
        for (Map.Entry<String, List<String>> e : cur.dupeSlots.entrySet()) {
            boolean twice = e.getValue().size() > 1 && state.flaggedDuplicates.add(e.getKey());
            if (twice && ctx.capturing()) out.add(new Duplicate(e.getKey(), e.getValue()));
        }
    }

    private static List<String> appeared(Snapshot prev, Snapshot cur) {
        List<String> appeared = new ArrayList<>();
        for (String k : cur.dupes.keySet()) if (!prev.dupes.containsKey(k)) appeared.add(k);
        return appeared;
    }

    /** More than {@link #BULK_SYNC_THRESHOLD} unseen dupe ids at once with no GUI open: the server resent the inventory. */
    private static boolean bulk(List<String> appeared, Snapshot cur, State state, Context ctx) {
        int unseen = 0;
        for (String k : appeared) if (!state.known.containsKey(cur.dupes.get(k).dupe())) unseen++;
        return !ctx.screenOpen() && unseen > BULK_SYNC_THRESHOLD;
    }

    private static void arrivals(
            List<String> appeared, Snapshot cur, State state, Context ctx, boolean asBaseline, List<Change> out) {
        String reason = ctx.grace() > 0 ? "join_grace" : "bulk_sync";
        for (String k : appeared) {
            Held h = cur.dupes.get(k);
            String lastHash = state.known.put(h.dupe(), h.semHash());
            if (asBaseline) {
                if (lastHash == null && ctx.capturing()) out.add(new Appeared(h, null, reason));
            } else if (ctx.capturing()) {
                out.add(new Appeared(h, lastHash, null));
            }
        }
    }

    private static void modifications(Snapshot prev, Snapshot cur, State state, Context ctx, List<Change> out) {
        for (Map.Entry<String, Held> e : cur.dupes.entrySet()) {
            Held before = prev.dupes.get(e.getKey());
            Held now = e.getValue();
            if (before == null || before.nbtHash().equals(now.nbtHash())) continue;
            state.known.put(now.dupe(), now.semHash());
            if (!ctx.capturing() || ctx.grace() > 0) continue;
            if (!before.semHash().equals(now.semHash())) out.add(new Modified(before, now));
            else if (before.xp() >= 0 && now.xp() > before.xp() && now.drType() != null)
                out.add(new ToolXp(now, now.xp() - before.xp()));
        }
    }

    private static void removals(Snapshot prev, Snapshot cur, Context ctx, List<Change> out) {
        if (!ctx.logRemovals() || !ctx.capturing() || ctx.grace() != 0) return;
        for (Map.Entry<String, Held> e : prev.dupes.entrySet())
            if (!cur.dupes.containsKey(e.getKey())) out.add(new Removed(e.getValue(), !ctx.screenOpen()));
    }

    /**
     * Stackables / non-dupe kinds. A kind whose data changes in place (a lore line that updates) shows as -N of the old kind
     * and +N of the new one in the same tick; gains are offset by losses of the same base kind.
     */
    private static void kinds(
            Snapshot prev, Snapshot cur, State state, Context ctx, boolean asBaseline, List<Change> out) {
        Map<String, Integer> lossByBase = lossByBase(prev, cur);
        String reason = ctx.grace() > 0 ? "join_grace" : "bulk_sync";
        for (Map.Entry<String, Integer> e : cur.kinds.entrySet()) {
            String k = e.getKey();
            Held h = cur.kindHeld.get(k);
            if (h.drType() == null) continue; // menu / UI items
            int delta = e.getValue() - prev.kinds.getOrDefault(k, 0);
            if (delta <= 0) continue;
            if (asBaseline) {
                if (state.baselinedKinds.add(k) && ctx.capturing()) out.add(new KindBaseline(h, e.getValue(), reason));
                continue;
            }
            delta = offset(lossByBase, h.base(), delta);
            if (delta <= 0 || !ctx.capturing() || !ctx.logStackables()) continue;
            out.add(new KindGain(h, delta, e.getValue(), state.censusedKinds.add(k)));
        }
        if (ctx.capturing() && ctx.grace() == 0 && !asBaseline && !ctx.screenOpen()) lost(prev, lossByBase, out);
    }

    /** Base kind -> how many of its items the player lost this tick (summed over the kinds that shrank). */
    static Map<String, Integer> lossByBase(Snapshot prev, Snapshot cur) {
        Map<String, Integer> lossByBase = new HashMap<>();
        for (Map.Entry<String, Integer> e : prev.kinds.entrySet()) {
            int loss = e.getValue() - cur.kinds.getOrDefault(e.getKey(), 0);
            if (loss > 0) lossByBase.merge(e.getKey().substring(0, e.getKey().lastIndexOf('#')), loss, Integer::sum);
        }
        return lossByBase;
    }

    /** Uses up losses of the base kind against a gain; returns what is left of the gain. */
    private static int offset(Map<String, Integer> lossByBase, String base, int delta) {
        Integer loss = lossByBase.get(base);
        if (loss == null || loss <= 0) return delta;
        int used = Math.min(loss, delta);
        lossByBase.put(base, loss - used);
        return delta - used;
    }

    private static void lost(Snapshot prev, Map<String, Integer> lossByBase, List<Change> out) {
        for (Map.Entry<String, Integer> e : lossByBase.entrySet()) {
            if (e.getValue() <= 0) continue;
            for (Map.Entry<String, Held> k : prev.kindHeld.entrySet()) {
                if (k.getKey().startsWith(e.getKey() + "#") && k.getValue().drType() != null) {
                    out.add(new ItemLeft(k.getValue(), e.getValue()));
                    break;
                }
            }
        }
    }
}
