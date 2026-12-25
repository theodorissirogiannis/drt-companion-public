package com.drtheory.companion.platform.dialog;

import com.drtheory.companion.core.text.DialogButtons;
import com.drtheory.companion.core.text.GlyphBounds;
import com.drtheory.companion.core.theme.TextTheme;
import com.drtheory.companion.platform.ContainerLook;
import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ActiveTextCollector;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.TextAlignment;
import net.minecraft.client.gui.components.AbstractStringWidget;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.MultiLineTextWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix3x2f;
import org.jspecify.annotations.Nullable;

/**
 * Where the glyphs of a DR dialog's body text are on screen. The body is a multi-line text widget; its lines are read by
 * letting it visit them with a collector that only records (nothing is drawn), then each line is cut into glyphs and measured with the font that draws it. {@link DialogButtons} turns the segments into buttons.
 */
public final class DialogText {

    /** One line of a body: the screen x its text starts at, the y of its top, and its segments. */
    public record Line(int left, int y, List<DialogButtons.Glyph> glyphs, List<Style> styles, DialogButtons.Clip clip) {
        public Line(int left, int y, List<DialogButtons.Glyph> glyphs, List<Style> styles) {
            this(left, y, glyphs, styles, DialogButtons.Clip.NONE);
        }
    }

    /** Whether any line of {@code lines} has the art of a DR button or item slot (a dialog the mod's buttons are drawn for). */
    public static boolean hasArt(List<Line> lines) {
        for (Line l : lines)
            for (DialogButtons.Glyph g : l.glyphs())
                if (g.menu()
                        && (DialogButtons.isArt(g.cp())
                                || DialogButtons.isSlotArt(g.cp())
                                || DialogButtons.isIconTab(g.cp()))) return true;
        return false;
    }

    /** The smallest distance between two lines of {@code lines} (the line pitch), or 0 for fewer than two. */
    public static int pitch(List<Line> lines) {
        int best = 0;
        for (Line a : lines)
            for (Line b : lines) {
                int d = b.y() - a.y();
                if (d > 0 && (best == 0 || d < best)) best = d;
            }
        return best;
    }

    /**
     * What each glyph of {@code line} really draws: the baked glyph's rectangle (it includes the font provider's ascent and height
     * shift, so the {@code menu_N} fonts, which are the same art shifted up or down, differ), read by preparing the glyph alone
     * at its pen and visiting the renderable. Null for a glyph that draws nothing.
     */
    public static DialogButtons.Drawn[] drawn(Font font, Line line) {
        DialogButtons.Drawn[] out = new DialogButtons.Drawn[line.glyphs().size()];
        int[] pens = DialogButtons.pens(line.glyphs());
        for (int i = 0; i < out.length; i++) {
            DialogButtons.Drawn[] one = new DialogButtons.Drawn[1];
            FormattedCharSequence cp = FormattedCharSequence.codepoint(
                    line.glyphs().get(i).cp(), line.styles().get(i));
            font.prepareText(cp, line.left() + pens[i], line.y(), -1, false, false, 0)
                    .visit(new Font.GlyphVisitor() {
                        @Override
                        public void acceptGlyph(net.minecraft.client.gui.font.TextRenderable.Styled g) {
                            one[0] = new DialogButtons.Drawn(g.left(), g.top(), g.right(), g.bottom());
                        }
                    });
            out[i] = one[0];
        }
        return out;
    }

    /**
     * Where a glyph of DR's art really is: the rectangle of its opaque pixels, the rectangle its whole cell is drawn at and, for an
     * icon tab, the texture of its icon without the frame ({@link GlyphArt#icon}); each null when unknown.
     */
    public record Art(
            DialogButtons.@Nullable Drawn opaque,
            DialogButtons.@Nullable Drawn cell,
            @Nullable Identifier icon) {
        static final Art NONE = new Art(null, null, null);
    }

