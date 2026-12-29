package com.drtheory.companion.app.host;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.core.text.DialogButtons;
import com.drtheory.companion.core.text.DrDialogs;
import com.drtheory.companion.platform.dialog.DialogLook;
import com.drtheory.companion.platform.dialog.DialogState;
import com.drtheory.companion.platform.dialog.DialogText;
import com.drtheory.companion.ui.ContainerTokens;
import com.drtheory.companion.ui.CoreTokens;
import com.drtheory.companion.ui.DialogCard;
import com.drtheory.companion.ui.GuiPainter;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.dialog.DialogScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * How every server dialog is drawn: one framed panel behind the dialog's widgets, and its buttons and text fields in the mod's
 * edged look. The look is the vanilla widget sprites replaced while the dialog draws ({@link DialogLook}), so DR's widgets keep
 * their actions and their labels; the mod only supplies the faces; the text of the dialog (title, body, labels) is drawn in the
 * theme's text colours ({@link DialogText#drawing}). Special cases: Buy, Price and Withdraw Gems become one compact card in the
 * middle of the screen (title, body, input, the quick-amount buttons of Buy and Withdraw, and the action buttons close together,
 * {@link DialogState#compact}); the Enchanter gets its buttons pulled up under the content (the smiths keep theirs where they
 * are, because the Augment box sits in the room under the action button), Repair Item becomes a compact card, and the buttons of any DR menu drawn as glyph art in the
 * body text (smith and Enchanter tabs, profile tabs, shard rows, skill tree nodes; see {@link DialogButtons}) have the frame art left out and the mod's button drawn under their labels.
 */
public final class DialogSkin {

    private static final int PAD = 8;

    private DialogSkin() {}

    /** The skin the host installs on the game's dialog screens. */
    public static com.drtheory.companion.platform.GameHooks.DialogSkin hooks() {
        DialogLook.skin(new Faces());
        return new com.drtheory.companion.platform.GameHooks.DialogSkin(DialogSkin::backdrop, DialogSkin::overlay);
    }

    /** The faces of the replaced vanilla sprites. */
    private static final class Faces implements DialogLook.Skin {
        @Override
        public void button(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean hovered, boolean active) {
            GuiPainter p = new GuiPainter(g, Minecraft.getInstance().font);
            boolean hot = hovered && active;
            p.fill(x, y, w, h, hot ? CoreTokens.SLATE_HOVER : CoreTokens.FIELD);
            p.outline(x, y, w, h, hot ? CoreTokens.ACCENT : CoreTokens.SLATE_EDGE);
        }

        @Override
        public void field(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean focused) {
            GuiPainter p = new GuiPainter(g, Minecraft.getInstance().font);
            p.fill(x, y, w, h, CoreTokens.FIELD);
            p.outline(x, y, w, h, focused ? CoreTokens.ACCENT : CoreTokens.SLATE_EDGE);
        }

        @Override
        public int labelColour(boolean active) {
            return (active ? CoreTokens.TEXT : CoreTokens.FAINT).argb();
        }
    }

    static void backdrop(Screen screen, GuiGraphicsExtractor g, int mx, int my, float pt) {
        boolean dialog = screen instanceof DialogScreen<?>;
        DialogLook.begin(screen);
        if (!dialog) return;
        DialogState.Shown shown = DialogState.on(screen, t -> true);
        if (shown != null && CompactDialogSkin.draw(screen, shown, g, mx, my)) return;
        List<DialogText.Line> lines = DialogText.lines(screen);
        boolean art = DialogText.hasArt(lines);
        DialogText.hideArt(
                art ? screen : null, CoreTokens.TEXT.argb(), CoreTokens.TEXT.argb(), CoreTokens.FAINT.argb());
        for (AbstractWidget w : DialogState.widgets(screen))
            if (w instanceof EditBox e) {
                e.setTextColor(CoreTokens.TEXT.argb());
                e.setTextColorUneditable(CoreTokens.FAINT.argb());
            }
        GuiPainter p = new GuiPainter(g, Minecraft.getInstance().font);
        if (shown != null && DrDialogs.isRepair(shown.title())) {
            repairLayout(screen, shown);
            return;
        }
        if (shown != null && DrDialogs.isCompact(shown.title())) {
            int[] card = DialogState.compact(screen);
            if (card != null) {
                frame(p, card[0], card[1], card[2], card[3]);
                return;
            }
            DialogState.pullButtonsUp(screen, 10);
        }
        List<DialogText.Placed> placed = art ? DialogText.place(Minecraft.getInstance().font, lines) : List.of();
        int bodyBottom = Integer.MAX_VALUE;
        if (art && !(shown != null && DrDialogs.isSmith(shown.title()))) {
            int content = DialogText.contentBottom(placed);
            if (content != Integer.MIN_VALUE) {
                bodyBottom = content;
                DialogState.pullButtonsTo(screen, content, 10);
            }
        }
        if (bodyBottom == Integer.MAX_VALUE && shown != null && DrDialogs.isEnchanter(shown.title()))
            DialogState.pullButtonsUp(screen, 10);
        int[] box = box(screen, bodyBottom);
        if (box == null) return;
        frame(p, box[0] - PAD, box[1] - PAD, box[2] - box[0] + 2 * PAD, box[3] - box[1] + 2 * PAD);
        if (art) artButtons(placed, g, p, mx, my);
    }

    static void overlay(Screen screen, GuiGraphicsExtractor g, int mx, int my, float pt) {
        DialogLook.end();
        DialogText.hideArt(null, 0, 0, 0);
        DialogState.Shown shown = DialogState.on(screen, t -> true);
        if (shown == null || !DrDialogs.isRepair(shown.title())) return;
        card(screen, shown, new GuiPainter(g, Minecraft.getInstance().font));
    }

    /** Room the drawn box keeps round DR's art glyphs of a button when their bitmap is not known (the estimate). */
    private static final int BOX_PAD_X = 1, BOX_PAD_Y = 2;

    /**
     * The tabs and the Augment / Imprint / Remove buttons of the smiths and the Enchanter are glyph art in the body text (see
     * {@link DialogButtons}): the art is left out of the body's draw ({@link DialogText#hideArt}) and the mod's button is drawn
     * here, before the body, so DR's labels draw on top of it (in the text colour, the open tab's in the accent text colour). A
     * button is as big as DR's art really is (the union of its frame pieces' opaque pixels, {@link DialogText#art}), so what DR drew
     * over it sits inside. An icon tab (one glyph with its frame baked in) gets the same box and its glyph is drawn again here,
     * as the icon texture without DR's frame and fill, so DR's icon shows in the mod's button. Only drawn; the
     * click and the hover are DR's.
     */
    private static void artButtons(
            List<DialogText.Placed> placed, GuiGraphicsExtractor g, GuiPainter p, int mx, int my) {
        var font = Minecraft.getInstance().font;
        int pitch =
                DialogText.pitch(placed.stream().map(DialogText.Placed::line).toList());
        for (DialogText.Placed pl : placed) {
            DialogText.Line line = pl.line();
            DialogButtons.Found buttons = DialogButtons.find(line.glyphs());
            DialogButtons.Found slots = DialogButtons.findSlots(line.glyphs());
            DialogButtons.Icons icons = DialogButtons.findIcons(line.glyphs());
            if (buttons.boxes().isEmpty()
                    && slots.boxes().isEmpty()
                    && icons.tabs().isEmpty()) continue;
            DialogButtons.Drawn[] drawn = pl.drawn();
            int[] pens = DialogButtons.pens(line.glyphs());
            for (DialogButtons.Frame f : DialogButtons.frames(
                    line.glyphs(),
                    buttons,
                    drawn,
                    DialogText.opaque(pl.art()),
                    line.left(),
                    line.y() - BOX_PAD_Y,
                    p.lineHeight() + 2 * BOX_PAD_Y,
                    BOX_PAD_X,
                    pitch,
                    line.clip())) {
                boolean over = mx >= f.x() && mx < f.x() + f.w() && my >= f.y() && my < f.y() + f.h();
                if (f.box().off()) button(p, f, false, false, true);
                else button(p, f, f.box().open(), over, false);
            }
            for (DialogButtons.Frame f :
                    DialogButtons.slotFrames(line.glyphs(), slots, drawn, DialogText.opaque(pl.art()), line.clip())) {
                boolean over = mx >= f.x() && mx < f.x() + f.w() && my >= f.y() && my < f.y() + f.h();
                p.fill(f.x(), f.y(), f.w(), f.h(), ContainerTokens.WELL);
                p.outline(
                        f.x(),
                        f.y(),
                        f.w(),
                        f.h(),
                        f.box().open() || over ? CoreTokens.ACCENT : ContainerTokens.WELL_EDGE);
            }
            for (DialogButtons.IconTab t : icons.tabs()) iconTab(g, p, pl, t, pens[t.index()], mx, my);
        }
    }

    private static void button(GuiPainter p, DialogButtons.Frame f, boolean open, boolean over, boolean off) {
        if (off) {
            p.fill(f.x(), f.y(), f.w(), f.h(), CoreTokens.FIELD);
            p.outline(f.x(), f.y(), f.w(), f.h(), CoreTokens.SLATE_EDGE);
            return;
        }
        // The open (selected) button: the selection wash over the field and a two-pixel accent border, so DR's label
        // keeps the
        // text colour every other button has.
        p.fill(f.x(), f.y(), f.w(), f.h(), over && !open ? CoreTokens.SLATE_HOVER : CoreTokens.FIELD);
        if (open) {
            p.fill(f.x(), f.y(), f.w(), f.h(), CoreTokens.SEL);
            p.outline(f.x() + 1, f.y() + 1, f.w() - 2, f.h() - 2, CoreTokens.ACCENT);
        }
        p.outline(f.x(), f.y(), f.w(), f.h(), open || over ? CoreTokens.ACCENT : CoreTokens.SLATE_EDGE);
    }

    /** One icon tab: the mod's button at the glyph's opaque rectangle, then the icon texture ({@code GlyphArt.icon}) over it at the glyph's cell. */
    private static void iconTab(
            GuiGraphicsExtractor g,
            GuiPainter p,
            DialogText.Placed pl,
            DialogButtons.IconTab t,
            int pen,
            int mx,
            int my) {
        DialogText.Line line = pl.line();
        DialogText.Art art = pl.art()[t.index()];
        var seq = net.minecraft.util.FormattedCharSequence.codepoint(
                line.glyphs().get(t.index()).cp(), line.styles().get(t.index()));
        var font = Minecraft.getInstance().font;
        if (art.opaque() == null || art.cell() == null || art.icon() == null) { // bitmap unknown: DR's glyph as it is
            g.text(font, seq, line.left() + pen, line.y(), CoreTokens.WHITE.argb(), false);
            return;
        }
        int x = Math.max((int) Math.floor(art.opaque().left()), line.clip().left());
        int r = Math.min((int) Math.ceil(art.opaque().right()), line.clip().right());
        int y = (int) Math.floor(art.opaque().top());
        DialogButtons.Frame f = new DialogButtons.Frame(
                new DialogButtons.Box(0, 0, t.selected()),
                x,
                y,
                r - x,
                (int) Math.ceil(art.opaque().bottom()) - y);
        if (f.w() <= 0) return;
        boolean over = mx >= f.x() && mx < f.x() + f.w() && my >= f.y() && my < f.y() + f.h();
        button(p, f, t.selected(), over, false);
        DialogButtons.Drawn c = art.cell();
        int cx = Math.round(c.left()), cy = Math.round(c.top());
        g.blit(art.icon(), cx, cy, Math.round(c.right()), Math.round(c.bottom()), 0f, 1f, 0f, 1f);
    }

    /** The edges of what the dialog shows ({@code left, top, right, bottom}; a body widget counts down to {@code bodyBottom} only) kept on screen, or null when it shows nothing. */
    private static int @Nullable [] box(Screen screen, int bodyBottom) {
        int[] b = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
        for (AbstractWidget w : DialogState.widgets(screen)) {
            b[0] = Math.min(b[0], w.getX());
            b[1] = Math.min(b[1], w.getY());
            b[2] = Math.max(b[2], w.getX() + w.getWidth());
            int bottom = w.getY() + w.getHeight();
            b[3] = Math.max(b[3], w instanceof AbstractButton ? bottom : Math.min(bottom, bodyBottom));
        }
        if (b[0] == Integer.MAX_VALUE) return null;
        b[1] = Math.max(b[1], PAD + 2);
        b[3] = Math.min(b[3], screen.height - PAD - 2);
        return b[3] > b[1] ? b : null;
    }

    private static void frame(GuiPainter p, int x, int y, int w, int h) {
        p.fill(x, y, w, h, CoreTokens.BG);
        p.outline(x, y, w, h, CoreTokens.SLATE_EDGE);
    }

    // ---- the repair card ----

    private record Found(ItemStack stack, Component name) {}

    private static long foundSeq = -1;
    private static @Nullable Found found;

    /** The item DR names: the held one first, then the inventory; null when none reads the same. */
    private static @Nullable Found item(DialogState.Shown shown, DrDialogs.Repair repair) {
        if (foundSeq == shown.seq()) return found;
        foundSeq = shown.seq();
        found = null;
        var player = Minecraft.getInstance().player;
        if (player == null || repair == null) return null;
        List<ItemStack> stacks = new ArrayList<>();
        stacks.add(player.getMainHandItem());
        Inventory inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) stacks.add(inv.getItem(i));
        List<String> names = new ArrayList<>();
        for (ItemStack s : stacks) names.add(s.isEmpty() ? "" : s.getHoverName().getString());
        int i = DrDialogs.match(repair.item(), names);
        if (i >= 0) found = new Found(stacks.get(i), stacks.get(i).getHoverName());
        return found;
    }

    private static DialogCard cardOf(Screen screen, @Nullable Found f) {
        boolean bar = f != null && f.stack().isDamageableItem();
        GuiPainter p = new GuiPainter(null, Minecraft.getInstance().font);
        int label = 0;
        for (AbstractWidget w : DialogState.widgets(screen))
            if (w instanceof AbstractButton b) label = Math.max(label, p.width(b.getMessage()));
        int barText = f != null && bar ? p.width(Component.literal(durabilityText(f.stack()))) : 0;
        return DialogCard.of(screen.width, screen.height, bar, label, barText);
    }

    /** "1361 -> 2500 / 2500": the durability now, then the full one a repair gives. */
    private static String durabilityText(ItemStack s) {
        int max = s.getMaxDamage();
        return Math.max(0, max - s.getDamageValue()) + " \u2192 " + max + " / " + max;
    }

    /** Hides DR's text widgets and moves its two buttons under the card (each frame: DR's own layout resets them). */
    private static void repairLayout(Screen screen, DialogState.Shown shown) {
        DrDialogs.Repair r = DrDialogs.repair(shown.visible());
        DialogCard c = cardOf(screen, item(shown, r));
        List<AbstractButton> buttons = new ArrayList<>();
        for (AbstractWidget w : DialogState.widgets(screen)) {
            if (w instanceof AbstractButton b) buttons.add(b);
            else w.visible = false;
        }
        buttons.sort((a, b) -> Integer.compare(a.getX(), b.getX()));
        for (int i = 0; i < buttons.size() && i < 2; i++) {
            AbstractButton b = buttons.get(i);
            b.setWidth(c.buttonW());
            b.setHeight(c.buttonH());
            b.setPosition(i == 0 ? c.leftButtonX() : c.rightButtonX(), c.buttonY());
        }
    }

    private static void card(Screen screen, DialogState.Shown shown, GuiPainter p) {
        DrDialogs.Repair r = DrDialogs.repair(shown.visible());
        Found f = item(shown, r);
        DialogCard c = cardOf(screen, f);
        frame(p, c.x(), c.y(), c.w(), c.h());
        p.text(Component.literal(DrDialogs.REPAIR), c.x() + DialogCard.PAD, c.headerY(), CoreTokens.MUTED);
        p.fill(c.x() + DialogCard.PAD, c.headerY() + 11, c.w() - 2 * DialogCard.PAD, 1, CoreTokens.DIVIDER);
        p.fill(c.iconX() - 2, c.iconY() - 2, DialogCard.ICON + 4, DialogCard.ICON + 4, CoreTokens.FIELD);
        p.outline(c.iconX() - 2, c.iconY() - 2, DialogCard.ICON + 4, DialogCard.ICON + 4, CoreTokens.SLATE_EDGE);
        Component name = f != null ? f.name() : Component.literal(r != null ? r.item() : "");
        if (f != null) {
            p.pushScale(c.iconX() + 1, c.iconY() + 1, 2f);
            p.stack(f.stack(), c.iconX() + 1, c.iconY() + 1);
            p.popScale();
        }
        p.pushClip(c.nameX(), c.y(), c.x() + c.w() - c.nameX() - 4, c.h());
        p.text(name, c.nameX(), c.nameY(), CoreTokens.TEXT);
        p.popClip();
        if (f != null && f.stack().isDamageableItem()) durability(p, c, f.stack());
        if (r != null) {
            Component cost = Component.literal(r.gems() + (r.gems() == 1 ? " gem" : " gems"));
            p.text(cost, c.x() + (c.w() - p.width(cost)) / 2, c.costY(), CoreTokens.GREEN);
        }
    }

    /** The bar of the item's durability now and the full one it gets, with the numbers. */
    private static void durability(GuiPainter p, DialogCard c, ItemStack s) {
        int max = s.getMaxDamage();
        int now = Math.max(0, max - s.getDamageValue());
        double f = max <= 0 ? 1 : Math.min(1, (double) now / max);
        ColourToken col = f > 0.5 ? CoreTokens.GREEN : f > 0.2 ? CoreTokens.AMBER : CoreTokens.RED;
        p.fill(c.barX(), c.barY(), c.barW(), 4, CoreTokens.BLACK);
        p.fill(c.barX(), c.barY(), (int) Math.round(c.barW() * f), 4, col);
        p.text(Component.literal(durabilityText(s)), c.barX(), c.barY() + 7, CoreTokens.MUTED);
    }
}
