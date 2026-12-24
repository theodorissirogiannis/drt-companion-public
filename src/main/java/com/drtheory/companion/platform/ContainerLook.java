package com.drtheory.companion.platform;

import com.drtheory.companion.core.domain.DrContainerLayout;
import com.drtheory.companion.core.domain.Tier;
import com.drtheory.companion.platform.mixin.AbstractContainerScreenAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;

/**
 * The decisions behind the restyled containers (setting "Restyle containers"): which screen is restyled, and the state of the
 * frame being drawn. A container is restyled when the setting is on and a skin is installed.
 * <p>
 * DR draws some screens (the bank, the collection bin, the consumables and merchant tabs) with resource-pack glyphs in the
 * <em>title</em>: {@code U+F200..U+F207} paint DR's light frame and dark slot grid over the vanilla texture. A restyled screen
 * does not draw those glyphs ({@link #hideArt}: the glyph keeps its advance, so the later glyphs and the name stay in place) and
 * draws the mod's panel, slot wells, the separator and the label colour. On the bank and merchant windows
 * ({@link DrContainerLayout}) the skin also draws the tabs and option buttons of row 0, and the tab markers and tier tab glyphs
 * ({@code U+F208, U+F209, U+F230..U+F23F}) are hidden too.
 * <p>
 * The mixins ask here: the render thread only, so the state is plain fields.
 */
public final class ContainerLook {

    /** Vanilla's label colour (0x404040), the one the skin replaces by the text colour while a restyled screen draws. */
    public static final int VANILLA_LABEL = 0xFF404040;

    /** What draws a restyled screen (the core's UI installs it). */
    public interface Skin {
        /** Draws the panel of {@code screen} (and for the player inventory its extra frames) in screen space. */
        void panel(Screen screen, GuiGraphicsExtractor g);

        /** Draws a slot well whose item box is at (x, y) of the screen's own space (its top-left corner is the screen's). */
        void well(GuiGraphicsExtractor g, int x, int y);

        /** A tab of row 0 whose item box is at (x, y): {@code rgb} is its colour (0 for the mod's own), {@code label} its text or null. */
        default void tab(GuiGraphicsExtractor g, int x, int y, boolean current, int rgb, String label) {}

        /** An option button of row 0 whose item box is at (x, y). */
        default void option(GuiGraphicsExtractor g, int x, int y) {}

        /** The colour of the title and label text. */
        int labelColour();
    }

    private static volatile Skin skin;
    private static Screen current;
    private static boolean painted;
    private static DrContainerLayout layout = DrContainerLayout.plain();
    private static java.util.function.BooleanSupplier enabled = () -> false;
    /** The open screen (tests replace it; the game's gui otherwise). */
    private static java.util.function.Supplier<Screen> openScreen =
            () -> Minecraft.getInstance().gui.screen();

    private ContainerLook() {}

    /** Installs what draws the restyled screens (the composition root). */
    public static void skin(Skin s) {
        skin = s;
    }

    /** Sets whether the restyle is on (the HUD module's setting while the module runs); off until a module installs it. */
    public static void enabled(java.util.function.BooleanSupplier on) {
        enabled = on != null ? on : () -> false;
    }

    /** Style marker (the insertion text) that tells {@code FontGlyphMixin} to draw a glyph invisibly with its advance. */
    public static final String HIDDEN_GLYPH = "drt:hidden-glyph";

    /** Whether {@code codePoint} is a piece of DR's container frame or slot grid ({@code U+F200..U+F207}). */
    public static boolean isArtGlyph(int codePoint) {
        return codePoint >= 0xF200 && codePoint <= 0xF207;
    }

    /**
     * Whether {@code codePoint} is any of DR's window art ({@code U+F200..U+F2FF}: frames, tab markers, slot frames, tier labels)
     * that the mod's own tabs, wells and tiles replace. The spacers ({@code U+F000..U+F0FF}) and the text are not.
     */
    public static boolean isTabGlyph(int codePoint) {
        return codePoint >= 0xF200 && codePoint <= 0xF2FF;
    }

    /** {@code text} with its frame and grid glyphs marked hidden: every code point and its style stay, so the advances do too. */
    public static FormattedCharSequence hideArtIn(FormattedCharSequence text) {
        return hideArtIn(text, false);
    }

    /** As {@link #hideArtIn(FormattedCharSequence)}, and with {@code tabs} (a painted DR layout) every glyph of {@link #isTabGlyph}. */
    public static FormattedCharSequence hideArtIn(FormattedCharSequence text, boolean tabs) {
        return sink -> text.accept((index, style, cp) -> sink.accept(
                index, isArtGlyph(cp) || (tabs && isTabGlyph(cp)) ? style.withInsertion(HIDDEN_GLYPH) : style, cp));
    }

    /** The text about to be drawn: while a restyled screen draws, without DR's frame and grid glyphs. */
    public static FormattedCharSequence hideArt(FormattedCharSequence text) {
        return active() && painted ? hideArtIn(text, layout.kind() != DrContainerLayout.Kind.PLAIN) : text;
    }

