package com.drtheory.companion.platform.dialog;

import com.drtheory.companion.core.text.DialogStack;
import com.drtheory.companion.core.text.DrDialogs;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractStringWidget;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.dialog.DialogScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;
import net.minecraft.server.dialog.ConfirmationDialog;
import net.minecraft.server.dialog.Dialog;
import net.minecraft.server.dialog.action.CustomAll;
import net.minecraft.server.dialog.body.DialogBody;
import net.minecraft.server.dialog.body.PlainMessage;
import net.minecraft.world.item.ItemStack;

/**
 * The server dialog the player is looking at (the last one shown and not cleared), read the way {@link DrDialogs} describes: its title, the
 * picked item and every clickable with its click event, hover and {@link DrDialogs.Kind}. Set from the packet handler on the main thread.
 */
public final class DialogState {

    /**
     * One clickable piece of the dialog. {@code hoverRgb} is the colour of the hover's first text (-1 without one): DR colours a
     * skill-tree node's title by its state (dark green chosen or levelled, yellow available, purple or grey not).
     */
    public record Click(ClickEvent event, String hover, DrDialogs.Kind kind, String key, int hoverRgb) {
        public Click(ClickEvent event, String hover, DrDialogs.Kind kind, String key) {
            this(event, hover, kind, key, -1);
        }
    }

    /** The colour of the first non-blank text in {@code c}, -1 when it has none or no colour. */
    static int headRgb(Component c) {
        int[] rgb = {-2};
        c.visit(
                (Style style, String text) -> {
                    if (rgb[0] != -2 || text.isBlank()) return Optional.empty();
                    rgb[0] = style.getColor() == null ? -1 : style.getColor().getValue();
                    return Optional.of(Boolean.TRUE);
                },
                Style.EMPTY);
        return rgb[0] == -2 ? -1 : rgb[0];
    }

    /**
     * What was read from one dialog. {@code yesKey} is the {@code dr_click} of a confirmation dialog's confirm button (the Destroy Item
     * dialog), null for any other. {@code hovers} is the text of every hover in the body, clickable or not, in order and without
     * repeats (the Profile menu's stat tooltips).
     */
    public record Shown(
            String title,
            ItemStack item,
            List<Click> clicks,
            String visible,
            long seq,
            String yesKey,
            List<String> hovers,
            DialogCards.Content card) {
        public Shown(String title, ItemStack item, List<Click> clicks, String visible, long seq, String yesKey) {
            this(title, item, clicks, visible, seq, yesKey, List.of(), null);
        }

        public Click first(DrDialogs.Kind k) {
            for (Click c : clicks) if (c.kind() == k) return c;
            return null;
        }

        public DrDialogs.Kind kindOf(String key) {
            for (Click c : clicks) if (c.key() != null && c.key().equals(key)) return c.kind();
            return null;
        }
    }

    /** What the features do with a dialog the moment it is read, in registration order (the Enchanter's buffs, the augment roll cost). */
    private static final List<Consumer<Shown>> LISTENERS = new CopyOnWriteArrayList<>();

    /** Calls {@code listener} for every dialog that was read. */
    public static void onShown(Consumer<Shown> listener) {
        LISTENERS.add(listener);
    }

    /** How many dialog listeners are registered (the wiring test). */
    public static int listeners() {
        return LISTENERS.size();
    }

    private static volatile Shown current;
    private static long seq;

    public static Shown current() {
        return current;
    }

    public static void cleared() {
        current = null;
    }

    /** The server showed a dialog. */
    public static void shown(Dialog d) {
        try {
            current = read(d);
            Shown s = current;
            if (s != null) for (Consumer<Shown> l : LISTENERS) l.accept(s);
        } catch (RuntimeException e) {
            current = null;
        }
    }

    static Shown read(Dialog d) {
        List<Component> texts = new ArrayList<>();
        for (DialogBody b : d.common().body()) if (b instanceof PlainMessage pm) texts.add(pm.contents());
        return read(d.common().title().getString(), texts, yesKey(d), DialogCards.read(d, texts));
    }

    /** The {@code dr_click} of a confirmation dialog's confirm button, or null. */
    static String yesKey(Dialog d) {
        if (!(d instanceof ConfirmationDialog cd)) return null;
        return cd.yesButton()
                .action()
                .filter(a -> a instanceof CustomAll)
                .flatMap(a -> ((CustomAll) a).additions())
                .flatMap(t -> t.getString("dr_click"))
                .orElse(null);
    }

