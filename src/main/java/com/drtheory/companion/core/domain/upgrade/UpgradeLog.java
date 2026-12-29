package com.drtheory.companion.core.domain.upgrade;

import com.drtheory.companion.core.domain.upgrade.UpgradeAttempt.Kind;
import com.drtheory.companion.core.domain.upgrade.UpgradeAttempt.Outcome;
import com.drtheory.companion.core.io.Jsonl;
import com.drtheory.companion.core.io.RowUpcasters;
import com.google.gson.JsonObject;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** {@code capture/upgrades.jsonl}: one row per attempt, written by capture and read by the summary and {@code scripts/upgrades}. */
public final class UpgradeLog {

    /**
     * The version of a row (key {@code v}, written first); v2 added optional {@code snbt} for item snapshots. V1 rows are read as they are. The
     * {@code mythic} field (the item's {@code dr:mythic} before the attempt) was added without a bump: a row without it reads
     * through {@link #inferMythic}.
     */
    public static final RowUpcasters ROWS = new RowUpcasters("v", 2, 0, 0, List.of(o -> o, o -> o));

    private UpgradeLog() {}

    /** The row for an attempt. */
    public static String row(UpgradeAttempt a) {
        JsonObject o = new JsonObject();
        o.addProperty("v", ROWS.current());
        o.addProperty("t", a.t());
        o.addProperty("id", a.id());
        o.addProperty("kind", a.kind().name().toLowerCase(Locale.ROOT));
        o.addProperty("item", a.itemType());
        o.addProperty("tier", a.tier());
        o.addProperty("rarity", a.rarity());
        if (a.kind() == Kind.ENCHANT) o.addProperty("target", a.target());
        o.addProperty("prot", a.protectedBefore());
        o.addProperty("outcome", a.outcome().name().toLowerCase(Locale.ROOT));
        o.addProperty("level", a.levelAfter());
        if (a.improvement() != null)
            o.addProperty("improve", a.improvement().name().toLowerCase(Locale.ROOT));
        if (!a.detail().isEmpty()) o.addProperty("detail", a.detail());
        if (!a.snbt().isEmpty()) o.addProperty("snbt", a.snbt());
        if (a.mythicKnown()) o.addProperty("mythic", a.mythic());
        return o.toString();
    }

    public static void append(Path file, UpgradeAttempt a) {
        Jsonl.append(file, row(a));
    }

    /** The attempts of a file, a row once per id; unreadable rows are skipped. */
    public static List<UpgradeAttempt> load(Path file) {
        return parse(Jsonl.lines(file));
    }

    public static List<UpgradeAttempt> parse(List<String> lines) {
        List<UpgradeAttempt> out = new ArrayList<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (String line : lines) {
            JsonObject o = Jsonl.object(line);
            if (o == null) continue;
            ROWS.current(o);
            try {
                Kind kind = Kind.valueOf(o.get("kind").getAsString().toUpperCase(Locale.ROOT));
                Outcome outcome = Outcome.valueOf(o.get("outcome").getAsString().toUpperCase(Locale.ROOT));
                String id = o.get("id").getAsString();
                if (!seen.add(id)) continue;
                out.add(new UpgradeAttempt(
                        id,
                        o.get("t").getAsLong(),
                        kind,
                        str(o, "item"),
                        o.has("tier") ? o.get("tier").getAsInt() : 0,
                        str(o, "rarity"),
                        o.has("target") ? o.get("target").getAsInt() : 0,
                        o.has("prot") && o.get("prot").getAsBoolean(),
                        outcome,
                        o.has("level") ? o.get("level").getAsInt() : 0,
                        improvement(o),
                        str(o, "detail"),
                        str(o, "snbt"),
                        o.has("mythic") ? o.get("mythic").getAsInt() : inferMythic(o)));
            } catch (RuntimeException e) {
                // a row of another shape: skipped
            }
        }
        return out;
    }

    /** The result of a chaos row; an earlier jar's "other" whose detail shows an augment on every line reads as augment_all. */
    private static ChaosImprovement improvement(JsonObject o) {
        if (!o.has("improve")) return null;
        ChaosImprovement c = ChaosImprovement.byName(o.get("improve").getAsString());
        return c == ChaosImprovement.OTHER && ChaosImprovement.detailAugmentsEveryLine(str(o, "detail"))
                ? ChaosImprovement.AUGMENT_ALL
                : c;
    }

    private static final java.util.regex.Pattern SNBT_MYTHIC = java.util.regex.Pattern.compile("\"dr:mythic\":(\\d+)");

    /**
     * The mythic tag of a row that has no {@code mythic} field: from the lost item's tag, a MYTHIC rarity, a transcend (only a
     * mythic item can) or a "one more line" (only a normal item can); -1 when none of these says.
     */
    static int inferMythic(JsonObject o) {
        String snbt = str(o, "snbt");
        java.util.regex.Matcher m = SNBT_MYTHIC.matcher(snbt);
        if (m.find()) return Integer.parseInt(m.group(1));
        if (snbt.contains("dr:level")) return 0;
        if (str(o, "rarity").endsWith("MYTHIC")) return str(o, "rarity").startsWith("RED") ? 2 : 1;
        String improve = str(o, "improve");
        if (improve.equals("transmute") || improve.equals("transcend")) return 1;
        if (improvement(o) == ChaosImprovement.AUGMENT_ALL) return 2;
        if (improve.equals("one_more_line")) return 0;
        return -1;
    }

    private static String str(JsonObject o, String k) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : "";
    }
}
