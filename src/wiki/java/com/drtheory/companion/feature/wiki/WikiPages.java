package com.drtheory.companion.feature.wiki;

import com.drtheory.companion.core.io.BundledJson;
import com.drtheory.companion.core.io.Failures;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** The wiki screen's hand-maintained pages: the FAQ and the server tips (bundled JSON, read once). */
public final class WikiPages {

    /** The FAQ (assets/drtcompanion/wiki/faq.json, hand-maintained from the DRT site): {name, questions[{q, a[]}]}. */
    public record FaqSection(String name, List<String[]> questions, List<List<String>> answers) {}

    private static List<FaqSection> faq;

    public static synchronized List<FaqSection> faq() {
        if (faq != null) return Collections.unmodifiableList(faq);
        faq = new ArrayList<>();
        JsonObject root = BundledJson.object("/assets/drtcompanion/wiki/faq.json");
        if (root == null) return Collections.unmodifiableList(faq);
        try {
            for (JsonElement se : root.getAsJsonArray("sections")) {
                JsonObject s = se.getAsJsonObject();
                List<String[]> qs = new ArrayList<>();
                List<List<String>> as = new ArrayList<>();
                for (JsonElement qe : s.getAsJsonArray("questions")) {
                    JsonObject q = qe.getAsJsonObject();
                    qs.add(new String[] {q.get("q").getAsString()});
                    as.add(strings(q, "a"));
                }
                faq.add(new FaqSection(s.get("name").getAsString(), qs, as));
            }
        } catch (Exception err) {
            Failures.skipped("WikiPages.faq", err);
        }
        return Collections.unmodifiableList(faq);
    }

    /** A server tip; {@code lastSeen} ("Dec 2026") for an older wording the server no longer sends, null for a current one. */
    public record Tip(String text, String lastSeen) {}

    /** The tips of one topic (assets/drtcompanion/wiki/tips.json): current ones first, then the older wordings. */
    public record TipSection(String name, List<Tip> tips) {}

    private static List<TipSection> tips;

    /** The server's ">> TIP" chat messages by topic, collected from recorded chat logs since December 2025. */
    public static synchronized List<TipSection> tips() {
        if (tips != null) return Collections.unmodifiableList(tips);
        tips = new ArrayList<>();
        JsonObject root = BundledJson.object("/assets/drtcompanion/wiki/tips.json");
        if (root == null) return Collections.unmodifiableList(tips);
        try {
            for (JsonElement se : root.getAsJsonArray("sections")) {
                JsonObject s = se.getAsJsonObject();
                List<Tip> ts = new ArrayList<>();
                for (JsonElement te : s.getAsJsonArray("tips")) {
                    JsonObject t = te.getAsJsonObject();
                    ts.add(new Tip(
                            t.get("text").getAsString(),
                            t.has("lastSeen") ? t.get("lastSeen").getAsString() : null));
                }
                tips.add(new TipSection(s.get("name").getAsString(), List.copyOf(ts)));
            }
        } catch (Exception err) {
            Failures.skipped("WikiPages.tips", err);
        }
        return Collections.unmodifiableList(tips);
    }

    private static List<String> strings(JsonObject o, String k) {
        List<String> out = new ArrayList<>();
        if (o.has(k) && o.get(k).isJsonArray()) for (JsonElement e : o.getAsJsonArray(k)) out.add(e.getAsString());
        return out;
    }

    private WikiPages() {}
}
