package com.drtheory.companion.platform.dialog;

import com.drtheory.companion.core.text.DrDialogs;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.server.dialog.ConfirmationDialog;
import net.minecraft.server.dialog.Dialog;
import net.minecraft.server.dialog.NoticeDialog;
import net.minecraft.server.dialog.body.PlainMessage;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** The server content that can be shown in a small card without losing any of its actions. */
public final class DialogCards {
    public sealed interface Content permits Confirmation, RelicSwap {}

    public record Confirmation(List<Component> paragraphs) implements Content {}

    public record RelicSwap(ItemStack equipped, ItemStack replacement, ClickEvent.Custom action) implements Content {}

    private static final String RELIC_TITLE = "Trinkets > Relic";
    private static final int MAX_PARAGRAPHS = 4;
    private static final int MAX_TEXT = 400;

    private DialogCards() {}

    static @Nullable Content read(Dialog dialog, List<Component> bodies) {
        if (!dialog.common().inputs().isEmpty()
                || bodies.size() != dialog.common().body().size()) return null;
        String title = dialog.common().title().getString().strip();
        if (dialog instanceof NoticeDialog && RELIC_TITLE.equals(title) && bodies.size() == 1)
            return relic(bodies.getFirst());
        if (dialog instanceof ConfirmationDialog
                && dialog.common().body().stream().allMatch(PlainMessage.class::isInstance))
            return confirmation(title, bodies);
        return null;
    }

    /** Keep styled prose, excluding server art and the duplicate title. Leave interactive bodies on the normal layout. */
    static @Nullable Confirmation confirmation(String title, List<Component> bodies) {
        List<Component> paragraphs = new ArrayList<>();
        for (Component body : bodies) {
            List<MutableComponent> lines = new ArrayList<>();
            lines.add(Component.empty());
            Optional<Boolean> interactive = body.visit(
                    (style, text) -> {
                        if (style.getClickEvent() != null || style.getHoverEvent() != null) return Optional.of(true);
                        String[] parts = DrDialogs.visible(text).split("\n", -1);
                        for (int i = 0; i < parts.length; i++) {
                            if (i > 0) lines.add(Component.empty());
                            if (!parts[i].isEmpty())
                                lines.getLast()
                                        .append(Component.literal(parts[i])
                                                .withStyle(style.withFont(FontDescription.DEFAULT)));
                        }
                        return Optional.empty();
                    },
                    Style.EMPTY);
            if (interactive.isPresent()) return null;
            for (Component line : lines) {
                String text = line.getString().strip();
                if (!text.isEmpty() && !text.equals(title)) paragraphs.add(line);
            }
        }
        int size =
                paragraphs.stream().mapToInt(line -> line.getString().length()).sum();
        return paragraphs.isEmpty() || paragraphs.size() > MAX_PARAGRAPHS || size > MAX_TEXT
                ? null
                : new Confirmation(List.copyOf(paragraphs));
    }

    /** Match the displayed selection, using the two item hovers and the visible Swap control. */
    static @Nullable RelicSwap relic(Component body) {
        RelicSelection selection = new RelicSelection();
        return body.visit(selection::visit, Style.EMPTY).orElse(null);
    }

    private static final class RelicSelection {
        private ItemStack equipped = ItemStack.EMPTY;
        private ItemStack replacement = ItemStack.EMPTY;
        private boolean equippedSection, inventorySection;

        Optional<RelicSwap> visit(Style style, String text) {
            String label = DrDialogs.plain(text).strip();
            if (label.equals("Equipped")) equippedSection = true;
            if (label.equals("Relics in your inventory")) inventorySection = true;
            if (equippedSection && style.getHoverEvent() instanceof HoverEvent.ShowItem hover) {
                ItemStack stack = hover.item().create();
                if (DrDialogs.plain(stack.getHoverName().getString()).startsWith("Relic of ")) {
                    if (inventorySection) replacement = stack;
                    else equipped = stack;
                }
            }
            if (label.equals("Swap")
                    && inventorySection
                    && !equipped.isEmpty()
                    && !replacement.isEmpty()
                    && style.getClickEvent() instanceof ClickEvent.Custom action
                    && DialogState.drAction(action)) return Optional.of(new RelicSwap(equipped, replacement, action));
            return Optional.empty();
        }
    }

    /** Register the inline server Swap action as a focusable button on the existing dialog. */
    public static void sync(Screen screen, Consumer<SwapButton> add) {
        DialogState.Shown shown = DialogState.on(screen, RELIC_TITLE::equals);
        if (shown == null || !(shown.card() instanceof RelicSwap swap)) return;
        if (screen.children().stream().anyMatch(SwapButton.class::isInstance)) return;
        add.accept(new SwapButton(screen, shown.seq(), swap));
    }

    /** The compact card positions this button beside the server's original Back button. */
    public static final class SwapButton extends Button.Plain {
        private SwapButton(Screen screen, long seq, RelicSwap swap) {
            super(
                    0,
                    0,
                    60,
                    20,
                    Component.literal("Swap"),
                    b -> {
                        DialogState.Shown shown = DialogState.on(screen, RELIC_TITLE::equals);
                        if (shown != null && shown.seq() == seq)
                            DialogState.run(
                                    screen, new DialogState.Click(swap.action(), "Swap", DrDialogs.Kind.OTHER, null));
                    },
                    DEFAULT_NARRATION);
            visible = false;
        }
    }
}