    /**
     * The opaque rectangle, the cell and the icon texture of every glyph of {@code line} that is in a {@code dungeonrealms:menu*} font,
     * from the pixels of the glyph's bitmap ({@link GlyphArt}) placed where the glyph's cell is {@code drawn}; {@link Art#NONE}
     * for the others and when the bitmap cannot be read.
     */
    public static Art[] art(Line line, DialogButtons.Drawn[] drawn) {
        Art[] out = new Art[drawn.length];
        for (int i = 0; i < out.length; i++) {
            out[i] = Art.NONE;
            Identifier id = menuFont(line.styles().get(i));
            if (id == null || drawn[i] == null) continue;
            GlyphBounds b = GlyphArt.bounds(id, line.glyphs().get(i).cp());
            if (b == null || b.empty()) continue;
            int cp = line.glyphs().get(i).cp();
            out[i] = new Art(b.opaque(drawn[i]), drawn[i], DialogButtons.isIconTab(cp) ? GlyphArt.icon(id, cp) : null);
        }
        return out;
    }

    /** The opaque rectangles of {@code art} (null where unknown), the form {@link DialogButtons#frames} takes. */
    public static DialogButtons.Drawn[] opaque(Art[] art) {
        DialogButtons.Drawn[] out = new DialogButtons.Drawn[art.length];
        for (int i = 0; i < out.length; i++) out[i] = art[i].opaque();
        return out;
    }

    private static @Nullable Identifier menuFont(Style st) {
        return st.getFont() instanceof FontDescription.Resource r
                        && "dungeonrealms".equals(r.id().getNamespace())
                        && r.id().getPath().startsWith("menu")
                ? r.id()
                : null;
    }

    /** A line with where its glyphs are drawn and their art (what the buttons and the dialog's height are measured from). */
    public record Placed(Line line, DialogButtons.Drawn[] drawn, Art[] art) {}

    /** {@code lines} placed (each glyph measured once). */
    public static List<Placed> place(Font font, List<Line> lines) {
        List<Placed> out = new ArrayList<>();
        for (Line l : lines) {
            DialogButtons.Drawn[] d = drawn(font, l);
            out.add(new Placed(l, d, art(l, d)));
        }
        return out;
    }

    /** The lowest edge of what the placed lines draw (see {@link DialogButtons#bottom}), or {@code Integer.MIN_VALUE} for none. */
    public static int contentBottom(List<Placed> placed) {
        float b = Float.NEGATIVE_INFINITY;
        for (Placed p : placed) b = Math.max(b, DialogButtons.bottom(p.line().glyphs(), p.drawn(), opaque(p.art())));
        return b == Float.NEGATIVE_INFINITY ? Integer.MIN_VALUE : (int) Math.ceil(b);
    }

    private DialogText() {}

    /** Every line of every visible body text widget of {@code screen}. */
    public static List<Line> lines(Screen screen) {
        List<Line> out = new ArrayList<>();
        Font font = Minecraft.getInstance().font;
        for (AbstractWidget w : DialogState.widgets(screen)) {
            if (!(w instanceof MultiLineTextWidget t)) continue;
            t.visitLines(new Recorder(font, out, new DialogButtons.Clip(t.getX(), t.getX() + t.getWidth())));
        }
        return out;
    }

    private static final class Recorder implements ActiveTextCollector {
        private final Font font;
        private final List<Line> out;
        private final DialogButtons.Clip clip;
        private Parameters params = new Parameters(new Matrix3x2f());

        Recorder(Font font, List<Line> out, DialogButtons.Clip clip) {
            this.font = font;
            this.out = out;
            this.clip = clip;
        }

        @Override
        public Parameters defaultParameters() {
            return params;
        }

        @Override
        public void defaultParameters(Parameters p) {
            params = p;
        }

        @Override
        public void accept(TextAlignment alignment, int x, int y, Parameters p, FormattedCharSequence text) {
            out.add(new Line(
                    alignment.calculateLeft(x, font, text),
                    y,
                    segments(font::width, text),
                    chars(text).styles(),
                    clip));
        }

        @Override
        public void acceptScrolling(
                net.minecraft.network.chat.Component text, int a, int b, int c, int d, int e, Parameters p) {}
    }

    /** The code points and styles of one line, in order. */
    record Chars(List<Integer> cps, List<Style> styles) {}

    static Chars chars(FormattedCharSequence text) {
        Chars c = new Chars(new ArrayList<>(), new ArrayList<>());
        text.accept((index, style, cp) -> {
            c.cps().add(cp);
            c.styles().add(style);
            return true;
        });
        return c;
    }

