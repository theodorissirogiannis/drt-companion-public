package com.drtheory.companion.platform.item;

import com.drtheory.companion.core.io.AtomicFiles;
import com.drtheory.companion.core.io.Gsons;
import com.drtheory.companion.core.io.Json;
import com.drtheory.companion.core.io.Schema;
import java.io.File;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/**
 * Running census of every NBT path seen across all captured items, written to nbt_keys.json.
 * List indices are collapsed to "[]", so "Modifiers[3].Value" and "Modifiers[0].Value" aggregate.
 * Per path: NBT types seen, occurrence count, which item kinds carry it, and a few example values.
 * This is the main artefact for designing the upload schema.
 */
public final class KeyCensus {

    private static final int MAX_EXAMPLES = 5;
    private static final int MAX_KINDS = 12;

    private static final class Entry {
        long count;
        final Set<String> types = new LinkedHashSet<>();
        final Set<String> examples = new LinkedHashSet<>();
        final Set<String> kinds = new LinkedHashSet<>();
    }

    private static final Map<String, Entry> PATHS = new TreeMap<>();
    private static long items = 0;
    private static boolean dirty = false;

    /** @param kind a coarse item kind, e.g. "minecraft:diamond_sword" */
    public static synchronized void record(CompoundTag tag, String kind) {
        if (tag == null) return;
        items++;
        walk(tag, "", kind, 0);
        dirty = true;
    }

    private static void walk(Tag tag, String path, String kind, int depth) {
        if (depth > 12) return;
        if (tag instanceof CompoundTag) {
            CompoundTag c = (CompoundTag) tag;
            for (String k : c.keySet()) {
                Tag child = c.get(k);
                String p = path.isEmpty() ? k : path + "." + k;
                note(p, child, kind);
                walk(child, p, kind, depth + 1);
            }
        } else if (tag instanceof ListTag) {
            ListTag l = (ListTag) tag;
            for (int i = 0; i < l.size(); i++) {
                Tag child = l.get(i);
                note(path + "[]", child, kind);
                walk(child, path + "[]", kind, depth + 1);
            }
        }
    }

    private static void note(String path, Tag v, String kind) {
        Entry e = PATHS.get(path);
        if (e == null) PATHS.put(path, e = new Entry());
        e.count++;
        e.types.add(NbtJson.typeName(v.getId()));
        if (e.kinds.size() < MAX_KINDS) e.kinds.add(kind);
        boolean container = v instanceof CompoundTag || v instanceof ListTag;
        if (!container && e.examples.size() < MAX_EXAMPLES) e.examples.add(DrHints.truncate(NbtJson.scalar(v), 200));
    }

    /** Version 1: files from before the version have none and read as version 0 with the same content. */
    public static final Schema SCHEMA = Schema.of(1);

    public static synchronized void saveIfDirty(File file) {
        if (!dirty || file == null) return;
        dirty = false;
        StringBuilder sb = new StringBuilder();
        sb.append("{\n  \"version\": ")
                .append(SCHEMA.current())
                .append(",\n  \"itemsSampled\": ")
                .append(items)
                .append(",\n  \"paths\": {");
        boolean first = true;
        for (Map.Entry<String, Entry> me : PATHS.entrySet()) {
            Entry e = me.getValue();
            sb.append(first ? "\n    " : ",\n    ");
            first = false;
            sb.append(Json.str(me.getKey()))
                    .append(": ")
                    .append(Json.obj()
                            .put("count", e.count)
                            .raw("types", arr(e.types))
                            .raw("kinds", arr(e.kinds))
                            .raw("examples", arr(e.examples)));
        }
        sb.append("\n  }\n}\n");
        if (!AtomicFiles.tryWrite(file, Gsons.pretty(sb.toString()) + "\n")) dirty = true;
    }

    private static String arr(Set<String> vals) {
        StringBuilder a = new StringBuilder("[");
        boolean f = true;
        for (String s : vals) {
            if (!f) a.append(',');
            f = false;
            a.append(Json.str(s == null ? "null" : s));
        }
        return a.append(']').toString();
    }

    private KeyCensus() {}
}
