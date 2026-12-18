package com.drtheory.companion.feature.hud;

import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.platform.item.DrItem;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.world.item.ItemStack;

/**
 * The item's custom data (DR's {@code PublicBukkitValues} and the rest of {@code minecraft:custom_data}) under its tooltip while
 * Alt is held. One line per value, nested data indented, long values wrapped, at most {@link #MAX_LINES} lines. Off by default:
 * Settings → Quality of Life → "NBT on tooltips (hold Alt)".
 */
public final class NbtTooltip {

    /** Lines added at most; the rest is counted in a last line. */
    static final int MAX_LINES = 40;

    /** Wrap width in characters, counted from the line's own indent. */
    static final int WRAP = 56;

    private static final int INDENT = 2;
    private static final int KEY = 0x55AAFF, VALUE = 0xAAAAAA, NOTE = 0x777777;

    /** Adds the NBT lines to {@code lines} when the setting is on and Alt is held ({@code altDown}). */
    public static void onTooltip(ItemStack stack, List<Component> lines, boolean altDown) {
        if (!altDown || !Settings.NBT_TOOLTIP.get()) return;
        CompoundTag raw = DrItem.raw(stack);
        List<String> text = format(raw);
        if (text.isEmpty()) return;
        lines.add(Component.literal("NBT").withStyle(Style.EMPTY.withColor(KEY).withBold(true)));
        for (String s : text)
            lines.add(
                    Component.literal(s).withStyle(Style.EMPTY.withColor(VALUE).withItalic(false)));
    }

    /** The data as readable lines (empty for null / no data); see the class doc for the shape. */
    static List<String> format(CompoundTag raw) {
        List<String> all = new ArrayList<>();
        if (raw == null) return all;
        write(all, raw, 0);
        if (all.size() <= MAX_LINES) return all;
        List<String> cut = new ArrayList<>(all.subList(0, MAX_LINES));
        cut.add("... " + (all.size() - MAX_LINES) + " more lines");
        return cut;
    }

    private static void write(List<String> out, Tag tag, int depth) {
        String pad = " ".repeat(depth * INDENT);
        if (tag instanceof CompoundTag c) {
            for (String k : new TreeSet<>(c.keySet())) entry(out, pad, k + ": ", c.get(k), depth);
        } else if (tag instanceof ListTag l) {
            for (Tag t : l) entry(out, pad, "- ", t, depth);
        }
    }

    private static void entry(List<String> out, String pad, String label, Tag value, int depth) {
        if (value instanceof CompoundTag c && c.isEmpty()) out.add(pad + label + "{}");
        else if (value instanceof ListTag l && l.isEmpty()) out.add(pad + label + "[]");
        else if (value instanceof CompoundTag || value instanceof ListTag) {
            out.add(pad + label.stripTrailing());
            write(out, value, depth + 1);
        } else wrap(out, pad + label, value.toString());
    }

    /** One scalar, cut into pieces of at most {@link #WRAP} characters; the pieces after the first line up under it. */
    private static void wrap(List<String> out, String head, String value) {
        String more = " ".repeat(head.length());
        int i = 0;
        do {
            int end = Math.min(value.length(), i + WRAP);
            out.add((i == 0 ? head : more) + value.substring(i, end));
            i = end;
        } while (i < value.length());
    }

    private NbtTooltip() {}
}