    /** {@code text} as glyphs, each with the px its draw moves the pen (the spacers' advance may be negative). */
    static List<DialogButtons.Glyph> segments(ToIntFunction<FormattedCharSequence> width, FormattedCharSequence text) {
        Chars c = chars(text);
        List<DialogButtons.Glyph> out = new ArrayList<>();
        for (int i = 0; i < c.cps().size(); i++) {
            Style st = c.styles().get(i);
            String font =
                    st.getFont() instanceof FontDescription.Resource r && "dungeonrealms".equals(r.id().getNamespace())
                            ? r.id().getPath()
                            : "";
            out.add(new DialogButtons.Glyph(
                    c.cps().get(i),
                    width.applyAsInt(FormattedCharSequence.codepoint(c.cps().get(i), st)),
                    font.startsWith("menu"),
                    font.equals("item"),
                    st.getClickEvent() != null));
        }
        return out;
    }

    // ---- hiding the art of the buttons the mod draws itself ----

    private static volatile boolean hiding;
    private static volatile Screen hideOn;
    private static volatile int labelRgb, openLabelRgb, offLabelRgb;

    /**
     * While set (for the open {@code screen}), the art glyphs of the buttons of a dialog body are not drawn (the mod's buttons are
     * drawn under the text instead) and the label glyphs inside a button's box are drawn in {@code labelRgb} ({@code openLabelRgb}
     * for the open tab) so they read on the mod's fill; a null screen clears it.
     */
    public static void hideArt(@Nullable Screen screen, int labelRgb, int openLabelRgb, int offLabelRgb) {
        hiding = screen != null;
        hideOn = screen;
        DialogText.labelRgb = labelRgb & 0xFFFFFF;
        DialogText.openLabelRgb = openLabelRgb & 0xFFFFFF;
        DialogText.offLabelRgb = offLabelRgb & 0xFFFFFF;
    }

    /**
     * The collector a body widget draws with: when {@link #hideArt} is set and {@code widget} is a body text, one that draws each
     * line glyph by glyph at its measured place, leaving out the art of buttons; else {@code real}.
     */
    public static ActiveTextCollector drawing(AbstractWidget widget, ActiveTextCollector real) {
        ActiveTextCollector base = real;
        if (widget instanceof AbstractStringWidget && TextTheme.active() && DialogLook.active())
            base = new Themer(real, hiding);
        if (!hiding
                || !(widget instanceof MultiLineTextWidget)
                || Minecraft.getInstance().gui.screen() != hideOn) return base;
        return new Hider(Minecraft.getInstance().font, base);
    }

    // ---- the theme's text colours in a dialog ----

    /** Whether a run in {@code style} is drawn in the theme's colours (DR's own fonts, glyph art, are kept when {@code keepFonts}). */
    static boolean themable(Style style, boolean keepFonts) {
        FontDescription f = style.getFont();
        return !keepFonts || f == null || f.equals(FontDescription.DEFAULT);
    }

    /**
     * Whether {@code line} is one of DR's laid-out panels (the profile / L menu, the collection page…): its rows are runs in
     * DR's {@code text_N} fonts, which DR's pack draws in their own colours, plus its first row in the default font. Such a
     * line keeps every colour DR sends, so that first row reads like the others instead of taking the theme's colours.
     */
    static boolean drLaidOut(FormattedCharSequence line) {
        boolean[] found = new boolean[1];
        line.accept((index, style, cp) -> {
            FontDescription f = style.getFont();
            if (f instanceof FontDescription.Resource r
                    && r.id().getNamespace().equals("dungeonrealms")
                    && r.id().getPath().startsWith("text_")) {
                found[0] = true;
                return false;
            }
            return true;
        });
        return found[0];
    }

