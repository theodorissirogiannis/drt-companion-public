package com.drtheory.companion.platform.item;

import com.drtheory.companion.core.io.Json;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/**
 * Best-effort locator for the DR fields we already know exist (dupe, origin, modifiers, enchant,
 * level, rarity, augmentations, mythic) — WITHOUT assuming where they live. The whole tag is walked
 * and any key whose name (case-insensitive, namespace prefix like "dungeonrealms:" stripped) is a
 * known field is reported with its full path, so the first capture tells us the real layout.
 */
public final class DrHints {

    /** Field names we look for. Extra spellings are guesses that cost nothing to check. */
    private static final Set<String> TARGETS = new HashSet<>(Arrays.asList(
            "dupe",
            "origin",
            "modifiers",
            "modifier",
            "enchant",
            "level",
            "rarity",
            "augmentations",
            "augmentation",
            "augments",
            "augment",
            "mythic",
            "tier",
            "type",
            "itemtype",
            "item_type",
            "itemid",
            "id",
            "uuid",
            "soulbound",
            "untradeable"));

    /** Paths under these vanilla keys are never DR hints (e.g. ench[].id, AttributeModifiers[].UUID). */
    private static final Set<String> VANILLA_ROOTS = new HashSet<>(Arrays.asList(
            "ench", "attributemodifiers", "display", "hideflags", "unbreakable", "skullowner", "blockentitytag"));

    public static final class Hit {
        public final String field, path, type, value;

        Hit(String field, String path, String type, String value) {
            this.field = field;
            this.path = path;
            this.type = type;
            this.value = value;
        }
    }

    public static List<Hit> find(CompoundTag root) {
        List<Hit> out = new ArrayList<>();
        if (root != null) walk(root, "", 0, out);
        return out;
    }

    private static void walk(Tag tag, String path, int depth, List<Hit> out) {
        if (depth > 12) return;
        if (tag instanceof CompoundTag) {
            CompoundTag c = (CompoundTag) tag;
            for (String k : c.keySet()) {
                String norm = normalise(k);
                if (depth == 0 && VANILLA_ROOTS.contains(norm)) continue;
                Tag child = c.get(k);
                String p = path.isEmpty() ? k : path + "." + k;
                if (TARGETS.contains(norm)) {
                    out.add(new Hit(norm, p, NbtJson.typeName(child.getId()), truncate(NbtJson.scalar(child), 2000)));
                }
                walk(child, p, depth + 1, out);
            }
        } else if (tag instanceof ListTag) {
            ListTag l = (ListTag) tag;
            for (int i = 0; i < l.size(); i++) walk(l.get(i), path + "[" + i + "]", depth + 1, out);
        }
    }

    /** "dungeonrealms:Dupe" -> "dupe" (Bukkit PersistentDataContainer keys are namespaced). */
    static String normalise(String k) {
        int i = k.lastIndexOf(':');
        return (i >= 0 ? k.substring(i + 1) : k).toLowerCase(Locale.ROOT);
    }

    /** First hit's value for a field (shallowest wins since the walk is pre-order), or null. */
    public static String first(List<Hit> hits, String field) {
        for (Hit h : hits) if (h.field.equals(field)) return h.value;
        return null;
    }

    public static String hitsJson(List<Hit> hits) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < hits.size(); i++) {
            Hit h = hits.get(i);
            if (i > 0) sb.append(',');
            sb.append(Json.obj()
                    .put("field", h.field)
                    .put("path", h.path)
                    .put("type", h.type)
                    .put("value", h.value));
        }
        return sb.append(']').toString();
    }

    /**
     * DR origin strings, as observed in the first capture:
     *   "Monster Drop (Player1/1783286708638)"
     *   "Dungeon Reward (INFERNAL_ABYSS/Kippii/1783321467912)"
     *   "Tablet Reward (The Scourge/TheRealRook/1783326669770)"
     *   "Reward (Player1) (1791973637636)"              (separate parenthesised groups)
     *   "Rift Titan"                                   (no parentheses)
     * Parsed as: category = text before the first " (", then every token inside parentheses split on
     * '/': the last numeric token is the ms timestamp, the token before it the generating player, and
     * anything earlier the context (dungeon / tablet name).
     */
    public static Json parseOrigin(String origin) {
        if (origin == null) return null;
        Json j = Json.obj().put("raw", origin);
        Origin o = Origin.parse(origin);
        j.put("parsed", o.tokens.length > 0).put("category", o.category);
        if (o.ts != null) {
            boolean seconds = o.ts < 100000000000L;
            j.put("ts", o.ts).put("tsUnit", seconds ? "s" : "ms").put("tsMs", seconds ? o.ts * 1000L : o.ts);
        } else if (o.tokens.length > 0) {
            j.put("tsUnit", "unparsed");
        }
        if (o.player != null) j.put("player", o.player);
        if (o.context != null) j.put("context", o.context);
        return j;
    }

    /** Origin category + generating player (used for run counters). */
    public static String[] originCategoryAndPlayer(String origin) {
        Origin o = Origin.parse(origin);
        return new String[] {o.category, o.player};
    }

    /** How the server describes the item’s creation, without the timestamp. */
    public record Provenance(String category, String player, String context) {}

    public static Provenance provenance(String origin) {
        Origin o = Origin.parse(origin);
        return new Provenance(o.category, o.player, o.context);
    }

    /** Origin timestamp in ms, or null. */
    public static Long originTimestampMs(String origin) {
        Long ts = Origin.parse(origin).ts;
        if (ts == null) return null;
        return ts < 100000000000L ? ts * 1000L : ts;
    }

    static final class Origin {
        String category;
        String[] tokens = new String[0];
        Long ts;
        String player;
        String context;

        static Origin parse(String origin) {
            Origin o = new Origin();
            if (origin == null) return o;
            String s = origin.trim();
            int open = s.indexOf(" (");
            if (open < 0) open = s.indexOf('(');
            if (open < 0) {
                o.category = s;
                return o;
            }
            o.category = s.substring(0, open).trim();
            List<String> toks = new ArrayList<>();
            for (String t : s.substring(open).split("[()/]")) if (!t.trim().isEmpty()) toks.add(t.trim());
            o.tokens = toks.toArray(new String[0]);
            int tsIdx = -1;
            for (int i = o.tokens.length - 1; i >= 0; i--) {
                if (o.tokens[i].matches("\\d{9,}")) {
                    tsIdx = i;
                    o.ts = Long.parseLong(o.tokens[i]);
                    break;
                }
            }
            int end = tsIdx >= 0 ? tsIdx : o.tokens.length;
            if (end >= 1) o.player = o.tokens[end - 1];
            if (end >= 2) {
                StringBuilder c = new StringBuilder();
                for (int i = 0; i < end - 1; i++) c.append(i > 0 ? "/" : "").append(o.tokens[i]);
                o.context = c.toString();
            }
            return o;
        }
    }

    static String truncate(String s, int max) {
        if (s == null || s.length() <= max) return s;
        return s.substring(0, max) + "…(" + s.length() + " chars)";
    }

    private DrHints() {}
}