    /** A dialog's title and its text bodies, read (the part tests can build). */
    static Shown read(String rawTitle, List<Component> bodies) {
        return read(rawTitle, bodies, null);
    }

    private static boolean hasData(ItemStack st) {
        return !st.isEmpty() && st.get(DataComponents.CUSTOM_DATA) != null;
    }

    static Shown read(String rawTitle, List<Component> bodies, String yesKey) {
        return read(rawTitle, bodies, yesKey, null);
    }

    static boolean drAction(ClickEvent.Custom action) {
        return "dr:dialog".equals(action.id().toString())
                && DrDialogs.clickKey(action.payload().map(String::valueOf).orElse(null)) != null;
    }

    private static Shown read(String rawTitle, List<Component> bodies, String yesKey, DialogCards.Content card) {
        String title = rawTitle.trim();
        ItemStack[] item = {ItemStack.EMPTY};
        Map<String, Click> clicks = new LinkedHashMap<>();
        StringBuilder vis = new StringBuilder();
        Set<String> hovers = new LinkedHashSet<>();
        for (Component body : bodies) {
            body.visit(
                    (Style style, String text) -> {
                        vis.append(DrDialogs.visible(text));
                        HoverEvent h = style.getHoverEvent();
                        if (h instanceof HoverEvent.ShowText ht)
                            hovers.add(ht.value().getString());
                        if (h instanceof HoverEvent.ShowItem si && !hasData(item[0])) {
                            ItemStack st = si.item().create();
                            if (item[0].isEmpty() || hasData(st)) item[0] = st; // a DR item (with data) beats an icon
                        }
                        if (style.getClickEvent() instanceof ClickEvent.Custom c) {
                            String key = DrDialogs.clickKey(
                                    c.payload().map(String::valueOf).orElse(null));
                            String hover = h instanceof HoverEvent.ShowText st
                                    ? st.value().getString()
                                    : text;
                            clicks.putIfAbsent(
                                    key == null ? "?" + clicks.size() : key,
                                    new Click(
                                            c,
                                            hover,
                                            DrDialogs.kindOf(hover),
                                            key,
                                            h instanceof HoverEvent.ShowText st2 ? headRgb(st2.value()) : -1));
                        }
                        return Optional.empty();
                    },
                    Style.EMPTY);
        }
        return new Shown(
                title,
                item[0],
                List.copyOf(new ArrayList<>(clicks.values())),
                vis.toString(),
                ++seq,
                yesKey,
                List.copyOf(hovers),
                card);
    }

    /** The dialog shown on {@code s} when it is a DR dialog with one of the titles, else null. */
    public static Shown on(Screen s, Predicate<String> title) {
        Shown c = current;
        return s instanceof DialogScreen<?>
                        && c != null
                        && title.test(c.title())
                        && s.getTitle().getString().trim().equals(c.title())
                ? c
                : null;
    }

    /** Runs a clickable of the dialog on its screen, as a click on it would. */
    public static boolean run(Screen s, Click c) {
        if (!(s instanceof DialogScreen<?> ds) || c == null) return false;
        ds.runAction(Optional.of(c.event()));
        return true;
    }

    /** The left and right edge of the dialog's widgets (where the body is drawn), or null when it has none. */
    public static int[] bounds(Screen s) {
        int[] b = {Integer.MAX_VALUE, Integer.MIN_VALUE};
        walk(s.children(), b);
        return b[0] == Integer.MAX_VALUE ? null : b;
    }

    private static void walk(List<? extends GuiEventListener> l, int[] b) {
        for (var g : l) {
            if (g instanceof AbstractWidget w && w.getWidth() < 2000) {
                b[0] = Math.min(b[0], w.getX());
                b[1] = Math.max(b[1], w.getX() + w.getWidth());
            }
            if (g instanceof ContainerEventHandler c) walk(c.children(), b);
        }
    }

    /**
     * Where a helper box goes in a dialog: {@code {inputX, bottom, left, right}}, the left edge of its input box (-1 when it has none),
     * the lowest edge of everything above the buttons (the input box, else the body), and the left and right edge of all of it; null
     * when the screen has no such widget.
     */
    public static int[] below(Screen s) {
        int[] r = {-1, Integer.MIN_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE};
        belowWalk(s.children(), r);
        return r[1] == Integer.MIN_VALUE ? null : r;
    }

