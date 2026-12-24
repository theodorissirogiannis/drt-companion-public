package com.drtheory.companion.feature.map.obs;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

/** Word wrap of a point's note to a pixel width (pure: the caller gives the text width function). A word wider than a line is cut. */
public final class NoteWrap {

    /** The lines of {@code text}, none wider than {@code maxPx} (an empty text gives no lines). */
    public static List<String> wrap(String text, int maxPx, ToIntFunction<String> width) {
        List<String> out = new ArrayList<>();
        if (text == null || text.isBlank()) return out;
        int max = Math.max(1, maxPx);
        StringBuilder line = new StringBuilder();
        for (String word : text.trim().split("\\s+")) {
            while (width.applyAsInt(word) > max) { // a word wider than a line: cut it where it still fits
                if (line.length() > 0) {
                    out.add(line.toString());
                    line.setLength(0);
                }
                int n = 1;
                while (n < word.length() && width.applyAsInt(word.substring(0, n + 1)) <= max) n++;
                out.add(word.substring(0, n));
                word = word.substring(n);
            }
            if (word.isEmpty()) continue;
            String cand = line.length() == 0 ? word : line + " " + word;
            if (line.length() > 0 && width.applyAsInt(cand) > max) {
                out.add(line.toString());
                line.setLength(0);
                line.append(word);
            } else {
                line.setLength(0);
                line.append(cand);
            }
        }
        if (line.length() > 0) out.add(line.toString());
        return out;
    }

    private NoteWrap() {}
}
