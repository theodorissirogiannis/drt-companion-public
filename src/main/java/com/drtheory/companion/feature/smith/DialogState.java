package com.drtheory.companion.feature.smith;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.dialog.DialogScreen;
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

    /** One clickable piece of the dialog. */
    public record Click(ClickEvent event, String hover, DrDialogs.Kind kind, String key) {}

    /**
     * What was read from one dialog. {@code yesKey} is the {@code dr_click} of a confirmation dialog's confirm button (the Destroy Item
     * dialog), null for any other.
     */
    public record Shown(String title, ItemStack item, List<Click> clicks, String visible, long seq, String yesKey) {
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
        return read(d.common().title().getString(), texts, yesKey(d));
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

    static Shown read(String rawTitle, List<Component> bodies, String yesKey) {
        String title = rawTitle.trim();
        ItemStack[] item = {ItemStack.EMPTY};
        Map<String, Click> clicks = new LinkedHashMap<>();
        StringBuilder vis = new StringBuilder();
        for (Component body : bodies) {
            body.visit(
                    (Style style, String text) -> {
                        vis.append(DrDialogs.visible(text));
                        HoverEvent h = style.getHoverEvent();
                        if (h instanceof HoverEvent.ShowItem si && item[0].isEmpty())
                            item[0] = si.item().create();
                        if (style.getClickEvent() instanceof ClickEvent.Custom c) {
                            String key = DrDialogs.clickKey(
                                    c.payload().map(String::valueOf).orElse(null));
                            String hover = h instanceof HoverEvent.ShowText st
                                    ? st.value().getString()
                                    : text;
                            clicks.putIfAbsent(
                                    key == null ? "?" + clicks.size() : key,
                                    new Click(c, hover, DrDialogs.kindOf(hover), key));
                        }
                        return Optional.empty();
                    },
                    Style.EMPTY);
        }
        return new Shown(title, item[0], List.copyOf(new ArrayList<>(clicks.values())), vis.toString(), ++seq, yesKey);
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

    private DialogState() {}
}
