package com.drtheory.companion.platform.dialog;

import com.drtheory.companion.core.text.DrDialogs;
import com.drtheory.companion.core.text.ThousandsInput;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * The quick-amount buttons of the Buy (shops and the Headhunter) and Withdraw Gems dialogs ({@link DrDialogs#presets}): the mod's own buttons, added to the
 * dialog screen so they are focusable and clickable like DR's. A click only puts the number in the dialog's text field and focuses
 * it; the player confirms with the dialog's own button, so nothing is sent from here.
 */
public final class DialogPresets {

    /** Height of a preset button. */
    public static final int HEIGHT = 16;

    private static final int GAP = 4, MIN_W = 22, PAD = 10;

    private DialogPresets() {}

    /** One preset button; the dialog's own layout and the compaction tell it from DR's buttons by this class. */
    public static final class PresetButton extends Button.Plain {
        private final DrDialogs.Preset preset;

        PresetButton(DrDialogs.Preset preset, Consumer<String> fill) {
            super(
                    0,
                    0,
                    MIN_W,
                    HEIGHT,
                    Component.literal(preset.label()),
                    b -> fill.accept(preset.text()),
                    DEFAULT_NARRATION);
            this.preset = preset;
            this.active = preset.enabled();
            if (preset.isToggle()) setOverrideRenderHighlightedSprite(() -> ThousandsInput.isOn(preset.zeroCount()));
        }

        public DrDialogs.Preset preset() {
            return preset;
        }
    }

    /** The preset buttons already on {@code screen}. */
    public static List<PresetButton> on(Screen screen) {
        List<PresetButton> out = new ArrayList<>();
        for (GuiEventListener g : screen.children()) if (g instanceof PresetButton p) out.add(p);
        return out;
    }

    /** Adds the dialog's preset buttons to {@code screen} once (the screen rebuilds its widgets on a resize: they come back). */
    public static void sync(Screen screen, java.util.function.Consumer<PresetButton> add) {
        DialogState.Shown shown = DialogState.on(screen, DrDialogs::isCompact);
        if (shown == null || !on(screen).isEmpty()) return;
        EditBox box = editBox(screen);
        if (box == null) return;
        for (DrDialogs.Preset p : DrDialogs.presets(shown.title(), shown.visible()))
            add.accept(new PresetButton(
                    p, p.isToggle() ? text -> toggleZeros(screen, p.zeroCount()) : text -> fill(screen, text)));
    }

    /**
     * While a zeros switch is on, keeps the Price field as typed digits plus its zeros with the cursor before them. Runs every frame
     * from the dialog's backdrop, so it needs no responder on DR's field (DR may use its own).
     */
    public static void keepZeros(Screen screen) {
        if (ThousandsInput.zeros() == 0
                || on(screen).stream().noneMatch(b -> b.preset().isToggle())) return;
        EditBox box = editBox(screen);
        if (box == null) return;
        setField(box, ThousandsInput.apply(box.getValue(), box.getCursorPosition(), ThousandsInput.zeros()));
    }

    /** Clicks the switch of {@code count} zeros (on, or off when active) and rewrites the field to match. */
    static void toggleZeros(Screen screen, int count) {
        int before = ThousandsInput.zeros();
        int now = ThousandsInput.toggle(count);
        EditBox box = editBox(screen);
        if (box == null) return;
        setField(box, ThousandsInput.switchTo(box.getValue(), box.getCursorPosition(), before, now));
        focus(screen, box);
        box.setFocused(true);
    }

    private static void setField(EditBox box, ThousandsInput.Field f) {
        if (!f.value().equals(box.getValue())) box.setValue(f.value());
        box.setCursorPosition(f.cursor());
        box.setHighlightPos(f.cursor());
    }

    /** Puts {@code text} in the dialog's text field and focuses it. */
    static void fill(Screen screen, String text) {
        EditBox box = editBox(screen);
        if (box == null) return;
        box.setValue(text);
        focus(screen, box);
        box.setFocused(true);
    }

    static EditBox editBox(Screen screen) {
        for (AbstractWidget w : DialogState.widgets(screen)) if (w instanceof EditBox e) return e;
        return null;
    }

    private static boolean focus(ContainerEventHandler parent, EditBox box) {
        for (GuiEventListener g : parent.children()) {
            if (g == box || (g instanceof ContainerEventHandler c && focus(c, box))) {
                parent.setFocused(g);
                return true;
            }
        }
        return false;
    }

    /** The width of the preset row at its natural button widths. */
    static int rowWidth(List<PresetButton> buttons) {
        if (buttons.isEmpty()) return 0;
        var font = Minecraft.getInstance().font;
        int sum = GAP * (buttons.size() - 1);
        for (PresetButton b : buttons) sum += Math.max(MIN_W, font.width(b.getMessage()) + PAD);
        return sum;
    }

    /** Lays the visible preset buttons in one row centred on {@code centreX} at {@code y}, within {@code room} px. */
    static void place(List<PresetButton> buttons, int centreX, int y, int room) {
        if (buttons.isEmpty()) return;
        var font = Minecraft.getInstance().font;
        int n = buttons.size();
        int[] w = new int[n];
        int sum = GAP * (n - 1);
        for (int i = 0; i < n; i++) {
            w[i] = Math.max(MIN_W, font.width(buttons.get(i).getMessage()) + PAD);
            sum += w[i];
        }
        if (sum > room) {
            int each = Math.max(12, (room - GAP * (n - 1)) / n);
            sum = GAP * (n - 1) + each * n;
            java.util.Arrays.fill(w, each);
        }
        int x = centreX - sum / 2;
        for (int i = 0; i < n; i++) {
            PresetButton b = buttons.get(i);
            b.setWidth(w[i]);
            b.setPosition(x, y);
            x += w[i] + GAP;
        }
    }
}
