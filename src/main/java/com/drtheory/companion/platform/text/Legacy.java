package com.drtheory.companion.platform.text;

import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;

/**
 * Component -> legacy "§"-coded string. Modern servers send styled components instead of § codes; the parsers
 * (bold elite names, rarity colours in lore, chat.jsonl "raw") were built on § codes, so this rebuilds them:
 * nearest of the 16 legacy colours + §l §o §n §m §k, with a §r reset between differently styled runs.
 */
public final class Legacy {

    private static final int[] RGB = {
        0x000000, 0x0000AA, 0x00AA00, 0x00AAAA, 0xAA0000, 0xAA00AA, 0xFFAA00, 0xAAAAAA, 0x555555, 0x5555FF, 0x55FF55,
        0x55FFFF, 0xFF5555, 0xFF55FF, 0xFFFF55, 0xFFFFFF
    };
    private static final String CODES = "0123456789abcdef";

    public static String of(Component c) {
        if (c == null) return "";
        final StringBuilder sb = new StringBuilder();
        final String[] last = {""};
        c.visit(
                (Style style, String text) -> {
                    if (text.isEmpty()) return Optional.empty();
                    String codes = codes(style);
                    if (!codes.equals(last[0])) {
                        if (!last[0].isEmpty()) sb.append("§r");
                        sb.append(codes);
                        last[0] = codes;
                    }
                    sb.append(text);
                    return Optional.empty();
                },
                Style.EMPTY);
        return sb.toString();
    }

    static String codes(Style s) {
        StringBuilder b = new StringBuilder();
        TextColor color = s.getColor();
        if (color != null) b.append('§').append(CODES.charAt(nearest(color.getValue())));
        if (s.isObfuscated()) b.append("§k");
        if (s.isBold()) b.append("§l");
        if (s.isStrikethrough()) b.append("§m");
        if (s.isUnderlined()) b.append("§n");
        if (s.isItalic()) b.append("§o");
        return b.toString();
    }

    static int nearest(int rgb) {
        int best = 15;
        long bestD = Long.MAX_VALUE;
        for (int i = 0; i < RGB.length; i++) {
            int dr = ((rgb >> 16) & 255) - ((RGB[i] >> 16) & 255);
            int dg = ((rgb >> 8) & 255) - ((RGB[i] >> 8) & 255);
            int db = (rgb & 255) - (RGB[i] & 255);
            long d = (long) dr * dr + (long) dg * dg + (long) db * db;
            if (d < bestD) {
                bestD = d;
                best = i;
            }
        }
        return best;
    }

    private Legacy() {}
}