    /** Whether {@code s} is drawn in the mod's look (the setting, a skin, a container with a vanilla background). */
    public static boolean restyled(Screen s) {
        return skin != null
                && enabled.getAsBoolean()
                && s instanceof AbstractContainerScreen<?>
                && !(s instanceof CreativeModeInventoryScreen);
    }

    /** Whether the player inventory is drawn restyled now (its layout asks at the screen's init). */
    public static boolean restyledInventory() {
        return skin != null && enabled.getAsBoolean();
    }

    /** Test hook: what the open screen is. */
    static void openScreenForTest(java.util.function.Supplier<Screen> open) {
        openScreen = open != null ? open : () -> Minecraft.getInstance().gui.screen();
    }

    /** Test hook: a frame starts for {@code s} as if it were a restyled container. */
    static void beginForTest(Screen s) {
        current = s;
        painted = false;
        layout = layoutOf(s);
    }

    /** A container screen starts drawing a frame. */
    public static void begin(Screen s) {
        current = restyled(s) ? s : null;
        painted = false;
        layout = current != null ? layoutOf(s) : DrContainerLayout.plain();
    }

    /** DR's window layout of {@code s}: from the title art, and only for a 9x6 container (54 slots and the player's 36). */
    private static DrContainerLayout layoutOf(Screen s) {
        if (s instanceof AbstractContainerScreen<?> c
                && (c instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen
                        || c.getMenu() == null
                        || c.getMenu().slots.size() != DrContainerLayout.SLOTS + 36)) return DrContainerLayout.plain();
        return s.getTitle() == null
                ? DrContainerLayout.plain()
                : DrContainerLayout.of(s.getTitle().getString());
    }

    /**
     * Whether the container {@code s} (not yet drawn: the screen's init asks) is a DR window with an empty row 1 that the
     * restyle leaves out, see {@link DrContainerLayout#compactRows}.
     */
    public static boolean compactsRows(Screen s) {
        return restyled(s) && layoutOf(s).compactRows();
    }

    /** The layout of the restyled screen being drawn: plain outside a frame. */
    public static DrContainerLayout layout() {
        return layout;
    }

    /** The container screen has drawn its frame. */
    public static void end() {
        current = null;
        painted = false;
        layout = DrContainerLayout.plain();
    }

    /** Whether a restyled screen is drawing right now (and is the one open). */
    private static boolean active() {
        return current != null && openScreen.get() == current;
    }

    /**
     * A texture is about to be blitted: true cancels it. The vanilla container backgrounds ({@code textures/gui/container/...}) of a
     * restyled screen are replaced by the skin's panel, painted once at the first of them; when the skin fails the texture stays.
     */
    public static boolean replaceTexture(GuiGraphicsExtractor g, Identifier texture) {
        if (!active() || !texture.getPath().startsWith("textures/gui/container/")) return false;
        if (painted) return true;
        Screen s = current;
        Skin k = skin;
        boolean ok = GameHooks.call(
                "containerPanel",
                () -> {
                    k.panel(s, g);
                    return true;
                },
                () -> false);
        painted = ok;
        return ok;
    }

    /** A slot is about to draw: its well, tab or option button goes behind it, as the screen's layout says. */
    public static void slot(GuiGraphicsExtractor g, int index, boolean filled, int x, int y) {
        if (!active() || !painted) return;
        Skin k = skin;
        DrContainerLayout l = layout;
        GameHooks.run("containerWell", () -> {
            switch (l.role(index)) {
                case TAB -> {
                    Tier tier = l.slotTier(index);
                    boolean tiered = tier.number() > 0;
                    k.tab(
                            g,
                            x,
                            y,
                            l.currentSlot(index),
                            tiered ? tier.textRgb() : 0,
                            tiered ? Integer.toString(tier.number()) : null);
                }
                case OPTION -> k.option(g, x, y);
                case CELL -> {
                    if (l.well(index, filled)) k.well(g, x, y);
                }
                case NONE -> {}
            }
        });
    }

    /** The colour for a text drawn with {@code colour}: the skin's label colour in place of vanilla's while a restyled screen draws. */
    public static int label(int colour) {
        if (colour != VANILLA_LABEL || !active() || !painted) return colour;
        Skin k = skin;
        return GameHooks.call("containerLabel", k::labelColour, () -> colour);
    }

    /** The y (below the screen's top) where the player's own rows start, for the line that separates the sections; 0 for none. */
    public static int playerSectionY(Screen s) {
        if (!(s instanceof AbstractContainerScreen<?>)
                || s instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen) return 0;
        int y = ((AbstractContainerScreenAccessor) s).drt$inventoryLabelY();
        int h = ((AbstractContainerScreenAccessor) s).drt$imageHeight();
        return y > 12 && y < h - 40 ? y - 4 : 0;
    }
}
