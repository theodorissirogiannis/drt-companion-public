package com.drtheory.companion.ui;

import com.drtheory.companion.core.config.Settings;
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
 * The mod menu's top-right buttons, left to right: Module menus, Wiki (only with the wiki module on), Move HUD,
 * Settings. Shared by the Welcome, Changelog, Patch notes and module screens so they all show the same row.
 */
public final class MenuButtons {

    public static final int H = 16, GAP = 4, MARGIN = 8;
    private static final String[] LABELS = {
        Lang.get("drtcompanion.menuButtons.moduleMenus"),
        Lang.get("drtcompanion.menuButtons.wiki"),
        Lang.get("drtcompanion.menuButtons.moveHud"),
        Lang.get("drtcompanion.menuButtons.settings")
    };
    private static final String MAIN_MENU = Lang.get("drtcompanion.menuButtons.mainMenu"),
            MAIN_MENU_COMPACT = Lang.get("drtcompanion.menuButtons.main");
    private static final int[] WIDTHS = {80, 38, 60, 54};
    private static final String[] COMPACT_LABELS = {
        Lang.get("drtcompanion.menuButtons.modules"),
        Lang.get("drtcompanion.menuButtons.wiki"),
        Lang.get("drtcompanion.menuButtons.hud"),
        Lang.get("drtcompanion.menuButtons.settings")
    };
    private static final int[] COMPACT_WIDTHS = {46, 30, 26, 48};

    /** Windows narrower than this use the short labels (GUI scale 4 on a small window). */
    static final int COMPACT_BELOW = 340;

    private static boolean compact(int pw) {
        return pw < COMPACT_BELOW;
    }

    /** What buttons 1 to 3 open, given the screen they were pressed on; registered by the composition root (button 0 is built in). */
    @SuppressWarnings("unchecked")
    private static final Function<Screen, Screen>[] OPENERS = new Function[LABELS.length];

    /** Makes button {@code which} (1 Wiki, 2 Move HUD, 3 Settings) open the screen {@code screen} builds from the current one. */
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
        return new boolean[] {true, Settings.MODULE_WIKI.get(), true, true};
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
     * (px, py) with width pw. The first button, "Module menus", opens the last-used module screen.
     */
    public static void add(Screen screen, int px, int py, int pw, Consumer<Button> register) {
        add(screen, px, py, pw, false, register);
    }

    /** {@link #add} for a module screen: the first button reads "Main menu" and returns to the Welcome screen. */
    public static void addModule(Screen screen, int px, int py, int pw, Consumer<Button> register) {
        add(screen, px, py, pw, true, register);
    }

    /** The label of the first button: "Module menus" on the main screens, "Main menu" on a module screen. */
    static String firstLabel(boolean module, boolean compact) {
        if (module) return compact ? MAIN_MENU_COMPACT : MAIN_MENU;
        return compact ? COMPACT_LABELS[0] : LABELS[0];
    }

    private static void add(Screen screen, int px, int py, int pw, boolean module, Consumer<Button> register) {
        boolean[] on = shown();
        int x = leftEdge(px, pw);
        String[] labels = (compact(pw) ? COMPACT_LABELS : LABELS).clone();
        labels[0] = firstLabel(module, compact(pw));
        int[] widths = compact(pw) ? COMPACT_WIDTHS : WIDTHS;
        for (int i = 0; i < labels.length; i++) {
            if (!on[i]) continue;
            final int which = i;
            register.accept(Button.builder(Component.literal(labels[i]), b -> open(screen, which, module))
                    .bounds(x, py + 4, widths[i], H)
                    .build());
            x += widths[i] + GAP;
        }
    }

    private static void open(Screen from, int which, boolean module) {
        Minecraft mc = Minecraft.getInstance();
        if (which == 0) {
            mc.gui.setScreen(MainTabs.screen(module ? "welcome" : MainTabs.lastModule()));
            return;
        }
        mc.gui.setScreen(OPENERS[which].apply(from));
    }

    private MenuButtons() {}
}
