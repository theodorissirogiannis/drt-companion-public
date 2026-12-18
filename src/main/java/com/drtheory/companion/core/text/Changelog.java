package com.drtheory.companion.core.text;

import com.drtheory.companion.core.io.BundledJson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;

/**
 * The player-facing release notes in {@code assets/drtcompanion/changelog.json}, newest version first: per version a one-line summary or
 * sections ({@code Improved}, {@code Fixed}, {@code Added}) of short items. The menu's Changelog tab shows {@link #lines}.
 */
public final class Changelog {

    private Changelog() {}

    public static final String RESOURCE = "/assets/drtcompanion/changelog.json";

    /** A headed list of items. */
    public record Section(String heading, List<String> items) {}

    /** One version: its summary line (may be empty) and its sections. */
    public record Entry(String version, String summary, List<Section> sections) {}

    /** The entries in the file's order; empty when the file is missing or unreadable. */
    public static List<Entry> load() {
        JsonObject root = BundledJson.object(RESOURCE);
        return root == null ? List.of() : parse(root);
    }

    static List<Entry> parse(JsonObject root) {
        List<Entry> out = new ArrayList<>();
        if (!root.has("entries") || !root.get("entries").isJsonArray()) return out;
        for (JsonElement e : root.getAsJsonArray("entries")) {
            if (!e.isJsonObject()) continue;
            JsonObject o = e.getAsJsonObject();
            if (!o.has("version")) continue;
            List<Section> sections = new ArrayList<>();
            if (o.has("sections") && o.get("sections").isJsonArray())
                for (JsonElement s : o.getAsJsonArray("sections")) {
                    if (!s.isJsonObject() || !s.getAsJsonObject().has("heading")) continue;
                    JsonObject so = s.getAsJsonObject();
                    List<String> items = new ArrayList<>();
                    if (so.has("items") && so.get("items").isJsonArray())
                        for (JsonElement i : so.getAsJsonArray("items")) items.add(i.getAsString());
                    sections.add(new Section(so.get("heading").getAsString(), List.copyOf(items)));
                }
            out.add(new Entry(
                    o.get("version").getAsString(),
                    o.has("summary") ? o.get("summary").getAsString() : "",
                    List.copyOf(sections)));
        }
        return out;
    }

    /**
     * The entries as display lines: {@code §l<version>} (with the summary after a colon), then per section its heading ({@code §e}) and one
     * {@code - item} line per item, a blank line between versions.
     */
    public static List<String> lines(List<Entry> entries) {
        List<String> out = new ArrayList<>();
        for (Entry e : entries) {
            if (!out.isEmpty()) out.add("");
            out.add("§l" + e.version() + (e.summary().isEmpty() ? "" : ": " + e.summary()));
            for (Section s : e.sections()) {
                out.add("§e" + s.heading());
                for (String i : s.items()) out.add("- " + i);
            }
        }
        return out;
    }
}
