package com.drtheory.companion.feature.wiki.model;

import static com.drtheory.companion.feature.wiki.model.WikiText.densityText;
import static com.drtheory.companion.feature.wiki.model.WikiText.has;
import static com.drtheory.companion.feature.wiki.model.WikiText.statRange;
import static com.drtheory.companion.feature.wiki.model.WikiText.tc;
import static com.drtheory.companion.feature.wiki.model.WikiText.tierTag;
import static com.drtheory.companion.feature.wiki.model.WikiText.where;

import com.drtheory.companion.core.domain.world.MythicGrade;
import com.drtheory.companion.core.domain.world.WikiRanges;
import com.drtheory.companion.core.domain.world.WorldCatalog;
import com.drtheory.companion.core.text.Strip;
import com.drtheory.companion.feature.wiki.DungeonWikiText;
import com.drtheory.companion.feature.wiki.EliteFilter;
import com.drtheory.companion.feature.wiki.WikiDungeons;
import com.drtheory.companion.platform.wiki.WikiEnv;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

/** The right-hand lines of the views about places: Regions, Tablets, Named elites and Dungeons. */
public final class WikiPlaceLines {

    private final WikiState st;
    private final WikiEnv env;
    private final int pw;
    private final int listW;

    /** @param pw the window's width, @param listW the list's width on the left */
    public WikiPlaceLines(WikiState st, WikiEnv env, int pw, int listW) {
        this.st = st;
        this.env = env;
        this.pw = pw;
        this.listW = listW;
    }

    public void regionLines(List<WikiLine> out) {
        List<Object> left = st.left();
        if (left.isEmpty()) {
            out.add(WikiLine.text("§7Nothing matches the search."));
            return;
        }
        WorldCatalog.Region r = (WorldCatalog.Region) left.get(st.selected());
        String q = st.q();
        String rn = r.place().name();
        out.add(new WikiLine(
                WikiLine.PLACE,
                "§l" + tc(r.place().tier()) + rn + "  " + tierTag(r.place().tier()),
                "§7Region §8· §7" + r.place().x() + ", " + r.place().z(),
                r.place()));
        String regionLevels = env.levelText(rn, null);
        if (!regionLevels.isEmpty()) out.add(WikiLine.text("§7Levels §8· §f" + regionLevels));
        out.add(WikiLine.gap());
        out.add(WikiLine.head("STRONGHOLD"));
        if (r.stronghold() == null) out.add(WikiLine.text("§8None in this region"));
        else {
            WorldCatalog.Stronghold s = r.stronghold();
            out.add(new WikiLine(
                    WikiLine.PLACE,
                    tc(s.place().tier()) + s.place().name(),
                    where(env, rn, s.place()),
                    s.place(),
                    s.tablets()));
            for (String rw : s.rewards()) out.add(WikiLine.text("  §a" + rw));
        }
        out.add(WikiLine.gap());
        out.add(WikiLine.head("OUTPOSTS (" + r.outposts().size() + ")"));
        for (WorldCatalog.Outpost o : r.outposts()) {
            boolean hit = !q.isEmpty()
                    && (has(o.place().name(), q) || o.tablets().stream().anyMatch(t -> has(t, q)));
            String sub = "§7" + rn + (o.subregion().isEmpty() ? "" : " › " + o.subregion()) + " §8· §7"
                    + env.coords(o.place());
            out.add(new WikiLine(
                    WikiLine.PLACE,
                    (hit ? "§n" : "") + tc(o.place().tier()) + o.place().name() + "  §7" + o.size(),
                    sub,
                    o.place(),
                    o.tablets()));
        }
        List<WorldCatalog.Elite> els = new ArrayList<>();
        for (WorldCatalog.Elite e : WorldCatalog.elites()) if (rn.equals(e.region())) els.add(e);
        if (!els.isEmpty()) {
            out.add(WikiLine.gap());
            out.add(WikiLine.head("NAMED ELITES"));
            for (WorldCatalog.Elite e : els) out.add(eliteLine(e));
        }
        out.add(WikiLine.gap());
        // Safe zones first, in their own mini section, then the sub-regions with mobs.
        List<WorldCatalog.Subregion> safe = new ArrayList<>(), wild = new ArrayList<>();
        for (WorldCatalog.Subregion sr : r.subregions()) (sr.safe() ? safe : wild).add(sr);
        if (!safe.isEmpty()) {
            out.add(WikiLine.head("SAFE ZONES (" + safe.size() + ")"));
            for (WorldCatalog.Subregion sr : safe) out.add(subregionLine(rn, sr, q));
            out.add(WikiLine.gap());
        }
        out.add(WikiLine.head("SUB-REGIONS (" + wild.size() + ")"));
        for (WorldCatalog.Subregion sr : wild) out.add(subregionLine(rn, sr, q));
        if (!r.areas().isEmpty()) {
            // the open land between the sub-regions: the map's region-only outlines, with their own tiers
            out.add(WikiLine.gap());
            out.add(WikiLine.head("REST OF THE REGION (" + r.areas().size() + ")"));
            for (WorldCatalog.Area a : r.areas()) out.add(areaLine(r, a));
        }
    }

