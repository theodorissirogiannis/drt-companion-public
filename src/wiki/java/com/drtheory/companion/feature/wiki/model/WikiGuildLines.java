package com.drtheory.companion.feature.wiki.model;

import static com.drtheory.companion.feature.wiki.model.WikiText.tc;

import com.drtheory.companion.core.domain.stats.GuildPerks;
import com.drtheory.companion.feature.wiki.WikiGuild;
import com.drtheory.companion.platform.wiki.WikiEnv;
import java.util.ArrayList;
import java.util.List;

/**
 * The right-hand lines of the Guild tab, worded like the webapp's Guild Village page. The overview gives the recommended
 * upgrade path (the grid beside it is drawn by the screen from {@link WikiGuild}); the structures page gives the catalogue of
 * the chosen type: each structure with its text, one block per tier (cost, storage needed, build time, limit, Rations,
 * collector) and its perks.
 */
public final class WikiGuildLines {

    private static final String SMALL = "      ";

    private final WikiState st;
    private final WikiEnv env;
    private final int pw;

    /** @param pw the window's width */
    public WikiGuildLines(WikiState st, WikiEnv env, int pw) {
        this.st = st;
        this.env = env;
        this.pw = pw;
    }

    public void lines(List<WikiLine> out) {
        if (WikiGuild.tiers().isEmpty()) {
            out.add(WikiLine.text("§7The guild data is missing from this jar."));
            return;
        }
        if (st.guildPage().equals(WikiState.STRUCTURES)) structureLines(out);
        else pathLines(out);
    }

    /** One row of the upgrade path as the webapp lists it: a tag (NEW or UPGRADE), the building, its count and the tier. */
    public record PathRow(int n, boolean first, String tag, String name, int count, int tier) {}

    /** The rows of a tier's path: "Storage" left out, a row that both builds and upgrades split in NEW (the new copies) and UPGRADE (all of them). */
    public static List<PathRow> pathRows(WikiGuild.Tier t) {
        List<PathRow> rows = new ArrayList<>();
        int n = 0;
        for (WikiGuild.Step s : t.path()) {
            if (s.name().equals("Storage")) continue;
            if (s.count() > 0) n++;
            if (s.action().equals("build_upgrade")) {
                rows.add(new PathRow(n, true, "NEW", s.name(), s.newCount(), s.tier()));
                rows.add(new PathRow(n, false, "UPGRADE", s.name(), s.count(), s.tier()));
            } else {
                boolean up = s.action().equals("upgrade");
                rows.add(new PathRow(n, true, up ? "UPGRADE" : "NEW", s.name(), s.count(), s.tier()));
            }
        }
        return rows;
    }

    private void pathLines(List<WikiLine> out) {
        WikiGuild.Tier t = WikiGuild.tier(st.guildTier());
        out.add(WikiLine.head("RECOMMENDED UPGRADE PATH"));
        out.add(WikiLine.text("§7SUGGESTED BUILD ORDER — TIER " + st.guildTier()));
        if (t == null || pathRows(t).isEmpty()) {
            out.add(WikiLine.text("§7No data available."));
            return;
        }
        for (PathRow r : pathRows(t)) out.add(WikiLine.text(pathText(r)));
    }

    /** "1 NEW Clay Yard ×2 T1": the number, the tag in its colour (green new, gold upgrade), the name, the count when above one, and the tier tag. */
    public static String pathText(PathRow r) {
        String num = r.first() && r.count() > 0 ? "§b" + r.n() : "§8·";
        String tag = (r.tag().equals("NEW") ? "§a" : "§6") + r.tag();
        String count = r.count() > 1 ? " §7×" + r.count() : "";
        String name = (r.count() == 0 ? "§8" : "§f") + r.name();
        return num + " " + tag + " " + name + count + " " + WikiText.tierTag(r.tier());
    }

