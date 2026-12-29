package com.drtheory.companion.feature.capture.drops;

import com.drtheory.companion.core.io.Json;
import com.drtheory.companion.platform.item.DrTags;
import com.drtheory.companion.platform.item.ItemRecord;
import com.drtheory.companion.platform.item.ItemSnbt;
import com.drtheory.companion.platform.session.Session;
import java.util.Map;

/**
 * drops.jsonl — one row per gear drop with the item exactly as it dropped, in a readable JSON shape:
 * <pre>
 * {"event":"gear_drop","run":"run-…","name":"Leather Coif","type":"ARMOR","item":"minecraft:leather_helmet",
 *  "tier":1,"rarity":"COMMON","level":4,"enchant":0,
 *  "stats":{"health_points":43,"armor":[3,3],"energy_regen":2.99},       // base stats (above the blank lore line)
 *  "bonus":{"strength":179,"vitality":175},                               // rolled stats (below it)
 *  "origin":"Monster Drop (Player1/…)","dupe":"…","lore":[…],"stack":"{count:1,id:…,components:{…}}"}
 * </pre>
 * Shown per run in Run history → ITEMS.
 */
public final class DropLog {

    public static void write(ItemRecord r) {
        if (Session.dropsWriter() == null || !Session.capturing()) return;
        Json j = Session.baseRow("gear_drop")
                .put("name", r.cleanName())
                .put("type", r.drType)
                .put("item", r.itemId)
                .put("tier", r.tier)
                .put("rarity", r.effectiveRarity())
                .put("level", r.num(DrTags.LEVEL, 0))
                .put("enchant", r.num("enchant", 0))
                .raw("stats", stats(r.stats("modifiers")))
                .raw("bonus", stats(r.stats("temp_modifiers")))
                .put("origin", r.str(DrTags.ORIGIN))
                .put("dupe", r.dupe)
                .putStrings("lore", r.lore);
        String stack = ItemSnbt.encode(r.icon);
        if (stack != null) j.put(DropStacks.STACK, stack);
        if (r.str(DrTags.CUSTOM_NAME) != null)
            j.put("set", r.str(DrTags.CUSTOM_SET)).put("namedItem", r.str(DrTags.CUSTOM_NAME));
        Session.dropsWriter().write(j.toString());
    }

    /** {"armor":[3,3],"health_points":43} — single values unwrapped, ranges as [min,max]. */
    static String stats(Map<String, double[]> m) {
        StringBuilder sb = new StringBuilder("{");
        boolean first = true;
        for (Map.Entry<String, double[]> e : m.entrySet()) {
            if (!first) sb.append(',');
            first = false;
            sb.append(Json.str(e.getKey())).append(':');
            double[] v = e.getValue();
            if (v.length == 1) sb.append(Json.num(round(v[0])));
            else {
                sb.append('[');
                for (int i = 0; i < v.length; i++) sb.append(i > 0 ? "," : "").append(Json.num(round(v[i])));
                sb.append(']');
            }
        }
        return sb.append('}').toString();
    }

    private static double round(double v) {
        return Math.round(v * 100) / 100.0;
    }

    private DropLog() {}
}
