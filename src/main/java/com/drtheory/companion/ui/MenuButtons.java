package com.drtheory.companion.ui;

import com.drtheory.companion.core.io.Lang;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * The mod menu's top-right buttons, left to right: Main menu (the Welcome screen) and Settings. Shared by the Welcome,
 * Changelog, Patch notes and module screens so they all show the same row.
 */
public final class MenuButtons {

    public static final int H = 16, GAP = 4, MARGIN = 8;
    private static final String MAIN_MENU = Lang.get("drtcompanion.menuButtons.mainMenu"),
            MAIN_MENU_COMPACT = Lang.get("drtcompanion.menuButtons.main");
    private static final String[] LABELS = {MAIN_MENU, Lang.get("drtcompanion.menuButtons.settings")};
    private static final int[] WIDTHS = {70, 54};
    private static final String[] COMPACT_LABELS = {MAIN_MENU_COMPACT, Lang.get("drtcompanion.menuButtons.settings")};
    private static final int[] COMPACT_WIDTHS = {46, 48};

    /** Windows narrower than this use the short labels (GUI scale 4 on a small window). */
    static final int COMPACT_BELOW = 340;

    private static boolean compact(int pw) {
        return pw < COMPACT_BELOW;
    }

    /** What each button opens, given the screen it was pressed on; registered by the composition root. */
    @SuppressWarnings("unchecked")
    private static final Function<Screen, Screen>[] OPENERS = new Function[LABELS.length];

    /** Makes button {@code which} (0 Main menu, 1 Settings) open the screen {@code screen} builds from the current one. */
    public static void opens(int which, Function<Screen, Screen> screen) {
        OPENERS[which] = screen;
    }

    /** The buttons that open something, by index (the wiring test). */
    public static List<Integer> openers() {
        List<Integer> out = new ArrayList<>();
        for (int i = 0; i < OPENERS.length; i++) if (OPENERS[i] != null) out.add(i);
        return out;
    }

    /** Which of the buttons are shown, in order. */
    static boolean[] shown() {
        return new boolean[] {true, true};
    }

    /** Left edge of the row (so a screen can keep its own top-right text clear of it). */
    static int leftEdge(int px, int pw) {
        return leftEdge(px, pw, shown());
    }

    /** {@link #leftEdge(int, int)} for the given set of shown buttons (pure). */
    static int leftEdge(int px, int pw, boolean[] on) {
        int[] widths = compact(pw) ? COMPACT_WIDTHS : WIDTHS;
        int x = px + pw - MARGIN;
        for (int i = 0; i < widths.length; i++) if (on[i]) x -= widths[i] + GAP;
        return x + GAP;
    }

    /**
     * Adds the buttons to a main-menu screen (Welcome, Changelog, Patch notes), anchored to the top right of the window at
     * (px, py) with width pw. The first button, "Main menu", opens the Welcome screen.
     */
    /** The label of the first button. */
    static String firstLabel(boolean compact) {
        return compact ? COMPACT_LABELS[0] : LABELS[0];
    }

    public static void add(Screen screen, int px, int py, int pw, Consumer<Button> register) {
        boolean[] on = shown();
        int x = leftEdge(px, pw);
        String[] labels = compact(pw) ? COMPACT_LABELS : LABELS;
        int[] widths = compact(pw) ? COMPACT_WIDTHS : WIDTHS;
        for (int i = 0; i < labels.length; i++) {
            if (!on[i]) continue;
            final int which = i;
            register.accept(Button.builder(Component.literal(labels[i]), b -> open(screen, which))
                    .bounds(x, py + 4, widths[i], H)
                    .build());
            x += widths[i] + GAP;
        }
    }

    private static void open(Screen from, int which) {
        Minecraft.getInstance().gui.setScreen(OPENERS[which].apply(from));
    }

    private MenuButtons() {}
}
