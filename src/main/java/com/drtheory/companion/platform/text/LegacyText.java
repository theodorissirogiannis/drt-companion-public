package com.drtheory.companion.platform.text;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

/**
 * "§"-coded string -> Component, the reverse of {@link Legacy#of}: the 16 colours, {@code §k §l §m §n §o} and {@code §r} (a colour code
 * also resets the formats, as in the old chat). Used to put kept chat lines back into the chat.
 */
public final class LegacyText {

    private static final int[] RGB = {
        0x000000, 0x0000AA, 0x00AA00, 0x00AAAA, 0xAA0000, 0xAA00AA, 0xFFAA00, 0xAAAAAA, 0x555555, 0x5555FF, 0x55FF55,
        0x55FFFF, 0xFF5555, 0xFF55FF, 0xFFFF55, 0xFFFFFF
    };
    private static final String CODES = "0123456789abcdef";

    public static Component of(String legacy) {
        MutableComponent out = Component.empty();
        if (legacy == null || legacy.isEmpty()) return out;
        Style style = Style.EMPTY;
        StringBuilder run = new StringBuilder();
        for (int i = 0; i < legacy.length(); i++) {
            char c = legacy.charAt(i);
            if (c == '§' && i + 1 < legacy.length()) {
                char code = Character.toLowerCase(legacy.charAt(i + 1));
                int colour = CODES.indexOf(code);
                boolean format = "klmnor".indexOf(code) >= 0;
                if (colour >= 0 || format) {
                    flush(out, run, style);
                    i++;
                    style = colour >= 0 ? Style.EMPTY.withColor(RGB[colour]) : format(style, code);
                    continue;
                }
            }
            run.append(c);
        }
        flush(out, run, style);
        return out;
    }

    private static Style format(Style s, char code) {
        return switch (code) {
            case 'k' -> s.withObfuscated(true);
            case 'l' -> s.withBold(true);
            case 'm' -> s.withStrikethrough(true);
            case 'n' -> s.withUnderlined(true);
            case 'o' -> s.withItalic(true);
            default -> Style.EMPTY;
        };
    }

    private static void flush(MutableComponent out, StringBuilder run, Style style) {
        if (run.length() == 0) return;
        out.append(Component.literal(run.toString()).withStyle(style));
        run.setLength(0);
    }

    private LegacyText() {}
}
