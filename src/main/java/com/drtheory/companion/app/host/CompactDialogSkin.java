package com.drtheory.companion.app.host;

import com.drtheory.companion.core.text.DialogStack;
import com.drtheory.companion.platform.dialog.DialogCards;
import com.drtheory.companion.platform.dialog.DialogState;
import com.drtheory.companion.ui.CoreTokens;
import com.drtheory.companion.ui.GuiPainter;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

/** Compact cards for a small confirmation or a selected replacement relic. */
final class CompactDialogSkin {
    private static final int PAD = DialogStack.PAD;
    private static final int MAX_WIDTH = 470;
    private static final int LINE = 11;
    private static final int BUTTON_GAP = 6;
    private static final int ICON = 32;
    private static final int ARROW = 24;
    private static final int RELIC_GAP = 4;
    private static final int MAX_CONFIRMATION_LINES = 7;

    private CompactDialogSkin() {}

    static boolean draw(Screen screen, DialogState.Shown shown, GuiGraphicsExtractor g, int mx, int my) {
        DialogCards.Content content = shown.card();
        if (content == null) return false;
        Font font = Minecraft.getInstance().font;
        List<AbstractWidget> widgets = DialogState.widgets(screen);
        List<AbstractButton> buttons = new ArrayList<>();
        if (content instanceof DialogCards.RelicSwap) {
            for (var child : screen.children()) if (child instanceof DialogCards.SwapButton swap) buttons.add(swap);
            if (buttons.isEmpty()) return false;
        }
        for (AbstractWidget widget : widgets)
            if (widget instanceof AbstractButton button && !(button instanceof DialogCards.SwapButton))
                buttons.add(button);
        if (buttons.size() != 2) return false;

        int buttonWidth = 60, buttonHeight = 0;
        for (AbstractButton button : buttons) {
            buttonWidth = Math.max(buttonWidth, font.width(button.getMessage()) + 16);
            buttonHeight = Math.max(buttonHeight, button.getHeight());
        }
        int buttonsWidth = buttonWidth * buttons.size() + BUTTON_GAP;
        Component title = Component.literal(shown.title());
        List<Component> paragraphs =
                content instanceof DialogCards.Confirmation confirm ? confirm.paragraphs() : List.of();
        int desired = Math.max(buttonsWidth, font.width(title));
        for (Component paragraph : paragraphs) desired = Math.max(desired, font.width(paragraph));
        if (content instanceof DialogCards.RelicSwap) desired = Math.max(desired, 240);

        int width = Math.min(MAX_WIDTH, DialogStack.cardWidth(screen.width, desired));
        int inner = width - 2 * PAD;
        if (inner < buttonsWidth) return false;
        List<FormattedCharSequence> header = font.split(title, inner);
        List<FormattedCharSequence> body = new ArrayList<>();
        for (Component paragraph : paragraphs) body.addAll(font.split(paragraph, inner));
        if (body.size() > MAX_CONFIRMATION_LINES) return false;

        List<FormattedCharSequence> equipped = List.of(), replacement = List.of();
        int bodyHeight = body.size() * LINE;
        if (content instanceof DialogCards.RelicSwap relic) {
            int side = (inner - ARROW) / 2;
            if (side < ICON) return false;
            equipped = font.split(relic.equipped().getHoverName(), side);
            replacement = font.split(relic.replacement().getHoverName(), side);
            bodyHeight = ICON + RELIC_GAP + Math.max(equipped.size(), replacement.size()) * LINE;
        }
        DialogStack.Rows r = DialogStack.layout(screen.height, header.size() * LINE, bodyHeight, 0, buttonHeight);
        if (r == null) return false;

        for (AbstractWidget widget : widgets) if (!(widget instanceof AbstractButton)) widget.visible = false;
        int buttonX = (screen.width - buttonsWidth) / 2;
        for (AbstractButton button : buttons) {
            button.visible = true;
            button.setWidth(buttonWidth);
            button.setPosition(buttonX, r.buttonsY());
            buttonX += buttonWidth + BUTTON_GAP;
        }

        GuiPainter p = new GuiPainter(g, font);
        int x = (screen.width - width) / 2, y = r.top() - PAD;
        int height = r.bottom() - r.top() + 2 * PAD;
        p.fill(x, y, width, height, CoreTokens.BG);
        p.outline(x, y, width, height, CoreTokens.SLATE_EDGE);
        p.fill(x + PAD, r.bodyY() - 3, inner, 1, CoreTokens.DIVIDER);
        lines(g, font, header, x + PAD, r.titleY(), inner, true);
        if (content instanceof DialogCards.RelicSwap relic) {
            int side = (inner - ARROW) / 2;
            int left = x + PAD, right = left + side + ARROW;
            relic(g, p, font, relic.equipped(), equipped, left, side, r.bodyY(), mx, my);
            relic(g, p, font, relic.replacement(), replacement, right, side, r.bodyY(), mx, my);
            Component arrow = Component.literal("→");
            p.text(arrow, left + side + (ARROW - p.width(arrow)) / 2, r.bodyY() + (ICON - LINE) / 2, CoreTokens.MUTED);
        } else {
            lines(g, font, body, x + PAD, r.bodyY(), inner, false);
        }
        return true;
    }

    private static void relic(
            GuiGraphicsExtractor g,
            GuiPainter p,
            Font font,
            ItemStack item,
            List<FormattedCharSequence> name,
            int x,
            int width,
            int y,
            int mx,
            int my) {
        int iconX = x + (width - ICON) / 2;
        p.fill(iconX, y, ICON, ICON, CoreTokens.FIELD);
        p.outline(iconX, y, ICON, ICON, CoreTokens.SLATE_EDGE);
        p.pushScale(iconX, y, 2);
        p.stack(item, iconX, y);
        p.popScale();
        lines(g, font, name, x, y + ICON + RELIC_GAP, width, true);
        if (mx >= x && mx < x + width && my >= y && my < y + ICON + RELIC_GAP + name.size() * LINE)
            p.stackTooltip(item, mx, my);
    }

    private static void lines(
            GuiGraphicsExtractor g,
            Font font,
            List<FormattedCharSequence> text,
            int x,
            int y,
            int width,
            boolean centered) {
        for (FormattedCharSequence line : text) {
            g.text(font, line, centered ? x + (width - font.width(line)) / 2 : x, y, CoreTokens.TEXT.argb(), false);
            y += LINE;
        }
    }
}
