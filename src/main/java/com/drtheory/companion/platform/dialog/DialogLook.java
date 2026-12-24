package com.drtheory.companion.platform.dialog;

import com.drtheory.companion.platform.GameHooks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ActiveTextCollector;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.TextAlignment;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import org.jspecify.annotations.Nullable;

/**
 * The mod's look for the widgets of a server dialog: while a dialog screen draws (between the skin's backdrop and overlay), the
 * vanilla button and text field sprites ({@code widget/button}, {@code _highlighted}, {@code _disabled}, {@code widget/text_field},
 * {@code _highlighted}) are replaced by the skin's fill and edge, and a button's label is drawn in the text colour (the faint one
 * when disabled). Everything else the widget draws (its text, the cursor) stays on top. Render thread only.
 */
public final class DialogLook {

    /** What draws the replacements (the core's UI installs it). */
    public interface Skin {
        /** A button's face in screen space. */
        void button(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean hovered, boolean active);

        /** A text field's face in screen space. */
        void field(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean focused);

        /** The ARGB of a button's label ({@code active} or disabled). */
        int labelColour(boolean active);
    }

    private static volatile Skin skin;
    private static Screen current;
    private static java.util.function.Supplier<Screen> openScreen =
            () -> Minecraft.getInstance().gui.screen();

    private DialogLook() {}

    /** Installs what draws the replacements. */
    public static void skin(Skin s) {
        skin = s;
    }

    /** The package every screen of the mod lives under. */
    private static final String MOD_PACKAGE = "com.drtheory.companion.";

    /** Whether a screen class gets the mod's look: a server dialog, or any screen of the mod itself (never vanilla's own). */
    public static boolean inScope(Class<?> screen) {
        return net.minecraft.client.gui.screens.dialog.DialogScreen.class.isAssignableFrom(screen)
                || screen.getName().startsWith(MOD_PACKAGE);
    }

    /** A dialog screen starts drawing its widgets ({@code null}: the screen is not styled). */
    public static void begin(@Nullable Screen screen) {
        current = skin != null ? screen : null;
    }

    /** The dialog screen has drawn its widgets. */
    public static void end() {
        current = null;
    }

    /** Test hook: what the open screen is. */
    static void openScreenForTest(java.util.function.Supplier<Screen> open) {
        openScreen = open != null ? open : () -> Minecraft.getInstance().gui.screen();
    }

    /** Test hook: a frame starts for {@code s}. */
    static void beginForTest(Skin s, Screen screen) {
        skin = s;
        current = screen;
    }

    /** Whether a styled dialog is drawing its widgets now. */
    public static boolean active() {
        return current != null && openScreen.get() == current;
    }

    /** The sprite ids of the widgets this replaces. */
    static final String BUTTON = "widget/button",
            BUTTON_HOT = "widget/button_highlighted",
            BUTTON_OFF = "widget/button_disabled",
            FIELD = "widget/text_field",
            FIELD_HOT = "widget/text_field_highlighted";

    /** Whether a sprite blit of {@code sprite} is replaced by the skin's: true cancels it. */
    public static boolean replaceSprite(GuiGraphicsExtractor g, Identifier sprite, int x, int y, int w, int h) {
        if (!active() || !"minecraft".equals(sprite.getNamespace())) return false;
        Skin k = skin;
        String path = sprite.getPath();
        return switch (path) {
            case BUTTON, BUTTON_HOT, BUTTON_OFF ->
                GameHooks.call(
                        "dialogButton",
                        () -> {
                            k.button(g, x, y, w, h, path.equals(BUTTON_HOT), !path.equals(BUTTON_OFF));
                            return true;
                        },
                        () -> false);
            case FIELD, FIELD_HOT ->
                GameHooks.call(
                        "dialogField",
                        () -> {
                            k.field(g, x, y, w, h, path.equals(FIELD_HOT));
                            return true;
                        },
                        () -> false);
            default -> false;
        };
    }

    /**
     * The collector a button draws its label with: {@code real} when no styled dialog draws, else one that gives the label the
     * skin's text colour (an own colour in the label's style wins over the collector's default).
     */
    public static ActiveTextCollector label(ActiveTextCollector real, boolean active) {
        if (!active()) return real;
        Skin k = skin;
        int rgb = GameHooks.call("dialogLabel", () -> k.labelColour(active), () -> -1) & 0xFFFFFF;
        return new Coloured(real, rgb);
    }

    private record Coloured(ActiveTextCollector real, int rgb) implements ActiveTextCollector {
        @Override
        public Parameters defaultParameters() {
            return real.defaultParameters();
        }

        @Override
        public void defaultParameters(Parameters p) {
            real.defaultParameters(p);
        }

        @Override
        public void accept(TextAlignment alignment, int x, int y, Parameters p, FormattedCharSequence text) {
            real.accept(alignment, x, y, p, text);
        }

        @Override
        public void acceptScrolling(Component text, int a, int b, int c, int d, int e, Parameters p) {
            real.acceptScrolling(
                    text.copy().withStyle(s -> s.getColor() == null ? s.withColor(rgb) : s), a, b, c, d, e, p);
        }
    }
}
