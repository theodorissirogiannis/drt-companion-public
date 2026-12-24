package com.drtheory.companion.feature.dungeon;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What a planned key still needs: per modifier type the quantity the plan wants, how many are already applied to the player's
 * Dungeon Key, in the bag and in the storage, and how many are left to buy (one Dungeon Key Fragment each). Pure: the item reading is
 * {@link ItemScan}.
 */
final class HaveNeed {

    /**
     * One planned modifier.
     *
     * @param type the modifier type
     * @param need the plan's quantity
     * @param applied how many the chosen key carries
     * @param inInventory how many the bag holds
     * @param inStorage how many the storage held when last seen
     * @param toBuy {@code max(0, need - applied - inInventory - inStorage)}
     */
    record Row(String type, int need, int applied, int inInventory, int inStorage, int toBuy) {
        int have() {
            return applied + inInventory + inStorage;
        }

        boolean covered() {
            return toBuy == 0;
        }

        /** How well the row is covered: {@code 2} done, {@code 1} partly, {@code 0} nothing. */
        int state() {
            return covered() ? 2 : have() > 0 ? 1 : 0;
        }

        /** The compact cell: {@code ✔} when covered, else {@code applied+bag+storage/need} without the empty parts ({@code 2+1/4}). */
        String cell() {
            if (covered()) return "✔";
            List<String> parts = new ArrayList<>();
            if (applied > 0) parts.add(String.valueOf(applied));
            if (inInventory > 0) parts.add(String.valueOf(inInventory));
            if (inStorage > 0) parts.add(String.valueOf(inStorage));
            return (parts.isEmpty() ? "0" : String.join("+", parts)) + "/" + need;
        }
    }

    /**
     * The result.
     *
     * @param keyIndex the index of the chosen key among the given keys, -1 when there is none
     * @param keyModifiers how many modifiers (all types) the chosen key carries
     * @param rows one row per planned type, in the plan's order
     * @param offPlan applied to the chosen key but not (or beyond what) in the plan: type to count
     * @param onKey, inBag, stored, toBuy sums over the rows
     */
    record Result(
            int keyIndex,
            int keyModifiers,
            List<Row> rows,
            Map<String, Integer> offPlan,
            int onKey,
            int inBag,
            int stored,
            int toBuy) {

        /** The row of {@code type}; null when the plan has none. */
        Row row(String type) {
            for (Row r : rows) if (r.type().equals(type)) return r;
            return null;
        }

        /** The types still to buy. */
        List<String> typesToBuy() {
            List<String> out = new ArrayList<>();
            for (Row r : rows) if (r.toBuy() > 0) out.add(r.type());
            return out;
        }

        /** {@code On key: 3 · in bag: 1 · stored: 2 · to buy: 4 fragments}. */
        String summary() {
            return "On key: " + onKey + " · in bag: " + inBag + " · stored: " + stored + " · to buy: " + toBuy
                    + (toBuy == 1 ? " fragment" : " fragments");
        }

        /** The chosen key's state: {@code key with 5 modifiers}, {@code key with no modifiers} or {@code no Dungeon Key in the bag}. */
        String keyState() {
            if (keyIndex < 0) return "no Dungeon Key in the bag";
            return keyModifiers == 0
                    ? "key with no modifiers"
                    : "key with " + keyModifiers + (keyModifiers == 1 ? " modifier" : " modifiers");
        }
    }

    private HaveNeed() {}

    /**
     * The key of {@code keys} (each its applied modifiers) that fits {@code plan} best: the most applied modifiers the plan wants
     * (up to its quantity), then the fewest applied the plan does not want. The first wins a tie; -1 when there are no keys.
     */
    static int chooseKey(Map<String, Integer> plan, List<Map<String, Integer>> keys) {
        int best = -1, bestWanted = -1, bestUnwanted = Integer.MAX_VALUE;
        for (int i = 0; i < keys.size(); i++) {
            int wanted = 0, unwanted = 0;
            for (Map.Entry<String, Integer> e : keys.get(i).entrySet()) {
                int need = plan.getOrDefault(e.getKey(), 0);
                wanted += Math.min(need, e.getValue());
                unwanted += Math.max(0, e.getValue() - need);
            }
            if (wanted > bestWanted || wanted == bestWanted && unwanted < bestUnwanted) {
                best = i;
                bestWanted = wanted;
                bestUnwanted = unwanted;
            }
        }
        return best;
    }

    /**
     * @param plan the selected key: modifier type to quantity
     * @param inventory the modifier items in the bag: type to count
     * @param storage the modifier items last seen in the storage: type to count
     * @param keys the applied modifiers of each Dungeon Key of the page's dungeon in the bag
     */
    static Result compute(
            Map<String, Integer> plan,
            Map<String, Integer> inventory,
            Map<String, Integer> storage,
            List<Map<String, Integer>> keys) {
        int idx = chooseKey(plan, keys);
        Map<String, Integer> applied = idx < 0 ? Map.of() : keys.get(idx);
        List<Row> rows = new ArrayList<>();
        int onKey = 0, inBag = 0, stored = 0, toBuy = 0;
        for (Map.Entry<String, Integer> e : plan.entrySet()) {
            int need = e.getValue();
            if (need <= 0) continue;
            int a = applied.getOrDefault(e.getKey(), 0);
            int i = inventory.getOrDefault(e.getKey(), 0);
            int s = storage.getOrDefault(e.getKey(), 0);
            Row r = new Row(e.getKey(), need, a, i, s, Math.max(0, need - a - i - s));
            rows.add(r);
            onKey += a;
            inBag += i;
            stored += s;
            toBuy += r.toBuy();
        }
        Map<String, Integer> off = new LinkedHashMap<>();
        int keyMods = 0;
        for (Map.Entry<String, Integer> e : applied.entrySet()) {
            keyMods += e.getValue();
            int extra = e.getValue() - plan.getOrDefault(e.getKey(), 0);
            if (extra > 0) off.put(e.getKey(), extra);
        }
        return new Result(idx, keyMods, rows, off, onKey, inBag, stored, toBuy);
    }
}
