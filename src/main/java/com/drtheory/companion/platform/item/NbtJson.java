package com.drtheory.companion.platform.item;

import com.drtheory.companion.core.io.Json;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

/** NBT -> plain JSON (26.3 Tag API). Exact NBT types per path are in nbt_keys.json; rows also carry the SNBT string. */
public final class NbtJson {

    public static String toJson(Tag tag) {
        StringBuilder sb = new StringBuilder();
        write(tag, sb);
        return sb.toString();
    }

    private static void write(Tag tag, StringBuilder sb) {
        if (tag == null) {
            sb.append("null");
        } else if (tag instanceof StringTag st) {
            sb.append(Json.str(st.value()));
        } else if (tag instanceof NumericTag n) {
            byte id = tag.getId();
            if (id == Tag.TAG_FLOAT || id == Tag.TAG_DOUBLE) sb.append(Json.num(n.doubleValue()));
            else sb.append(n.longValue());
        } else if (tag instanceof CompoundTag c) {
            sb.append('{');
            boolean first = true;
            for (String k : c.keySet()) {
                if (!first) sb.append(',');
                first = false;
                sb.append(Json.str(k)).append(':');
                write(c.get(k), sb);
            }
            sb.append('}');
        } else if (tag instanceof ListTag l) {
            sb.append('[');
            for (int i = 0; i < l.size(); i++) {
                if (i > 0) sb.append(',');
                write(l.get(i), sb);
            }
            sb.append(']');
        } else {
            // byte / int / long arrays: keep their SNBT text
            sb.append(Json.str(tag.toString()));
        }
    }

    /** Scalar rendering for hints / census examples (strings unquoted, containers as JSON). */
    public static String scalar(Tag tag) {
        if (tag == null) return null;
        if (tag instanceof StringTag st) return st.value();
        return toJson(tag);
    }

    public static String typeName(byte id) {
        switch (id) {
            case Tag.TAG_BYTE:
                return "byte";
            case Tag.TAG_SHORT:
                return "short";
            case Tag.TAG_INT:
                return "int";
            case Tag.TAG_LONG:
                return "long";
            case Tag.TAG_FLOAT:
                return "float";
            case Tag.TAG_DOUBLE:
                return "double";
            case Tag.TAG_BYTE_ARRAY:
                return "byte[]";
            case Tag.TAG_STRING:
                return "string";
            case Tag.TAG_LIST:
                return "list";
            case Tag.TAG_COMPOUND:
                return "compound";
            case Tag.TAG_INT_ARRAY:
                return "int[]";
            case Tag.TAG_LONG_ARRAY:
                return "long[]";
            default:
                return "id" + id;
        }
    }

    private NbtJson() {}
}