    WikiLine areaLine(WorldCatalog.Region r, WorldCatalog.Area a) {
        String tiers = densityText(env, a.tiers()) + (a.samples() > 0 ? " §8(" + a.samples() + ")" : "");
        String name = r.place().name()
                + (a.alignment() == null || a.alignment().isEmpty() ? "" : " §7(" + a.alignment() + ")");
        return new WikiLine(
                WikiLine.PLACE,
                tc(env.highestTier(a.tiers())) + name,
                tiers + " §8· §7" + a.place().x() + ", " + a.place().z() + " §8(approx.)",
                a.place());
    }

    WikiLine subregionLine(String region, WorldCatalog.Subregion s, String q) {
        WikiEnv.Live mine = s.safe() ? null : env.liveDensity(s.place().name(), s.samples());
        String tiers = s.safe()
                ? "§aSafe zone"
                : densityText(env, mine != null ? mine.tiers() : s.tiers())
                        + (mine != null ? " §8(yours, " + mine.samples() + ")" : "");
        boolean hit = !q.isEmpty() && has(s.place().name(), q);
        String levels = s.safe() ? "" : env.levelText(region, s.place().name());
        return new WikiLine(
                WikiLine.PLACE,
                (hit ? "§n" : "")
                        + (s.safe() ? "§a" : tc(s.place().tier()))
                        + s.place().name(),
                tiers + (levels.isEmpty() ? "" : " §8· §f" + levels) + " §8· §7"
                        + (s.exact()
                                ? env.coords(s.place())
                                : s.place().x() + ", " + s.place().z() + " §8(approx.)"),
                s.place());
    }

