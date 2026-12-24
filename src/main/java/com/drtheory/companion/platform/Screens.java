package com.drtheory.companion.platform;

import com.drtheory.companion.platform.dialog.DialogState;
import com.drtheory.companion.platform.mixin.AbstractContainerScreenAccessor;
import net.minecraft.client.gui.screens.Screen;

/** Where a container screen's background sits (the recipe book shifts the inventory). */
public final class Screens {

    private Screens() {}

    /** The x of the screen's background; for a dialog the left edge of its body. */
    public static int left(Screen s) {
        if (!isContainer(s)) return dialogBox(s)[0];
        return ((AbstractContainerScreenAccessor) s).drt$leftPos();
    }

    /** The y of the screen's background; for a dialog the top of a container-sized box centred on the screen. */
    public static int top(Screen s) {
        if (!isContainer(s)) return dialogBox(s)[1];
        return ((AbstractContainerScreenAccessor) s).drt$topPos();
    }

    /** The width of the screen's background; for a dialog the width of its body. */
    public static int width(Screen s) {
        if (!isContainer(s)) return dialogBox(s)[2];
        return ((AbstractContainerScreenAccessor) s).drt$imageWidth();
    }

    /** The height of the screen's background; for a dialog the height of a container. */
    public static int height(Screen s) {
        if (!isContainer(s)) return dialogBox(s)[3];
        return ((AbstractContainerScreenAccessor) s).drt$imageHeight();
    }

    /** Whether {@code s} has a container background ({@link #left} and the others may be asked). */
    public static boolean isContainer(Screen s) {
        return s instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>;
    }

    /** Whether side panels dock to {@code s}: a container screen, or a server dialog with widgets. */
    public static boolean docks(Screen s) {
        return isContainer(s) || (DialogState.on(s, t -> true) != null && DialogState.bounds(s) != null);
    }

    /** The box of a dialog screen: its body's left edge and width, and a container-high box centred on the screen. */
    private static int[] dialogBox(Screen s) {
        int[] card = DialogState.cardFrame(s);
        if (card != null) return card;
        int[] b = DialogState.bounds(s);
        int h = 166;
        return b == null
                ? new int[] {(s.width - 176) / 2, (s.height - h) / 2, 176, h}
                : new int[] {b[0], (s.height - h) / 2, b[1] - b[0], h};
    }
}
