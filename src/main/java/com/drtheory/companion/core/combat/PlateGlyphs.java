package com.drtheory.companion.core.combat;

import com.drtheory.companion.core.text.Glyphs;
import java.util.EnumSet;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/** The ailment icons DR draws on a mob's nameplate (U+F300..U+F305) and the proc each one stands for (pure). */
public final class PlateGlyphs {
    /** First ailment glyph. */
    public static final int FIRST = '\uF300';

    /** Last ailment glyph. */
    public static final int LAST = '\uF305';

    private PlateGlyphs() {}

    /** The proc a plate glyph stands for; null for any other code point. */
    public static @Nullable Proc proc(int cp) {
        return switch (cp) {
            case 0xF300 -> Proc.OUT_SCORCH;
            case 0xF301 -> Proc.OUT_CHILL;
            case 0xF302 -> Proc.OUT_SHOCK;
            case 0xF303 -> Proc.OUT_POISON;
            case 0xF304 -> Proc.OUT_PURIFY;
            case 0xF305 -> Proc.OUT_VOID;
            default -> null;
        };
    }

    /** Whether {@code cp} is an ailment glyph. */
    public static boolean isAilment(int cp) {
        return cp >= FIRST && cp <= LAST && Glyphs.isPrivateUse(cp);
    }

    /** The procs shown by the ailment glyphs in {@code text}. */
    public static Set<Proc> procs(String text) {
        Set<Proc> out = EnumSet.noneOf(Proc.class);
        if (text == null) return out;
        text.codePoints().forEach(cp -> {
            Proc p = proc(cp);
            if (p != null) out.add(p);
        });
        return out;
    }

    /** Whether {@code text} shows the ailment glyph of {@code p}. */
    public static boolean shows(String text, Proc p) {
        return procs(text).contains(p);
    }
}
