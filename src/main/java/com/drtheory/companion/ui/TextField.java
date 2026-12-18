package com.drtheory.companion.ui;

import java.util.function.Consumer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * A text box for the panels drawn by hand over DR's screens. It wraps a real {@link EditBox}, but the box is not a child of the
 * screen: the panel forwards clicks, keys and characters through {@link #click}, {@link #key} and {@link #chr}; while the box is
 * focused those return true and the caller must swallow the event so no inventory hotkey (hotbar swap, drop, close) sees it.
 * {@link IntField} is the digits-only variant.
 */
public class TextField {

    private static final int KEY_ESCAPE = 256;

    protected final EditBox box;
    protected boolean editable = true;

    public TextField(Font font, int maxLength, String hint, Consumer<String> onChange) {
        this(font, maxLength, hint);
        box.setHint(Component.literal(hint));
        box.setResponder(onChange);
    }

    /** A box with no hint and no responder yet. */
    protected TextField(Font font, int maxLength, String name) {
        this.box = new EditBox(font, 0, 0, 40, 11, Component.literal(name));
        box.setMaxLength(maxLength);
        box.setBordered(false);
    }

    /** The box itself, for the mod menu, which adds it as an ordinary widget. */
    public EditBox box() {
        return box;
    }

    public String value() {
        return box.getValue();
    }

    public void setValue(String s) {
        if (!box.getValue().equals(s)) box.setValue(s);
    }

    public void place(int x, int y, int w, int h, boolean visible) {
        place(x, y, w, h, visible, true);
    }

    /** Places the box; not visible or not editable boxes lose the focus (a run going, a collapsed panel). */
    public void place(int x, int y, int w, int h, boolean visible, boolean editable) {
        box.setX(x);
        box.setY(y);
        box.setWidth(w);
        box.setHeight(h);
        box.visible = visible;
        box.setEditable(this.editable = editable);
        if (!visible || !editable) blur();
    }

    public void blur() {
        if (box.isFocused()) {
            FieldFocus.release(this);
            box.setFocused(false);
        }
    }

    public boolean click(MouseButtonEvent e) {
        boolean in = box.visible
                && editable
                && e.x() >= box.getX()
                && e.x() < box.getX() + box.getWidth()
                && e.y() >= box.getY()
                && e.y() < box.getY() + box.getHeight();
        if (!in) {
            blur();
            return false;
        }
        if (!box.isFocused()) {
            FieldFocus.claim(this, this::blur);
            box.setFocused(true);
            box.moveCursorToEnd(false);
        }
        box.mouseClicked(e, false);
        return true;
    }

    public boolean key(KeyEvent e) {
        if (!box.isFocused()) return false;
        if (e.key() == KEY_ESCAPE) blur();
        else box.keyPressed(e);
        return true;
    }

    public boolean chr(CharacterEvent e) {
        if (!box.isFocused()) return false;
        if (accepts(e.codepoint())) box.charTyped(e);
        return true;
    }

    /** Whether a typed character goes into the box. */
    protected boolean accepts(int codepoint) {
        return true;
    }

    public void render(GuiGraphicsExtractor g, int mx, int my) {
        if (!box.visible) return;
        int x = box.getX(), y = box.getY(), w = box.getWidth(), h = box.getHeight();
        boolean hov = editable && mx >= x && mx < x + w && my >= y && my < y + h;
        g.fill(x, y, x + w, y + h, box.isFocused() ? Theme.ACCENT : hov ? Theme.MUTED : Theme.OFF);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, editable ? Theme.FIELD : 0xFF1A1D24);
        box.setX(x + 3);
        box.setY(y + (h - 8) / 2);
        box.setWidth(w - 6);
        box.extractRenderState(g, mx, my, 0F);
        box.setX(x);
        box.setY(y);
        box.setWidth(w);
    }
}