    public void tabletLines(List<WikiLine> out) {
        List<Object> left = st.left();
        if (left.isEmpty()) {
            out.add(WikiLine.text("§7Nothing matches the search."));
            return;
        }
        WorldCatalog.Tablet t = (WorldCatalog.Tablet) left.get(st.selected());
        // Where it comes from decides the tiers it exists in (a T3 outpost gives T3 tablets).
        List<WikiLine> sources = new ArrayList<>();
        TreeSet<Integer> tiers = new TreeSet<>();
        for (WorldCatalog.Region r : WorldCatalog.regions()) {
            WorldCatalog.Stronghold s = r.stronghold();
            if (s != null && s.tablets().contains(t.name())) {
                sources.add(new WikiLine(
                        WikiLine.PLACE,
                        tc(s.place().tier()) + s.place().name() + " §8(stronghold)",
                        where(env, r.place().name(), s.place()),
                        s.place()));
                tiers.add(s.place().tier());
            }
            for (WorldCatalog.Outpost o : r.outposts())
                if (o.tablets().contains(t.name())) {
                    String sub = "§7" + r.place().name() + (o.subregion().isEmpty() ? "" : " › " + o.subregion())
                            + " §8· §7" + env.coords(o.place());
                    sources.add(new WikiLine(
                            WikiLine.PLACE,
                            tc(o.place().tier()) + o.place().name() + " §7" + o.size(),
                            sub,
                            o.place()));
                    tiers.add(o.place().tier());
                }
        }
        sources.sort((a, b) -> Integer.compare(a.place().tier(), b.place().tier()));
        StringBuilder tt = new StringBuilder();
        for (int tier : tiers) tt.append(tt.length() > 0 ? " " : "").append(tierTag(tier));
        out.add(WikiLine.text("§l§fFated Tablet: " + t.name() + (tt.length() > 0 ? "  §r" + tt : "")));
        out.add(WikiLine.text("§8§o" + t.flavor()));
        out.add(WikiLine.gap());
        out.add(WikiLine.head("REWARD"));
        for (String r : t.reward()) out.add(WikiLine.text("  §f" + r));
        out.add(WikiLine.text("  §7At the tablet's tier — claimed with an altar ritual of that tier"));
        out.add(WikiLine.gap());
        out.add(WikiLine.head("ODDS"));
        out.add(WikiLine.text("  §7Success chance per tablet §f" + t.chance()));
        out.add(WikiLine.text("  §7Maximum stack §f" + t.maxStack() + " §8(a full stack = one guaranteed reward)"));
        out.add(WikiLine.gap());
        out.add(WikiLine.head("WHERE IT COMES FROM"));
        if (sources.isEmpty()) out.add(WikiLine.text("§8No stronghold or outpost lists it"));
        out.addAll(sources);
    }

    public void dungeonLines(List<WikiLine> out) {
        List<Object> left = st.left();
        if (left.isEmpty()) {
            out.add(WikiLine.text("§7Nothing matches the search."));
            return;
        }
        Object sel = left.get(Math.min(st.selected(), left.size() - 1));
        List<DungeonWikiText.Block> blocks = sel instanceof WikiDungeons.Dungeon d
                ? DungeonWikiText.dungeon(d, st.q())
                : DungeonWikiText.modifiers(WikiDungeons.modifiers(), st.q());
        int maxW = (int) ((pw - listW - 8 - 6 - 6 - 10) / env.textScale());
        for (DungeonWikiText.Block b : blocks) {
            switch (b.kind()) {
                case DungeonWikiText.Block.HEAD -> out.add(WikiLine.head(b.text()));
                case DungeonWikiText.Block.TITLE -> out.add(WikiLine.text(b.text()));
                case DungeonWikiText.Block.PLACE -> out.add(new WikiLine(WikiLine.PLACE, b.text(), b.sub(), b.place()));
                case DungeonWikiText.Block.GAP -> out.add(WikiLine.gap());
                default -> {
                    // Small print: starts with six spaces (the right pane draws those scaled), the lead on the first
                    // row, its width as indent after.
                    String lead = b.lead() == null ? "" : b.lead();
                    if (!lead.startsWith("      ")) lead = "      " + lead;
                    String plain = Strip.strip(lead);
                    String pad = " ".repeat(plain.length());
                    List<String> rows = env.wrap(b.text(), Math.max(40, maxW - env.width(plain)));
                    for (int k = 0; k < rows.size(); k++) out.add(WikiLine.text((k == 0 ? lead : pad) + rows.get(k)));
                }
            }
        }
    }

    WikiLine eliteLine(WorldCatalog.Elite e) {
        String head = "§l" + tc(e.tier()) + e.name() + " §r" + tierTag(e.tier())
                + (e.level() > 0 ? " §7Lv " + e.level() : "");
        if (e.place() == null) return WikiLine.text(head);
        if (e.dungeonBoss())
            return new WikiLine(
                    WikiLine.PLACE,
                    head,
                    "§6Dungeon boss §8— §7" + e.subregion() + " §8· §7" + e.region() + " §8· §7" + env.coords(e.place())
                            + " §8(entrance)",
                    e.place());
        String where = (e.region() != null
                        ? e.region() + (e.subregion() != null ? " › " + e.subregion() : "") + " §8· §7"
                        : "")
                + env.coords(e.place())
                + (WorldCatalog.DATABASE.equals(e.source()) ? " §8· database" : "");
        return new WikiLine(WikiLine.PLACE, head, "§7" + where, e.place());
    }

