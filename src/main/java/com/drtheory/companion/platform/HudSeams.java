package com.drtheory.companion.platform;

import java.util.function.IntPredicate;
import java.util.function.UnaryOperator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * What the core's vanilla-HUD rules ({@code HudTable}) and the chat filter ask of the HUD module besides the parts it
 * replaces (those go through {@code ui().replaces}): the DRT action bar, the action-bar text left after the timers took
 * theirs, and the system-line kinds that become bars. The module binds them when it registers; until then the vanilla
 * HUD, the action-bar text and the chat lines stay as the game draws them.
 */
public final class HudSeams {

    /** The DRT action bar's layout: it replaces the vanilla hotbar (the module draws it as a contribution) and lifts the vanilla elements above its layout. */
    public interface Bottom {

        /** How far vanilla's held-item name, action-bar text and air bubbles move up to clear the frame row. */
        int vanillaLift(int guiHeight);

        /** The slot row's bounds {@code {x, y, w, h}} (off-hand slot excluded) on a screen of this size. */
        int[] hotbar(int guiWidth, int guiHeight);

        /** Whether the DRT mount HP bar replaces vanilla's mount hearts and jump bar for the current vehicle. */
        boolean riding(Minecraft mc);
    }

    private static volatile Bottom bottom;
    private static volatile UnaryOperator<String> actionBarText = raw -> raw;
    private static volatile IntPredicate hiddenKinds = kinds -> false;

    private HudSeams() {}

    /** Binds the action bar (called once, when the HUD module registers). */
    public static void bind(Bottom bar) {
        bottom = bar;
    }

    /** Binds the action-bar text reader. */
    public static void bindActionBar(UnaryOperator<String> actionBar) {
        actionBarText = actionBar;
    }

    /** Binds the test of the line kinds that leave the main chat for a bar. */
    public static void bindHiddenKinds(IntPredicate hidden) {
        hiddenKinds = hidden;
    }

    /** The lift of the vanilla elements above the DRT frame row (0 while the HUD module is absent). */
    public static int vanillaLift(GuiGraphicsExtractor g) {
        return vanillaLift(g.guiHeight());
    }

    /** As {@link #vanillaLift(GuiGraphicsExtractor)} for a screen of this scaled height. */
    public static int vanillaLift(int guiHeight) {
        Bottom b = bottom;
        return b == null ? 0 : b.vanillaLift(guiHeight);
    }

    /** The DRT slot row's bounds {@code {x, y, w, h}}, or null while the HUD module is absent. */
    public static int @org.jspecify.annotations.Nullable [] hotbar(int guiWidth, int guiHeight) {
        Bottom b = bottom;
        return b == null ? null : b.hotbar(guiWidth, guiHeight);
    }

    /** Whether the DRT mount HP bar is on while riding (false while the HUD module is absent). */
    public static boolean mountBar(Minecraft mc) {
        Bottom b = bottom;
        return b != null && b.riding(mc);
    }

    /** The action-bar text left once DRT's timers took their part ({@code raw} unchanged while the module is absent). */
    public static String actionBarText(String raw) {
        return actionBarText.apply(raw);
    }

    /** Whether a system line of these kinds leaves the main chat for a bar. */
    public static boolean hidesKinds(int kinds) {
        return hiddenKinds.test(kinds);
    }
}
