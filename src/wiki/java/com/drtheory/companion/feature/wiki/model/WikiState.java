package com.drtheory.companion.feature.wiki.model;

import static com.drtheory.companion.feature.wiki.model.WikiText.has;

import com.drtheory.companion.core.domain.world.WikiRanges;
import com.drtheory.companion.core.domain.world.WorldCatalog;
import com.drtheory.companion.feature.wiki.DungeonWikiText;
import com.drtheory.companion.feature.wiki.EliteFilter;
import com.drtheory.companion.feature.wiki.WikiDungeons;
import com.drtheory.companion.feature.wiki.WikiGuild;
import com.drtheory.companion.feature.wiki.WikiPages;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * What the wiki window is showing: the view (tab), the selected entry of each list, the Named elites filters, the search
 * text and the list on the left that follows them. The views, selections and filters are kept while the window is closed;
 * the search text starts empty with each window ({@link #newWindow()}).
 */
public final class WikiState {

    /** The view tabs: id and label. */
    public record View(String id, String label) {}

    public static final List<View> VIEWS = List.of(
            new View("regions", "Regions"),
            new View("tablets", "Tablets"),
            new View("elites", "Named elites"),
            new View("dungeons", "Dungeons"),
            new View("guild", "Guild"),
            new View("ranges", "Item Ranges"),
            new View("trinkets", "Trinkets"),
            new View("orbs", "Orbs & Affixes"),
            new View("gather", "Food, Ores & Fish"),
            new View("scrolls", "Treasure scrolls"),
            new View("artifacts", "Ability artifacts"),
            new View("tips", "Tips"),
            new View("faq", "FAQ"));

    /** The first entry of the Tips list. */
    public static final String ALL_TOPICS = "All topics";

    /** The list entry after the dungeons: how modifiers work and the tables. */
    public static final String MODIFIERS = "Modifiers";

    /** The Guild tab's pages, named like the webapp's buttons. */
    public static final String OVERVIEW = "overview", STRUCTURES = "structures";

    /** The three filter drop-downs of the Named elites page, with what each shows and offers. */
    public record EliteBar(
            String[] names, List<List<String>> options, int[] chosen, List<String> weapons, List<String> armors) {}

    private String view = "regions";
    private int selRegion = 0, selTablet = 0, selFaq = 0, selTips = 0, selDungeon = 0;
    /** Named elites filters: tier (0 = all), weapon / armour type (null = all). */
    private int eliteTier = 0;

    private String eliteWeapon = null, eliteArmor = null;
    /** The Guild tab: its page (overview / structures), the tier of the overview (1-5) and the structure type (index into {@link WikiGuild#TYPES}). */
    private String guildPage = OVERVIEW;

    private int guildTier = 1, guildType = 0;
    /** The Item Ranges tab: the item kind (a {@link WikiRanges.Kind} id), the tier (1-5) and the rarity (an index into {@link WikiRanges#RARITIES}). */
    private String rangeKind = "SWORD";

    private int rangeTier = 1, rangeRarity = 0;
    private String query = "";
    private List<Object> left = new ArrayList<>();

    /** A new window opened: the search text starts empty (the view, selections and filters stay). */
    public void newWindow() {
        query = "";
    }

    public String view() {
        return view;
    }

    public void setView(String id) {
        view = id;
    }

    /** The search text as typed. */
    public String query() {
        return query;
    }

    public void setQuery(String s) {
        query = s;
    }

    /** The search text as the filters read it: trimmed, lower case. */
    public String q() {
        return query.trim().toLowerCase(Locale.ROOT);
    }

    /** The entries on the left (regions, tablets, tip topics, FAQ sections or dungeons), empty for the other views. */
    public List<Object> left() {
        return left;
    }

    public boolean hasList() {
        return view.equals("regions")
                || view.equals("tablets")
                || view.equals("faq")
                || view.equals("tips")
                || view.equals("dungeons");
    }

    /** The selected entry's index in the list of the current view. */
    public int selected() {
        return view.equals("regions")
                ? selRegion
                : view.equals("faq")
                        ? selFaq
                        : view.equals("tips") ? selTips : view.equals("dungeons") ? selDungeon : selTablet;
    }

    public void select(int i) {
        if (view.equals("regions")) selRegion = i;
        else if (view.equals("faq")) selFaq = i;
        else if (view.equals("tips")) selTips = i;
        else if (view.equals("dungeons")) selDungeon = i;
        else selTablet = i;
    }

    public String guildPage() {
        return guildPage;
    }

    public void setGuildPage(String page) {
        guildPage = page.equals(STRUCTURES) ? STRUCTURES : OVERVIEW;
    }

    /** The tier the Guild overview shows, 1 to 5. */
    public int guildTier() {
        return guildTier;
    }

    public void setGuildTier(int t) {
        guildTier = Math.max(1, Math.min(5, t));
    }

    /** The structure type the Guild structures page shows, an index into {@link WikiGuild#TYPES}. */
    public int guildType() {
        return guildType;
    }

    public void setGuildType(int i) {
        guildType = Math.max(0, Math.min(WikiGuild.TYPES.size() - 1, i));
    }

    public String rangeKind() {
        return rangeKind;
    }

    public void setRangeKind(String id) {
        rangeKind = id;
    }

    /** The tier the Item Ranges tab shows, 1 to 5. */
    public int rangeTier() {
        return rangeTier;
    }

    public void setRangeTier(int t) {
        rangeTier = Math.max(1, Math.min(5, t));
    }

    /** The rarity the Item Ranges tab shows, an index into {@link WikiRanges#RARITIES}. */
    public int rangeRarity() {
        return rangeRarity;
    }

    public void setRangeRarity(int i) {
        rangeRarity = Math.max(0, Math.min(WikiRanges.RARITIES.size() - 1, i));
    }

    public int eliteTier() {
        return eliteTier;
    }

    public String eliteWeapon() {
        return eliteWeapon;
    }

    public String eliteArmor() {
        return eliteArmor;
    }

    /** Whether the search matches any text of an entry. */
    public boolean matches(String... texts) {
        String q = q();
        if (q.isEmpty()) return true;
        for (String t : texts) if (has(t, q)) return true;
        return false;
    }

    /** Questions of a section matching the search (by question or any answer). */
    public int faqMatches(WikiPages.FaqSection s) {
        int n = 0;
        for (int i = 0; i < s.questions().size(); i++)
            if (matches(s.questions().get(i)[0], String.join(" ", s.answers().get(i)))) n++;
        return n;
    }

    /** Questions matching the search over all sections. */
    public int faqMatchesAll() {
        int n = 0;
        for (WikiPages.FaqSection fs : WikiPages.faq()) n += faqMatches(fs);
        return n;
    }

    /** Tips of a topic matching the search. */
    public int tipMatches(WikiPages.TipSection s) {
        int n = 0;
        for (WikiPages.Tip t : s.tips()) if (matches(t.text())) n++;
        return n;
    }

    /** Tips matching the search over all topics. */
    public int tipMatchesAll() {
        int n = 0;
        for (WikiPages.TipSection s : WikiPages.tips()) n += tipMatches(s);
        return n;
    }

    public void rebuildLeft() {
        left = new ArrayList<>();
        String q = q();
        if (view.equals("regions")) {
            List<WorldCatalog.Region> byTier = new ArrayList<>(WorldCatalog.regions());
            byTier.sort(
                    (a, b) -> Integer.compare(a.place().tier(), b.place().tier())); // T1 first, stable within a tier
            for (WorldCatalog.Region r : byTier) if (q.isEmpty() || regionMatches(r, q)) left.add(r);
            selRegion = Math.min(selRegion, Math.max(0, left.size() - 1));
        } else if (view.equals("tablets")) {
            for (WorldCatalog.Tablet t : WorldCatalog.tablets()) {
                if (q.isEmpty()
                        || has(t.name(), q)
                        || String.join(" ", t.reward()).toLowerCase(Locale.ROOT).contains(q)) left.add(t);
            }
            selTablet = Math.min(selTablet, Math.max(0, left.size() - 1));
        } else if (view.equals("dungeons")) {
            // The five dungeons, then the Modifiers entry; the search keeps what mentions it.
            for (WikiDungeons.Dungeon d : WikiDungeons.dungeons()) if (DungeonWikiText.matches(d, q)) left.add(d);
            if (q.isEmpty()
                    || "modifiers".contains(q)
                    || WikiDungeons.modifiers().common().stream().anyMatch(m -> DungeonWikiText.matches(m, q))
                    || WikiDungeons.modifiers().t5().stream().anyMatch(m -> DungeonWikiText.matches(m, q)))
                left.add(MODIFIERS);
            selDungeon = Math.min(selDungeon, Math.max(0, left.size() - 1));
        } else if (view.equals("faq")) {
            // "All sections" first, then each section; counts follow the search.
            left.add("All sections");
            for (WikiPages.FaqSection s : WikiPages.faq()) left.add(s);
            selFaq = Math.min(selFaq, left.size() - 1);
        } else if (view.equals("tips")) {
            // "All topics" first, then each topic; counts follow the search.
            left.add(ALL_TOPICS);
            for (WikiPages.TipSection s : WikiPages.tips()) left.add(s);
            selTips = Math.min(selTips, left.size() - 1);
        }
    }

    static boolean regionMatches(WorldCatalog.Region r, String q) {
        if (has(r.place().name(), q)) return true;
        if (r.stronghold() != null
                && (has(r.stronghold().place().name(), q)
                        || r.stronghold().tablets().stream().anyMatch(t -> has(t, q)))) return true;
        for (WorldCatalog.Outpost o : r.outposts())
            if (has(o.place().name(), q) || o.tablets().stream().anyMatch(t -> has(t, q))) return true;
        for (WorldCatalog.Subregion s : r.subregions()) if (has(s.place().name(), q)) return true;
        for (WorldCatalog.Elite e : WorldCatalog.elites())
            if (r.place().name().equals(e.region()) && has(e.name(), q)) return true;
        return false;
    }

    static List<String> eliteItemIds(WorldCatalog.Elite e) {
        List<String> ids = new ArrayList<>();
        for (WorldCatalog.EliteItem it : e.items()) ids.add(it.id());
        return ids;
    }

    private static List<String> allEliteItemIds() {
        List<String> ids = new ArrayList<>();
        for (WorldCatalog.Elite e : WorldCatalog.elites()) ids.addAll(eliteItemIds(e));
        return ids;
    }

    /** The drop-downs of the Named elites page; a weapon / armour filter whose type no elite has any more is cleared. */
    public EliteBar eliteBar() {
        List<String> ids = allEliteItemIds();
        List<String> weapons = EliteFilter.present(EliteFilter.WEAPONS, ids, true),
                armors = EliteFilter.present(EliteFilter.ARMOR, ids, false);
        if (eliteWeapon != null && !weapons.contains(eliteWeapon)) eliteWeapon = null;
        if (eliteArmor != null && !armors.contains(eliteArmor)) eliteArmor = null;
        String[] names = {"Tier", "Weapon", "Armor"};
        List<List<String>> options =
                List.of(EliteFilter.tierOptions(), EliteFilter.typeOptions(weapons), EliteFilter.typeOptions(armors));
        int[] chosen = {
            eliteTier, EliteFilter.typeIndex(weapons, eliteWeapon), EliteFilter.typeIndex(armors, eliteArmor)
        };
        return new EliteBar(names, options, chosen, weapons, armors);
    }

    /** Picks entry {@code pick} of drop-down {@code d} (0 tier, 1 weapon, 2 armour). */
    public void pickElite(EliteBar bar, int d, int pick) {
        switch (d) {
            case 0 -> eliteTier = EliteFilter.tierAt(pick);
            case 1 -> eliteWeapon = EliteFilter.typeAt(bar.weapons(), pick);
            default -> eliteArmor = EliteFilter.typeAt(bar.armors(), pick);
        }
    }
}
