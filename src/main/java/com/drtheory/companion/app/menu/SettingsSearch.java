package com.drtheory.companion.app.menu;

import com.drtheory.companion.app.menu.SettingsTable.Category;
import com.drtheory.companion.app.menu.SettingsTable.Row;
import com.drtheory.companion.core.io.Lang;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The Settings search: the rows of every tab whose label or description holds the query (case-insensitive), under a heading per tab.
 * An empty query is no search (the normal paged view). Data rows (debug sessions, wipes, notes, group headings) are never hits. Pure.
 */
final class SettingsSearch {

    /** The result: the rows to list (tab headings included) and the tab each hit belongs to. */
    record Result(List<Row> rows, Map<Row, Category> tabOf) {}

    private SettingsSearch() {}

    /** Whether the query is a search at all (not empty or blank). */
    static boolean active(String query) {
        return query != null && !query.isBlank();
    }

    /** Whether a row is something a search can find: it has a label and is a setting, not a group heading or a data row. */
    static boolean searchable(Row r) {
        return switch (r.kind()) {
            case 0, 6, 7, 13, 15, 16, SettingsTable.ISSUE -> false;
            default -> r.label() != null && !r.label().isBlank();
        };
    }

    /** Whether the row's label or description holds the query. */
    static boolean matches(Row r, String query) {
        String q = query.trim().toLowerCase(Locale.ROOT);
        if (r.label() != null && r.label().toLowerCase(Locale.ROOT).contains(q)) return true;
        return r.desc() != null && r.desc().toLowerCase(Locale.ROOT).contains(q);
    }

    static Result search(List<Category> categories, String query) {
        List<Row> rows = new ArrayList<>();
        Map<Row, Category> tabOf = new IdentityHashMap<>();
        if (!active(query)) return new Result(rows, tabOf);
        for (Category c : categories) {
            List<Row> hits = new ArrayList<>();
            for (Row r : c.rows()) if (searchable(r) && matches(r, query)) hits.add(r);
            if (hits.isEmpty()) continue;
            rows.add(new Row(7, "search." + c.id(), "§l" + c.title(), null, null));
            for (Row h : hits) {
                rows.add(h);
                tabOf.put(h, c);
            }
        }
        if (rows.isEmpty())
            rows.add(new Row(7, "search.none", Lang.get("drtcompanion.menu.search.none", query.trim()), null, null));
        return new Result(rows, tabOf);
    }
}