    /**
     * {@code text} with each run's colour mapped by {@link TextTheme#map}: the neutral colours (and a run without one, which draws
     * white) become the theme's text roles, other colours are darkened on a light theme. With {@code keepFonts} runs in a font of
     * DR's own (the art of the smith and Enchanter bodies) are left as they are.
     */
    static FormattedCharSequence themed(FormattedCharSequence text, boolean keepFonts) {
        if (drLaidOut(text)) return text;
        return sink -> {
            Style[] last = new Style[2];
            return text.accept((index, style, cp) -> {
                if (style != last[0]) {
                    last[0] = style;
                    last[1] = style;
                    if (themable(style, keepFonts)) {
                        TextColor c = style.getColor();
                        int from = c == null ? 0xFFFFFF : c.getValue() & 0xFFFFFF;
                        int to = TextTheme.map(from);
                        if (c != null || to != from) last[1] = style.withColor(to);
                    }
                }
                return sink.accept(index, last[1], cp);
            });
        };
    }

    private static final class Themer implements ActiveTextCollector {
        private final ActiveTextCollector real;
        private final boolean keepFonts;

        Themer(ActiveTextCollector real, boolean keepFonts) {
            this.real = real;
            this.keepFonts = keepFonts;
        }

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
            real.accept(alignment, x, y, p, themed(text, keepFonts));
        }

        @Override
        public void acceptScrolling(
                net.minecraft.network.chat.Component text, int a, int b, int c, int d, int e, Parameters p) {
            real.acceptScrolling(text, a, b, c, d, e, p);
        }
    }

    /**
     * The styles of a body line drawn as one piece (so every glyph keeps its font, place and size): the art of the buttons, the
     * item slots and the icon tabs marked hidden ({@link ContainerLook#HIDDEN_GLYPH}: the advance stays, nothing is drawn) and
     * the text glyphs inside a button's box recoloured (the icon tabs are only hidden when {@code hideIcons}: the mod draws them
     * itself from their bitmap, see {@link GlyphArt}). Null when the line has no art, which is then drawn as it is.
     */
    static Style @Nullable [] restyle(
            List<DialogButtons.Glyph> glyphs, Chars c, boolean hideIcons, int openRgb, int offRgb, int normalRgb) {
        DialogButtons.Found found = DialogButtons.find(glyphs);
        DialogButtons.Found slots = DialogButtons.findSlots(glyphs);
        DialogButtons.Icons icons = DialogButtons.findIcons(glyphs);
        if (!hideIcons) icons = new DialogButtons.Icons(List.of(), new boolean[glyphs.size()]);
        if (found.boxes().isEmpty() && slots.boxes().isEmpty() && icons.tabs().isEmpty()) return null;
        int[] pens = DialogButtons.pens(glyphs);
        Style[] out = new Style[glyphs.size()];
        for (int i = 0; i < out.length; i++) {
            int cp = c.cps().get(i);
            Style style = c.styles().get(i);
            out[i] = style;
            if (found.art()[i] || slots.art()[i] || icons.art()[i]) {
                out[i] = style.withInsertion(ContainerLook.HIDDEN_GLYPH);
                continue;
            }
            if (DialogButtons.isSpacer(cp) || glyphs.get(i).advance() <= 0) continue;
            for (DialogButtons.Box b : found.boxes()) {
                if (cp < 0xE000 && pens[i] >= b.x() && pens[i] < b.x() + b.w()) {
                    out[i] = style.withColor(b.open() ? openRgb : b.off() ? offRgb : normalRgb);
                    break;
                }
            }
        }
        return out;
    }

    private static final class Hider implements ActiveTextCollector {
        private final Font font;
        private final ActiveTextCollector real;

        Hider(Font font, ActiveTextCollector real) {
            this.font = font;
            this.real = real;
        }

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
            Chars c = chars(text);
            List<DialogButtons.Glyph> glyphs = segments(font::width, text);
            Style[] styles = restyle(glyphs, c, GlyphArt.usable(), openLabelRgb, offLabelRgb, labelRgb);
            if (styles == null) {
                real.accept(alignment, x, y, p, text);
                return;
            }
            int[] k = {0};
            real.accept(alignment, x, y, p, sink -> {
                k[0] = 0;
                return text.accept((index, style, cp) -> sink.accept(index, styles[k[0]++], cp));
            });
        }

        @Override
        public void acceptScrolling(
                net.minecraft.network.chat.Component text, int a, int b, int c, int d, int e, Parameters p) {
            real.acceptScrolling(text, a, b, c, d, e, p);
        }
    }
}
