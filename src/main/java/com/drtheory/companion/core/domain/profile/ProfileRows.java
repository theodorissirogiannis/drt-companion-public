package com.drtheory.companion.core.domain.profile;

import com.drtheory.companion.core.io.RowUpcasters;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.List;

/**
 * The body of a {@code capture/profile.jsonl} row: what one Profile page showed, as JSON. Only what the page says about the
 * character: the stat lines with their sources, the skill nodes and the trinket names. No guild name and no join date (the
 * overview shows them, the reader does not keep them).
 */
public final class ProfileRows {

    /** The version of a {@code profile.jsonl} row (key {@code v}). */
    public static final RowUpcasters ROWS = new RowUpcasters("v", 1, 0, 0, List.of(o -> o));

    private ProfileRows() {}

    /** {@code page}, {@code stats}, {@code nodes} and {@code trinkets} of the reading; a list the page does not have is left out. */
    public static JsonObject body(ProfileReading r) {
        return body(r, true);
    }

    /**
     * What decides whether a reading is a change: the body without the timed buffs, which come and go (a fish buff in the Item Find
     * breakdown is not a change of the character) and without the totals, which follow from the sources.
     */
    public static String changeKey(ProfileReading r) {
        return body(r, false).toString();
    }

    private static JsonObject body(ProfileReading r, boolean withBuffs) {
        JsonObject o = new JsonObject();
        o.addProperty("page", r.page().name().toLowerCase(java.util.Locale.ROOT));
        if (!r.stats().isEmpty()) {
            JsonArray a = new JsonArray();
            for (StatLine s : r.stats()) {
                JsonObject j = new JsonObject();
                j.addProperty("name", s.name());
                if (withBuffs) j.addProperty("total", s.totalText());
                JsonArray src = new JsonArray();
                for (Source x : s.sources()) {
                    if (!withBuffs && x.kind() == SourceKind.BUFF) continue;
                    JsonObject sj = new JsonObject();
                    sj.addProperty("label", x.label());
                    sj.addProperty("kind", x.kind().name().toLowerCase(java.util.Locale.ROOT));
                    sj.addProperty("value", x.value());
                    src.add(sj);
                }
                j.add("sources", src);
                a.add(j);
            }
            o.add("stats", a);
        }
        if (!r.nodes().isEmpty()) {
            JsonArray a = new JsonArray();
            for (SkillNode n : r.nodes()) {
                JsonObject j = new JsonObject();
                j.addProperty("name", n.name());
                j.addProperty("kind", n.kind().name().toLowerCase(java.util.Locale.ROOT));
                j.addProperty("rank", n.rank());
                j.addProperty("max", n.max());
                j.addProperty("current", n.current());
                j.addProperty("next", n.next());
                if (!n.tree().isEmpty()) j.addProperty("tree", n.tree());
                a.add(j);
            }
            o.add("nodes", a);
        }
        if (!r.trinkets().isEmpty()) {
            JsonArray a = new JsonArray();
            for (ProfileReading.TrinketSlot t : r.trinkets()) {
                JsonObject j = new JsonObject();
                j.addProperty("slot", t.slot());
                j.addProperty("name", t.name());
                a.add(j);
            }
            o.add("trinkets", a);
        }
        return o;
    }
}
