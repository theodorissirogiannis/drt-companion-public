package com.drtheory.companion.core.text;

import com.drtheory.companion.core.io.BundledJson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;

/**
 * The bundled summary of DR's patch notes in {@code assets/drtcompanion/patchnotes.json}: title, date, the page's URL and sections of
 * short items. The menu's Patch notes tab shows it; the mod never reads the web page itself.
 */
public final class PatchNotes {

    private PatchNotes() {}

    public static final String RESOURCE = "/assets/drtcompanion/patchnotes.json";

    /** The summary: {@code date} is ISO ({@code yyyy-MM-dd}), {@code source} the full patch notes' URL. */
    public record Notes(String title, String date, String source, List<Changelog.Section> sections) {}

    /** The bundled notes, or null when the file is missing or unreadable. */
    public static Notes load() {
        JsonObject root = BundledJson.object(RESOURCE);
        return root == null ? null : parse(root);
    }

    static Notes parse(JsonObject root) {
        if (!root.has("title") || !root.has("source")) return null;
        List<Changelog.Section> sections = new ArrayList<>();
        if (root.has("sections") && root.get("sections").isJsonArray())
            for (JsonElement s : root.getAsJsonArray("sections")) {
                if (!s.isJsonObject() || !s.getAsJsonObject().has("heading")) continue;
                JsonObject so = s.getAsJsonObject();
                List<String> items = new ArrayList<>();
                if (so.has("items") && so.get("items").isJsonArray())
                    for (JsonElement i : so.getAsJsonArray("items")) items.add(i.getAsString());
                sections.add(new Changelog.Section(so.get("heading").getAsString(), List.copyOf(items)));
            }
        return new Notes(
                root.get("title").getAsString(),
                root.has("date") ? root.get("date").getAsString() : "",
                root.get("source").getAsString(),
                List.copyOf(sections));
    }

    /** "Summary of DR's &lt;title&gt; patch notes (&lt;date&gt;)". */
    public static String headline(Notes n) {
        return "Summary of DR's " + n.title() + " patch notes" + (n.date().isEmpty() ? "" : " (" + n.date() + ")");
    }

    /** The sections as display lines: the heading ({@code §e}), then one {@code - item} line per item, a blank line between sections. */
    public static List<String> lines(Notes n) {
        List<String> out = new ArrayList<>();
        for (Changelog.Section s : n.sections()) {
            if (!out.isEmpty()) out.add("");
            out.add("§e" + s.heading());
            for (String i : s.items()) out.add("- " + i);
        }
        return out;
    }
}