    private static void belowWalk(List<? extends GuiEventListener> l, int[] r) {
        for (var g : l) {
            if (g instanceof AbstractWidget w && w.getWidth() < 2000 && !(w instanceof AbstractButton)) {
                if (w instanceof EditBox && r[0] < 0) r[0] = w.getX();
                if (w.getHeight() > 20 || w instanceof EditBox || w.getY() > 40) {
                    r[1] = Math.max(r[1], w.getY() + w.getHeight());
                    r[2] = Math.min(r[2], w.getX());
                    r[3] = Math.max(r[3], w.getX() + w.getWidth());
                }
            }
            if (g instanceof ContainerEventHandler c) belowWalk(c.children(), r);
        }
    }

    /**
     * The free area under a dialog's action buttons: {@code {left, top, right, footerTop}}, the body's edges, the bottom of the
     * lowest button row that is not the footer (with two or more rows the last is the footer, e.g. "Close"; one row is all
     * actions) or of the body above, and the footer row's top (-1 when none); null when the dialog has no button.
     */
    public static int[] actionsBelow(Screen s) {
        int[] edge = bounds(s);
        if (edge == null) return null;
        java.util.TreeMap<Integer, Integer> rows = new java.util.TreeMap<>(); // button row y -> its bottom
        buttonRows(s.children(), rows);
        if (rows.isEmpty()) return null;
        int top = rows.size() > 1
                ? rows.lowerEntry(rows.lastKey()).getValue()
                : rows.lastEntry().getValue();
        int[] above = below(s);
        if (above != null) top = Math.max(top, above[1]);
        return new int[] {edge[0], top, edge[1], rows.size() > 1 ? rows.lastKey() : -1};
    }

    private static void buttonRows(List<? extends GuiEventListener> l, java.util.TreeMap<Integer, Integer> rows) {
        for (var g : l) {
            if (g instanceof AbstractButton w && !(w instanceof DialogPresets.PresetButton) && w.getWidth() < 2000)
                rows.merge(w.getY(), w.getY() + w.getHeight(), Math::max);
            if (g instanceof ContainerEventHandler c) buttonRows(c.children(), rows);
        }
    }

    /** Every widget the dialog screen shows (its layouts walked), the hidden ones left out. */
    public static List<AbstractWidget> widgets(Screen s) {
        List<AbstractWidget> out = new ArrayList<>();
        collect(s.children(), out);
        return out;
    }

    private static void collect(List<? extends GuiEventListener> l, List<AbstractWidget> out) {
        for (var g : l) {
            if (g instanceof AbstractWidget w && w.visible && w.getWidth() < 2000) out.add(w);
            if (g instanceof ContainerEventHandler c) collect(c.children(), out);
        }
    }

    /**
     * Pulls the dialog's button rows up under its content (the widgets that are not buttons) when they sit lower than {@code gap}
     * px under it, all rows by the same distance so their order is kept. Idempotent: it measures the content, not the old place.
     * Returns the distance moved up, 0 when nothing moved.
     */
    public static int pullButtonsUp(Screen s, int gap) {
        int[] above = below(s);
        List<AbstractButton> buttons = new ArrayList<>();
        for (AbstractWidget w : widgets(s))
            if (w instanceof AbstractButton b && !(w instanceof DialogPresets.PresetButton)) buttons.add(b);
        if (above == null || buttons.isEmpty()) return 0;
        int top = Integer.MAX_VALUE;
        for (AbstractButton b : buttons) top = Math.min(top, b.getY());
        int delta = top - (above[1] + gap);
        if (delta <= 0) return 0;
        for (AbstractButton b : buttons) b.setY(b.getY() - delta);
        return delta;
    }

    /**
     * Pulls the dialog's button rows up so the first of them is {@code gap} px under {@code contentBottom} (the lowest edge of what
     * the body really draws, not of its widget, which can be as tall as the screen), all rows by the same distance. Idempotent.
     * Returns the distance moved, 0 when nothing moved (the buttons are not lower than that).
     */
    public static int pullButtonsTo(Screen s, int contentBottom, int gap) {
        List<AbstractButton> buttons = new ArrayList<>();
        for (AbstractWidget w : widgets(s))
            if (w instanceof AbstractButton b && !(w instanceof DialogPresets.PresetButton)) buttons.add(b);
        if (buttons.isEmpty()) return 0;
        int top = Integer.MAX_VALUE;
        for (AbstractButton b : buttons) top = Math.min(top, b.getY());
        int delta = DialogStack.pullUp(top, contentBottom, gap);
        for (AbstractButton b : buttons) b.setY(b.getY() - delta);
        return delta;
    }