    private void structureLines(List<WikiLine> out) {
        List<WikiGuild.Structure> all = WikiGuild.structures();
        String type = WikiGuild.TYPES.get(st.guildType());
        List<WikiGuild.Structure> group = new ArrayList<>();
        for (WikiGuild.Structure s : all) if (s.type().equals(type)) group.add(s);
        out.add(WikiLine.head("STRUCTURES"));
        out.add(WikiLine.text("§7ALL GUILD VILLAGE STRUCTURES — " + all.size() + " TOTAL"));
        out.add(WikiLine.gap());
        out.add(WikiLine.head(type.toUpperCase(java.util.Locale.ROOT) + " §8— " + group.size()));
        int maxW = (int) ((pw - 8 - 6 - 6 - 10) / env.textScale());
        for (WikiGuild.Structure s : group) {
            out.add(WikiLine.gap());
            String name = "§b§l" + s.name() + (s.dimensions().isEmpty() ? "" : " §r§7(" + s.dimensions() + ")");
            String sub = s.levelSynced() ? "§e⟳ LEVELS WITH VILLAGE" : null;
            out.add(new WikiLine(WikiLine.ITEM, name, sub == null ? " " : sub, null, null, null));
            if (s.levelSynced())
                small(
                        out,
                        "§7This build has no upgrades of its own: it scales up as your guild village (HQ) tier rises.",
                        maxW);
            if (!s.description().isEmpty()) small(out, "§7" + s.description(), maxW);
            if (!s.functionality().isEmpty()) small(out, "§f" + s.functionality(), maxW);
            for (WikiGuild.Level l : s.levels()) level(out, s, l, maxW);
            perks(out, s, maxW);
        }
        if (group.isEmpty()) out.add(WikiLine.text("§7No structures of this type."));
    }

    private void level(List<WikiLine> out, WikiGuild.Structure s, WikiGuild.Level l, int maxW) {
        String badge = tc(Math.max(1, Math.min(5, l.level()))) + (s.hqBasis() ? "HQ T" : "T") + l.level();
        List<String> facts = new ArrayList<>();
        String time = WikiGuild.buildTime(l.buildSeconds());
        if (time != null) facts.add("§7Build §f" + time);
        String limit = WikiGuild.buildLimit(l.maxBuilds());
        if (limit != null) facts.add("§7Limit §f" + limit);
        // Rations need the Bakery (HQ T4): they apply to a row at or above that tier.
        WikiGuild.Config cfg = WikiGuild.data().config();
        if (l.level() >= cfg.unlockHqTier()) {
            WikiGuild.Ration r = WikiGuild.ration(l.buildSeconds(), cfg);
            if (r != null)
                facts.add(
                        "§7Rations §f" + WikiGuild.num(r.rations()) + " §8· §f" + WikiGuild.num(r.bread()) + " bread");
        }
        if (l.collector() != null) facts.add("§7Collector §f×" + WikiGuild.multiplier(l.collector()));
        small(out, badge + (facts.isEmpty() ? "" : " §8· " + String.join(" §8· ", facts)), maxW);
        if (!l.costs().isEmpty()) {
            List<String> cs = new ArrayList<>();
            for (WikiGuild.Cost c : l.costs()) cs.add("§f" + WikiGuild.num(c.amount()) + " §7" + c.material());
            small(out, "§7  Cost " + String.join("§8, ", cs), maxW);
        }
        if (!l.requires().isEmpty()) {
            List<String> rs = new ArrayList<>();
            for (WikiGuild.Require q : l.requires()) rs.add("§f" + q.count() + "× " + q.name() + " T" + q.level());
            small(out, "§7  Storage req " + String.join("§8, ", rs), maxW);
        }
        if (l.effect() != null && !l.effect().isEmpty()) small(out, "§7  " + l.effect(), maxW);
    }

    private void perks(List<WikiLine> out, WikiGuild.Structure s, int maxW) {
        if (s.perks().isEmpty()) return;
        small(out, "§7§lPERKS", maxW);
        int lastLevel = -1;
        for (GuildPerks.Perk p : s.perks()) {
            if (p.level() != lastLevel) {
                lastLevel = p.level();
                small(out, tc(Math.max(1, Math.min(5, p.level()))) + "TIER " + p.level(), maxW);
            }
            String value = p.value().isEmpty() ? "—" : p.value();
            String cost = p.cost() > 0 ? "§a" + WikiGuild.num(p.cost()) + " gems" : "—";
            small(out, "§f  " + p.name() + " §8· §f" + value + " §8· " + cost, maxW);
        }
    }

    /** Wrapped small print (the right pane draws a line that starts with six spaces at the small scale, in white). */
    private void small(List<WikiLine> out, String text, int maxW) {
        for (String row : env.wrap(text, Math.max(40, maxW - env.width(SMALL)))) out.add(WikiLine.text(SMALL + row));
    }
}
