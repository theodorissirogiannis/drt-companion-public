package com.drtheory.companion.feature.hud;

import com.drtheory.companion.core.text.Strip;
import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

/** Word wrap for small HUD text, so nothing is clipped. Pure: the width of a string comes from the caller (the font in game). */
public final class TextWrap {

    /**
     * {@code text} broken into lines no wider than {@code maxW}, at spaces; a single word wider than a line is cut by characters. Colour
     * codes ({@code §x}) count as no width, and the colour of a line carries over to the next one.
     */
    public static List<String> wrap(String text, int maxW, ToIntFunction<String> width) {
        return wrap(text, maxW, "", width);
    }

    /** As {@link #wrap(String, int, ToIntFunction)}, every line after the first starting with {@code indent} (which counts in the width). */
    public static List<String> wrap(String text, int maxW, String indent, ToIntFunction<String> width) {
        List<String> out = new ArrayList<>();
        if (text == null || text.isBlank()) return out;
        String color = "";
        StringBuilder line = new StringBuilder();
        for (String word : text.trim().split(" +")) {
            String tryLine = line.length() == 0 ? word : line + " " + word;
            if (width.applyAsInt(lead(out, indent) + tryLine) <= maxW) {
                line.setLength(0);
                line.append(tryLine);
                continue;
            }
            if (line.length() > 0) {
                out.add(lead(out, indent) + line);
                color = lastColor(line.toString(), color);
                line.setLength(0);
            }
            String w = color + word;
            while (width.applyAsInt(lead(out, indent) + w) > maxW
                    && Strip.strip(w).length() > 1) { // a word wider than the line
                int cut = w.length() - 1;
                while (cut > 1 && width.applyAsInt(lead(out, indent) + w.substring(0, cut)) > maxW) cut--;
                if (w.charAt(cut - 1) == '§') cut--;
                out.add(lead(out, indent) + w.substring(0, cut));
                color = lastColor(w.substring(0, cut), color);
                w = color + w.substring(cut);
            }
            line.append(w);
        }
        if (line.length() > 0) out.add(lead(out, indent) + line);
        return out;
    }

    private static String lead(List<String> out, String indent) {
        return out.isEmpty() ? "" : indent;
    }

    private static String lastColor(String s, String before) {
        int i = s.lastIndexOf('§');
        return i >= 0 && i + 1 < s.length() ? s.substring(i, i + 2) : before;
    }

    private TextWrap() {}
}