    /**
     * Stacks a compact dialog (title, body with its input, the preset row, the action buttons) into one small card in the middle of
     * the screen ({@link DialogStack}): as wide as its widest line, the title directly above the body, the input and the buttons
     * as wide as the card's inside. Positions and sizes are absolute, so it can run every frame. The screen's widgets are the
     * layout's: the title text, the body's scroll container and the footer buttons. Returns the card's frame
     * ({@code x, y, w, h}), or null (the preset buttons hidden) when the dialog is not made of those or the card does not fit the
     * screen; the dialog then keeps its own layout.
     */
    public static int[] compact(Screen s) {
        AbstractWidget title = null, body = null;
        List<AbstractButton> buttons = new ArrayList<>();
        List<DialogPresets.PresetButton> presets = new ArrayList<>();
        boolean known = true;
        for (GuiEventListener g : s.children()) {
            if (g instanceof DialogPresets.PresetButton p) {
                presets.add(p);
                continue;
            }
            if (!(g instanceof AbstractWidget w) || !w.visible) continue;
            if (w instanceof AbstractButton b) buttons.add(b);
            else if (w instanceof AbstractStringWidget && title == null) title = w;
            else if (w instanceof ContainerEventHandler && body == null) body = w;
            else known = false;
        }
        if (!known || title == null || body == null || buttons.isEmpty()) return hide(presets);
        List<AbstractWidget> leaves = new ArrayList<>();
        collect(((ContainerEventHandler) body).children(), leaves);
        if (leaves.isEmpty()) return hide(presets);
        var font = net.minecraft.client.Minecraft.getInstance().font;
        int top = Integer.MAX_VALUE, bottom = Integer.MIN_VALUE, content = textWidth(font, title);
        for (AbstractWidget w : leaves) {
            top = Math.min(top, w.getY());
            bottom = Math.max(bottom, w.getY() + w.getHeight());
            if (!(w instanceof EditBox)) content = DialogStack.contentWidth(content, textWidth(font, w));
        }
        int bw = 0, buttonsH = 0;
        for (AbstractButton b : buttons) {
            bw = Math.max(bw, font.width(b.getMessage()) + 16);
            buttonsH = Math.max(buttonsH, b.getHeight());
        }
        bw = Math.max(bw, 60);
        int buttonsW = bw * buttons.size() + 4 * (buttons.size() - 1);
        content = Math.max(content, buttonsW);
        int presetsW = DialogPresets.rowWidth(presets);
        content = Math.max(content, presetsW);
        int w = DialogStack.cardWidth(s.width, content), inner = w - 2 * DialogStack.PAD;
        DialogStack.Rows r = DialogStack.layout(
                s.height, title.getHeight(), bottom - top, presets.isEmpty() ? 0 : DialogPresets.HEIGHT, buttonsH);
        if (r == null) return hide(presets);
        for (DialogPresets.PresetButton p : presets) p.visible = true;
        int cx = s.width / 2;
        title.setPosition(cx - title.getWidth() / 2, r.titleY());
        body.setX(cx - inner / 2);
        body.setWidth(inner);
        body.setY(body.getY() + r.bodyY() - top);
        for (AbstractWidget l : leaves) {
            if (l instanceof EditBox) {
                int iw = DialogStack.inputWidth(inner);
                l.setWidth(iw);
                l.setX(cx - iw / 2);
            } else l.setX(cx - l.getWidth() / 2);
        }
        int x = cx - buttonsW / 2;
        for (AbstractButton b : buttons) {
            b.setWidth(bw);
            b.setPosition(x, r.buttonsY());
            x += bw + 4;
        }
        DialogPresets.place(presets, cx, r.presetsY(), inner);
        int[] frame = {cx - w / 2, r.top() - DialogStack.PAD, w, r.bottom() - r.top() + 2 * DialogStack.PAD};
        cardScreen = s;
        card = frame;
        return frame;
    }

    private static Screen cardScreen;
    private static int[] card;

    /** The frame {@code x, y, w, h} of {@code s}'s compact card as last laid out, or null when it has none (helper boxes dock to it). */
    public static int[] cardFrame(Screen s) {
        return s == cardScreen ? card : null;
    }

    /** The width of a widget's text (its widest line), not of the widget. */
    private static int textWidth(net.minecraft.client.gui.Font font, AbstractWidget w) {
        int m = 0;
        for (String line : w.getMessage().getString().split("\n")) m = Math.max(m, font.width(line));
        return m;
    }

    private static int[] hide(List<DialogPresets.PresetButton> presets) {
        card = null;
        for (DialogPresets.PresetButton p : presets) p.visible = false;
        return null;
    }

    private DialogState() {}
}
