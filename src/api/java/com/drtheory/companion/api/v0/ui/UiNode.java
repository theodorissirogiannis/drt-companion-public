package com.drtheory.companion.api.v0.ui;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.core.id.Id;
import java.util.List;
import java.util.function.DoubleSupplier;
import java.util.function.Supplier;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * The shared components a contribution is made of. A contribution's model is a tree of these; values that move between ticks
 * (a timer, a bar) are suppliers inside the nodes. Colours are {@link ColourToken}s only, never integers. Text is a
 * {@link Component} (a String factory exists for plain text). Experimental (API v0).
 */
public sealed interface UiNode {

    /** A framed block with an optional title; its children are laid out top to bottom. */
    record Panel(@Nullable Component title, List<UiNode> children, boolean bare) implements UiNode {
        public Panel {
            children = List.copyOf(children);
        }

        /** A framed panel. */
        public Panel(@Nullable Component title, List<UiNode> children) {
            this(title, children, false);
        }

        /** A column with no frame and no padding, for the half of a {@link Split} inside a framed panel. */
        public static Panel bare(List<UiNode> children) {
            return new Panel(null, children, true);
        }
    }

    /** A heading line. */
    record Title(Component text) implements UiNode {
        public static Title of(String text) {
            return new Title(Component.literal(text));
        }
    }

    /** A row with text on the left and on the right; a null token is the host's default text colour. */
    record Line(
            Supplier<Component> left,
            Supplier<Component> right,
            @Nullable ColourToken leftToken,
            @Nullable ColourToken rightToken)
            implements UiNode {
        /** A fixed row. */
        public static Line of(String left, String right) {
            Component l = Component.literal(left);
            Component r = Component.literal(right);
            return new Line(() -> l, () -> r, null, null);
        }
    }

    /** A bar filled to {@code fraction()} (0 to 1) in {@code token}, with an optional label. */
    record Bar(
            DoubleSupplier fraction,
            ColourToken token,
            @Nullable Supplier<Component> label) implements UiNode {}

    /** An item (its registry id) or a texture (its id, drawn at {@code size} pixels square). */
    record Icon(Id id, boolean item, int size) implements UiNode {
        public static Icon item(Id item) {
            return new Icon(item, true, 16);
        }

        public static Icon texture(Id texture, int size) {
            return new Icon(texture, false, size);
        }
    }

    /**
     * Children in {@code columns} columns, row by row. The cells of a plain grid share the width equally, and a button or choice in one fills its cell; in a {@code packed} grid each
     * child keeps its natural width and the rows are packed to the left (a row of filters, not a table).
     */
    record Grid(int columns, List<UiNode> children, boolean packed) implements UiNode {
        public Grid {
            if (columns < 1) throw new IllegalArgumentException("columns < 1");
            children = List.copyOf(children);
        }

        /** A grid whose cells share the width equally. */
        public Grid(int columns, List<UiNode> children) {
            this(columns, children, false);
        }

        /** A grid whose children keep their natural widths, packed to the left. */
        public static Grid packed(int columns, List<UiNode> children) {
            return new Grid(columns, children, true);
        }
    }

    /** A text input, named {@code key} for {@link UiInput}; the host shows {@code state.text()} and calls {@code state.set} when it changes. */
    record Field(String key, FieldState state, @Nullable Component hint) implements UiNode {
        /** A field with no hint. */
        public Field(String key, FieldState state) {
            this(key, state, null);
        }

        /** The same field showing {@code hint} (faint) while it is empty and not focused. */
        public Field withHint(Component hint) {
            return new Field(key, state, hint);
        }
    }

    /** The text a {@link Field} edits. */
    interface FieldState {
        String text();

        void set(String text);
    }

    /** A button, named {@code key} for {@link UiInput}; {@code tooltip} (may be null) shows while the mouse is over it. */
    record Button(String key, Component label, @Nullable Component tooltip) implements UiNode {
        public Button(String key, Component label) {
            this(key, label, null);
        }

        /** This button with a tooltip. */
        public Button withTooltip(Component text) {
            return new Button(key, label, text);
        }
    }

    /**
     * A dropdown, named {@code key} for {@link UiInput}: the host draws it as a button showing the {@code label} and the selected option
     * ({@code selected} is an index into {@code options}, or -1 for none). A click opens the option list above everything else on the
     * screen; picking an option calls {@link UiInput#choose} with {@code key} and the option's index. Escape or a click outside closes
     * only the list.
     */
    record Choice(String key, Component label, List<Component> options, int selected) implements UiNode {
        public Choice {
            options = List.copyOf(options);
            if (selected < -1 || selected >= options.size())
                throw new IllegalArgumentException("selected out of range");
        }
    }

    /** Empty space {@code height} pixels high. */
    record Spacer(int height) implements UiNode {}

    /**
     * A region the host sizes ({@code width x height}), places, clips and moves, and the owner draws into with a
     * {@link Painter}. Its clicks, drags and scrolls reach the contribution's {@link UiInput} under {@code key}, in canvas-local coordinates.
     */
    record Canvas(String key, int width, int height, CanvasDraw draw) implements UiNode {

        /** As {@code width} or {@code height}: the frame's own size (a canvas over the whole screen, see {@link UiAnchor#fill}). */
        public static final int FRAME = -1;

        /**
         * As {@code width}: the width the parent gives it (a canvas in a {@link Scroll} or a column fills it). As {@code height}: the height
         * the parent gives it, for a canvas that is the whole body of a SCREEN contribution (the map).
         */
        public static final int FILL = -2;
    }

    /** The root of a SCREEN contribution's tree: the {@link UiScreenModel} the host draws as a full screen (see {@link UiContribution#screen}). */
    record ScreenRoot(UiScreenModel screen) implements UiNode {}

    /** Two columns: {@code left} {@code leftWidth} pixels wide, {@code right} the rest. Both fill the height they are given. */
    record Split(UiNode left, int leftWidth, UiNode right) implements UiNode {}

    /**
     * Two rows: {@code header} at the height it needs (a search field, a row of buttons), {@code body} in the rest of the height it is given
     * (usually a {@link ListView}, a {@link Scroll} or a {@link Split}, which fill the height they are given).
     */
    record Stack(UiNode header, UiNode body) implements UiNode {}

    /**
     * A vertical list of rows, each {@code rowHeight} pixels high, that the host clips and scrolls (wheel, draggable bar).
     * The selected row is highlighted; a click on a row reaches {@link UiInput#click} under its row key. The scroll offset
     * is the host's, kept per screen and {@code key} across model rebuilds. When no field has focus and the screen's
     * {@link UiInput#key} returned false, Up and Down move the selection of the screen body's first list: the host acts as if the next or
     * previous row were clicked ({@link UiInput#click} under its row key) and scrolls that row into view. Down from no selection picks row 0.
     */
    record ListView(String key, List<Row> rows, int selected, int rowHeight) implements UiNode {
        public ListView {
            rows = List.copyOf(rows);
            if (rowHeight < 1) throw new IllegalArgumentException("rowHeight < 1");
        }

        /** One row: its key and what it shows. */
        public record Row(String key, UiNode content) {}
    }

    /** A region that fills the height it is given and scrolls its {@code child} vertically (wheel, draggable bar); the offset is the host's, kept per screen and {@code key}. */
    record Scroll(String key, UiNode child) implements UiNode {}
}
