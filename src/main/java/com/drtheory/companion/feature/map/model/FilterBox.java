package com.drtheory.companion.feature.map.model;

/** The text of the Paint regions panel's filter / new-name box: at most 30 printable code points. */
public final class FilterBox {

    private static final int MAX = 30;
    private final StringBuilder text = new StringBuilder();

    /** Appends a typed character unless it is a control character or the box is full; returns whether it was taken. */
    public boolean type(int codePoint) {
        if (codePoint < 32 || codePoint == 127 || text.length() >= MAX) return false;
        text.appendCodePoint(codePoint);
        return true;
    }

    public void backspace() {
        if (text.length() > 0) text.setLength(text.length() - 1);
    }

    public void clear() {
        text.setLength(0);
    }

    public String text() {
        return text.toString();
    }
}