    public void eliteLines(List<WikiLine> out) {
        String q = st.q();
        int tier = -1, shown = 0;
        for (WorldCatalog.Elite e : WorldCatalog.elites()) {
            if (!q.isEmpty() && !has(e.name(), q) && !has(e.region(), q) && !has(e.subregion(), q) && !itemsMatch(e, q))
                continue;
            if (!EliteFilter.matches(
                    e.tier(), WikiState.eliteItemIds(e), st.eliteTier(), st.eliteWeapon(), st.eliteArmor())) continue;
            shown++;
            if (e.tier() != tier) {
                tier = e.tier();
                if (!out.isEmpty()) out.add(WikiLine.gap());
                out.add(WikiLine.head(tier > 0 ? "TIER " + tier : "OTHER"));
            }
            out.add(eliteLine(e));
            for (WorldCatalog.EliteItem it : e.items()) itemLines(out, it);
        }
        if (shown == 0) out.add(WikiLine.text("§7No named elite matches these filters."));
    }

    static boolean itemsMatch(WorldCatalog.Elite e, String q) {
        for (WorldCatalog.EliteItem it : e.items()) {
            if (has(it.name(), q)) return true;
            for (String st : it.base()) if (has(st, q)) return true;
            for (String st : it.bonus()) if (has(st, q)) return true;
        }
        return false;
    }

    /**
     * A mythic piece: icon + name + rarity, then its normal and red mythic (Orb of Transcendence) base stats, each with the
     * rarity its spread matches ("≈ Rare +50 % → Epic" and a C─U─R─E─L scale, by DMG or HP), the bonus lines both variants share
     * and the flavour line.
     */
    void itemLines(List<WikiLine> out, WorldCatalog.EliteItem it) {
        WikiTip mythic = WikiTip.mythic(it), red = WikiTip.red(it);
        out.add(new WikiLine(WikiLine.ITEM, "§" + it.colour() + it.name(), "§c" + it.rarity(), null, null, it.id())
                .withTip(mythic));
        String kind = WikiRanges.kindOf(it.id());
        int level = it.level();
        variant(out, it.red() == null ? "" : "§7Normal", it.base(), kind, level, mythic);
        if (it.red() != null) variant(out, "§cRed mythic", it.red().base(), kind, level, red);
        List<String> bonus = new ArrayList<>();
        for (String s : it.bonus()) bonus.add("§c" + statRange(s));
        wrap(out, bonus, null);
        if (!it.flavor().isEmpty()) out.add(WikiLine.text("      §8§o" + it.flavor()));
    }

    /** One variant's header (its name, the rarity its spread matches and the scale) and its base stats. */
    private void variant(List<WikiLine> out, String name, List<String> base, String kind, int level, WikiTip tip) {
        double pos = MythicGrade.gradeOf(kind, level, base);
        if (!Double.isNaN(pos))
            out.add(WikiLine.text("      " + (name.isEmpty() ? "" : name + "  ") + "§8≈ §f" + MythicGrade.label(pos)
                            + "  " + MythicGrade.bar(pos))
                    .withTip(tip));
        else if (!name.isEmpty()) out.add(WikiLine.text("      " + name).withTip(tip));
        List<String> tokens = new ArrayList<>();
        for (String s : base) tokens.add("§7" + statRange(s));
        wrap(out, tokens, tip);
    }

    /** The tokens joined with dots, wrapped to the pane; each row shows {@code tip} (null for none) on hover. */
    private void wrap(List<WikiLine> out, List<String> tokens, WikiTip tip) {
        int width = (int) ((pw - 60) / env.textScale());
        StringBuilder row = new StringBuilder();
        for (String t : tokens) {
            String next = row.length() == 0 ? t : row + "  §8·  " + t;
            if (row.length() > 0 && env.width(next) > width) {
                out.add(WikiLine.text("      " + row).withTip(tip));
                next = t;
            }
            row = new StringBuilder(next);
        }
        if (row.length() > 0) out.add(WikiLine.text("      " + row).withTip(tip));
    }
}
