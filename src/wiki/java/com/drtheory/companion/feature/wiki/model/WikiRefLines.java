package com.drtheory.companion.feature.wiki.model;

import static com.drtheory.companion.feature.wiki.model.WikiText.effect;
import static com.drtheory.companion.feature.wiki.model.WikiText.rarityColoured;
import static com.drtheory.companion.feature.wiki.model.WikiText.tc;
import static com.drtheory.companion.feature.wiki.model.WikiText.tierTag;
import static com.drtheory.companion.feature.wiki.model.WikiText.wrapFull;

import com.drtheory.companion.core.domain.world.WorldCatalog;
import com.drtheory.companion.feature.wiki.WikiPages;
import com.drtheory.companion.platform.wiki.WikiEnv;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The right-hand lines of the reference views: Trinkets, Orbs and Affixes, Food / Ores / Fish, scrolls, artifacts, Tips, FAQ. */
public final class WikiRefLines {

    private final WikiState st;
    private final WikiEnv env;
    private final int pw;
    private final int listW;

    /** @param pw the window's width, @param listW the list's width on the left */
    public WikiRefLines(WikiState st, WikiEnv env, int pw, int listW) {
        this.st = st;
        this.env = env;
        this.pw = pw;
        this.listW = listW;
    }

    static String s(JsonObject o, String k) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : "";
    }

    static List<String> list(JsonObject o, String k) {
        List<String> out = new ArrayList<>();
        if (o.has(k) && o.get(k).isJsonArray()) for (JsonElement e : o.getAsJsonArray(k)) out.add(e.getAsString());
        return out;
    }

    /** An entry: icon + title + small sub line, then body text wrapped to the pane in small grey print. */
    private void entry(List<WikiLine> out, String icon, String title, String sub, List<String> body) {
        out.add(new WikiLine(WikiLine.ITEM, title, sub == null ? "" : sub, null, null, icon));
        int width = (int) ((pw - 60) / env.textScale());
        for (String b : body) for (String w : env.wrap(b, width)) out.add(WikiLine.text("      " + w));
    }

    public void trinketLines(List<WikiLine> out) {
        String kind = null;
        for (JsonObject t : WorldCatalog.section("trinkets")) {
            List<String> eff = list(t, "effects");
            if (!st.matches(s(t, "name"), s(t, "kind"), s(t, "rarity"), String.join(" ", eff))) continue;
            if (!s(t, "kind").equals(kind)) {
                kind = s(t, "kind");
                if (!out.isEmpty()) out.add(WikiLine.gap());
                out.add(WikiLine.head(kind.toUpperCase(Locale.ROOT) + "S"));
            }
            StringBuilder sub = new StringBuilder(rarityColoured(s(t, "rarity")));
            for (String e : eff) sub.append(sub.length() > 0 ? "  §8·  " : "").append(effect(e));
            List<String> body = new ArrayList<>();
            String line = sub.toString();
            if (env.width(line) * env.textScale() > pw - 60) {
                body.add(line);
                line = rarityColoured(s(t, "rarity"));
            }
            entry(out, "minecraft:amethyst_shard", (kind.equals("Relic") ? "§6" : "§9") + s(t, "name"), line, body);
        }
        if (out.isEmpty()) out.add(WikiLine.text("§7Nothing matches the search."));
    }

    public void orbLines(List<WikiLine> out) {
        boolean scrolls = false;
        out.add(WikiLine.head("ORBS"));
        for (JsonObject o : WorldCatalog.section("orbs")) {
            List<String> lines = list(o, "lines");
            List<String> variants = list(o, "variants");
            if (!st.matches(s(o, "name"), String.join(" ", lines), String.join(" ", variants))) continue;
            if (!scrolls && s(o, "name").startsWith("Scroll:")) {
                scrolls = true;
                out.add(WikiLine.gap());
                out.add(WikiLine.head("ENCHANT SCROLLS"));
            }
            List<String> body = new ArrayList<>();
            for (String l : lines) body.add((l.startsWith("+") ? "§a" : l.contains("DESTROYED") ? "§c" : "§7") + l);
            String sub = variants.isEmpty() ? "§8Any tier" : "§8" + String.join(" · ", variants);
            entry(out, s(o, "id"), "§e" + s(o, "name"), sub, body);
        }
        out.add(WikiLine.gap());
        out.add(WikiLine.head("AFFIXES"));
        for (JsonObject o : WorldCatalog.section("affixes")) {
            List<String> lines = list(o, "lines");
            if (!st.matches(s(o, "name"), String.join(" ", lines))) continue;
            entry(
                    out,
                    "minecraft:name_tag",
                    "§e" + s(o, "name"),
                    "§8Affix · any tier",
                    lines.stream().map(l -> "§7" + l).toList());
        }
    }

    public void gatherLines(List<WikiLine> out) {
        out.add(WikiLine.head("ORES"));
        for (JsonObject o : WorldCatalog.section("ores")) {
            if (!st.matches(s(o, "name"), s(o, "kind"), s(o, "desc"))) continue;
            int tier = o.get("tier").getAsInt();
            entry(
                    out,
                    s(o, "id"),
                    tc(tier) + s(o, "name") + "  " + tierTag(tier) + " §7" + s(o, "kind"),
                    "§8§o" + s(o, "desc"),
                    List.of());
        }
        out.add(WikiLine.gap());
        out.add(WikiLine.head("FISH"));
        for (JsonObject f : WorldCatalog.section("fish")) {
            StringBuilder all = new StringBuilder();
            List<String> body = new ArrayList<>();
            for (JsonElement ve : f.getAsJsonArray("variants")) {
                JsonObject v = ve.getAsJsonObject();
                List<String> l = list(v, "lines");
                all.append(' ').append(String.join(" ", l));
                String dur = l.stream()
                        .filter(x -> x.startsWith("Duration:"))
                        .map(x -> x.substring(9).trim())
                        .findFirst()
                        .orElse("");
                body.add("§f" + (s(v, "variant").equals("Plain") ? s(f, "name") : s(f, "name") + " " + s(v, "variant"))
                        + "§7: §a"
                        + String.join(
                                "§7, §a",
                                l.stream()
                                        .filter(x -> !x.startsWith("Duration:"))
                                        .toList()) + (dur.isEmpty() ? "" : " §7for " + dur));
            }
            if (!st.matches(s(f, "name"), s(f, "desc"), all.toString())) continue;
            int tier = f.get("tier").getAsInt();
            entry(out, s(f, "id"), tc(tier) + s(f, "name") + "  " + tierTag(tier), "§8§o" + s(f, "desc"), body);
        }
        out.add(WikiLine.gap());
        out.add(WikiLine.head("FOOD & POTIONS"));
        for (JsonObject f : WorldCatalog.section("foods")) {
            List<String> lines = list(f, "lines");
            if (!st.matches(s(f, "name"), String.join(" ", lines))) continue;
            String dur = lines.stream()
                    .filter(l -> l.startsWith("Duration:"))
                    .findFirst()
                    .orElse("");
            List<String> eff =
                    lines.stream().filter(l -> !l.startsWith("Duration:")).toList();
            entry(
                    out,
                    s(f, "id"),
                    "§e" + s(f, "name"),
                    "§a" + String.join("  §8·  §a", eff) + (dur.isEmpty() ? "" : "  §8·  §7" + dur),
                    List.of());
        }
    }

    public void scrollLines(List<WikiLine> out) {
        out.add(WikiLine.text("§7Objectives a Treasure Scroll can roll; the count varies per scroll (range seen)."));
        String cat = null;
        for (JsonObject t : WorldCatalog.section("treasure")) {
            if (!st.matches(s(t, "objective"), s(t, "category"))) continue;
            if (!s(t, "category").equals(cat)) {
                cat = s(t, "category");
                out.add(WikiLine.gap());
                out.add(WikiLine.head(cat.toUpperCase(Locale.ROOT)));
            }
            String obj = s(t, "objective");
            if (t.has("min") && !t.get("min").isJsonNull()) {
                int lo = t.get("min").getAsInt(), hi = t.get("max").getAsInt();
                obj = obj.replaceFirst("N", "§f" + (lo == hi ? String.valueOf(lo) : lo + "–" + hi) + "§7");
            }
            out.add(WikiLine.text("  §6❖ §7" + obj));
        }
    }

    public void artifactLines(List<WikiLine> out) {
        out.add(WikiLine.text(
                "§7Ability artifacts — what each does; damage scales with the artifact's tier and level."));
        out.add(WikiLine.gap());
        for (JsonObject a : WorldCatalog.section("artifacts")) {
            if (!st.matches(s(a, "name"), s(a, "description"))) continue;
            JsonObject stats = a.getAsJsonObject("stats");
            String sub = "§b" + s(stats, "Cost") + " §8· §7cooldown §f" + s(stats, "Cooldown") + " §8· §7range §f"
                    + s(stats, "Range") + " §8· §7damage §f" + s(stats, "Damage Multiplier") + " §8· §7targets §f"
                    + s(stats, "Max Targets");
            entry(out, "minecraft:nether_star", "§e" + s(a, "name"), sub, List.of("§7" + s(a, "description")));
        }
    }

    public void faqLines(List<WikiLine> out) {
        List<Object> left = st.left();
        Object sel = left.isEmpty() ? null : left.get(st.selected());
        int width = (int) ((pw - listW - 40) / env.textScale());
        int shown = 0;
        for (WikiPages.FaqSection s : WikiPages.faq()) {
            if (sel instanceof WikiPages.FaqSection one && one != s) continue;
            boolean head = false;
            for (int i = 0; i < s.questions().size(); i++) {
                String q = s.questions().get(i)[0];
                List<String> a = s.answers().get(i);
                if (!st.matches(q, String.join(" ", a))) continue;
                if (!head) {
                    if (!out.isEmpty()) out.add(WikiLine.gap());
                    out.add(WikiLine.head(s.name().toUpperCase(Locale.ROOT)));
                    head = true;
                }
                List<String> ql = wrapFull(env, q, pw - listW - 40);
                for (int k = 0; k < ql.size(); k++)
                    out.add(WikiLine.text((k == 0 ? "§b§lQ §r§f§l" : "   §f§l") + ql.get(k)));
                for (String ans : a) {
                    List<String> wrapped = env.wrap(ans, width - 12);
                    for (int k = 0; k < wrapped.size(); k++)
                        out.add(WikiLine.text("      " + (k == 0 ? "§3• §7" : "  §7") + wrapped.get(k)));
                }
                out.add(WikiLine.gap());
                shown++;
            }
        }
        if (shown == 0) out.add(WikiLine.text("§7Nothing matches the search."));
    }

    /** The tips of the selected topic (or all): the current ones, then the older wordings. */
    public void tipLines(List<WikiLine> out) {
        List<Object> left = st.left();
        Object sel = left.isEmpty() ? null : left.get(st.selected());
        // Tip lines are drawn in the full-size font, so they wrap at the panel's full width.
        int width = pw - listW - 40;
        int shown = 0;
        for (WikiPages.TipSection s : WikiPages.tips()) {
            if (sel instanceof WikiPages.TipSection one && one != s) continue;
            boolean head = false, older = false;
            for (WikiPages.Tip t : s.tips()) {
                if (!st.matches(t.text())) continue;
                if (!head) {
                    if (!out.isEmpty()) out.add(WikiLine.gap());
                    out.add(WikiLine.head(s.name().toUpperCase(Locale.ROOT)));
                    head = true;
                }
                if (t.lastSeen() != null && !older) {
                    out.add(WikiLine.gap());
                    out.add(WikiLine.text("§6§lOlder tips the server no longer sends"));
                    older = true;
                }
                List<String> wrapped = env.wrap(t.text(), width - 12);
                for (int k = 0; k < wrapped.size(); k++)
                    out.add(WikiLine.text((k == 0 ? "§e• §f" : "  §f") + wrapped.get(k)));
                shown++;
            }
        }
        if (shown == 0) out.add(WikiLine.text("§7Nothing matches the search."));
    }
}
