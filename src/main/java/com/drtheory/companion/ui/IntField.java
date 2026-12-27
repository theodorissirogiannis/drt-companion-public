package com.drtheory.companion.ui;

import java.util.function.IntConsumer;
import net.minecraft.client.gui.Font;

/** A digits-only integer {@link TextField} (the clean-up screen's days box); its static {@code digits} and {@code parse} serve the panels' integer inputs. */
public final class IntField extends TextField {

    /** Typed values never exceed this many digits (a pasted longer text is cut). */
    public static final int MAX_DIGITS = 9;

    private final int max;
    private final IntConsumer onChange;
    private boolean fixing;

    public IntField(Font font, int max, IntConsumer onChange) {
        super(font, MAX_DIGITS, "Gems");
        this.max = max;
        this.onChange = onChange;
        box.setResponder(this::changed);
    }

    // ---- pure parsing / filtering (unit-tested)

    /** {@code s} reduced to its digits, without leading zeros, at most {@link #MAX_DIGITS} of them; "" stays "". */
    public static String digits(String s) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < '0' || c > '9' || (b.length() == 0 && c == '0')) continue;
            if (b.length() < MAX_DIGITS) b.append(c);
        }
        return b.toString();
    }

    /** The value of typed text: digits only, empty = 0, clamped to [0, max]. */
    public static int parse(String s, int max) {
        long v = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < '0' || c > '9') continue;
            v = Math.min(max, v * 10 + (c - '0'));
        }
        return (int) Math.max(0, Math.min(max, v));
    }

    /** What the box should show for typed text: its digits, with an overflowing number replaced by {@code max}. */
    public static String normalized(String s, int max) {
        String d = digits(s);
        if (d.isEmpty()) return "";
        return String.valueOf(parse(d, max));
    }

    // ---- widget

    @Override
    protected boolean accepts(int codepoint) {
        return codepoint >= '0' && codepoint <= '9';
    }

    private void changed(String text) {
        if (fixing) return;
        String n = normalized(text, max);
        if (!n.equals(text)) {
            fixing = true;
            box.setValue(n);
            box.moveCursorToEnd(false);
            fixing = false;
        }
        onChange.accept(parse(n, max));
    }

    /** Shows {@code value} (0 shows "0"), unless the player is typing in it. */
    public void show(int value) {
        if (box.isFocused()) return;
        String t = String.valueOf(value);
        if (!box.getValue().equals(t)) {
            fixing = true;
            box.setValue(t);
            fixing = false;
        }
    }

    @Override
    public void blur() {
        boolean was = box.isFocused();
        super.blur();
        // an emptied box means 0: show it
        if (was && box.getValue().isEmpty()) show(0);
    }
}
