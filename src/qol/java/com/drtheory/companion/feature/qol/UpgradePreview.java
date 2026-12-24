package com.drtheory.companion.feature.qol;

import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.api.v0.ui.UiAnchor;
import com.drtheory.companion.api.v0.ui.UiContribution;
import com.drtheory.companion.api.v0.ui.UiNode;
import com.drtheory.companion.api.v0.ui.UiSurface;
import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.platform.item.DrItem;
import com.drtheory.companion.platform.item.DrTags;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.tooltip.DefaultTooltipPositioner;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/**
 * Upgrade preview: while Shift is held over a weapon, armour piece or crossbow, three more tooltips are drawn on the right of
 * the item's own: the item one level higher, at +1 enchant (up to +8) and after an Orb of Chaos (+3, up to +9; not on a chaosed item), each with a header line over
 * it. The numbers are {@link UpgradeModel}'s. Off by default: Settings → Quality of Life → "Upgrade preview (hold Shift)".
 *
 * <p>The item tooltip event ({@link #onTooltip}) only notes the hovered item and its lines; the screen draws the previews
 * once per frame ({@link #draw}), after its content and before its own tooltip, so the item's own tooltip stays vanilla's
 * and sits where vanilla puts it. The stack is shrunk when it is taller than the screen.
 */
public final class UpgradePreview {

    /** A note older than this did not come from the frame being drawn (the tooltip event also fires for other readers). */
    private static final long FRESH_NANOS = 100_000_000L;

    static final Id ID = Id.of("qol", "upgrade_preview");

    private static final int PAD = 3, GAP = 6, SCREEN_MARGIN = 3;
    private static final int HEADER = 0xFFAA00;
    /** {@code dr:item_flags} bit of an item an Orb of Chaos was used on. */
    private static final int CHAOS_FLAG = 16;

    /** The hovered item: its tooltip lines before any other handler changed them, and the live list vanilla draws. */
    record Note(UpgradeModel.Gear gear, List<Component> raw, List<Component> live, Identifier style, long at) {}

    private static volatile Note note;

    /** The item tooltip being built; notes a gear item's lines for {@link #draw} when the setting is on and Shift is held. */
    public static void onTooltip(ItemStack stack, List<Component> lines, boolean shiftDown) {
        if (!shiftDown || !QolSettings.UPGRADE_PREVIEW.get() || stack == null || stack.isEmpty() || lines.isEmpty())
            return;
        String kind = UpgradeModel.kindOf(
                BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
        int level = DrItem.num(stack, DrTags.LEVEL, 0);
        if (kind == null || level < 1) return;
        List<String> text = new ArrayList<>();
        for (Component c : lines) text.add(c.getString());
        if (!UpgradeModel.hasBaseStat(text)) return;
        boolean chaosed = (DrItem.num(stack, DrTags.ITEM_FLAGS, 0) & CHAOS_FLAG) != 0;
        UpgradeModel.Gear gear = new UpgradeModel.Gear(
                kind, level, DrItem.rarity(stack), DrItem.num(stack, DrTags.ENCHANT_LEVEL, 0), chaosed);
        note = new Note(gear, List.copyOf(lines), lines, stack.get(DataComponents.TOOLTIP_STYLE), System.nanoTime());
    }

    /** Notes {@code n} as the hovered item (the tooltip event does it in the game). */
    static void put(Note n) {
        note = n;
    }

    /** The preview layer: a display-only frame layer of the container screens that draws {@link #draw} each frame. */
    public static UiContribution contribution() {
        return UiContribution.of(
                        ID,
                        UiSurface.SCREEN_SIDE,
                        UiAnchor.fill(),
                        0,
                        () -> QolSettings.UPGRADE_PREVIEW.get()
                                ? new UiNode.Canvas(
                                        "upgrade-preview",
                                        UiNode.Canvas.FRAME,
                                        UiNode.Canvas.FRAME,
                                        (p, w, h, pt) -> draw(p, mouseX(), mouseY()))
                                : null)
                .onScreens(s -> s instanceof AbstractContainerScreen<?>);
    }

    /** The mouse in the scaled coordinates of the frame. */
    private static int mouseX() {
        Minecraft mc = Minecraft.getInstance();
        return (int) mc.mouseHandler.getScaledXPos(mc.getWindow());
    }

    private static int mouseY() {
        Minecraft mc = Minecraft.getInstance();
        return (int) mc.mouseHandler.getScaledYPos(mc.getWindow());
    }

    /** Draws the previews of the item noted this frame, beside the item's own tooltip; nothing without a fresh note. */
    static void draw(Painter g, int mouseX, int mouseY) {
        Note n = note;
        if (n == null) return;
        note = null;
        if (System.nanoTime() - n.at() > FRESH_NANOS) return;
        List<List<Component>> tips = previews(n);
        if (tips.isEmpty()) return;
        int[] w = new int[tips.size()], h = new int[tips.size()];
        int stackW = 0, stackH = 0;
        for (int i = 0; i < tips.size(); i++) {
            w[i] = g.tooltipWidth(tips.get(i));
            h[i] = g.tooltipHeight(tips.get(i));
            stackW = Math.max(stackW, w[i] + 2 * PAD);
            stackH += h[i] + 2 * PAD + (i > 0 ? GAP : 0);
        }
        int sw = g.frameWidth(), sh = g.frameHeight();
        float scale = Math.min(1f, (sh - 2f * SCREEN_MARGIN) / stackH);
        float scaledW = stackW * scale, scaledH = stackH * scale;

        // The item's own tooltip is where vanilla puts it; the stack goes to its right, or to its left when there is no
        // room.
        int ow = g.tooltipWidth(n.live()), oh = g.tooltipHeight(n.live());
        var op = DefaultTooltipPositioner.INSTANCE.positionTooltip(sw, sh, mouseX, mouseY, ow, oh);
        float x = Math.max(op.x() + ow + PAD + GAP, mouseX + 12);
        if (x + scaledW > sw - SCREEN_MARGIN) {
            float left = op.x() - PAD - GAP - scaledW;
            x = left >= SCREEN_MARGIN ? left : Math.max(SCREEN_MARGIN, sw - SCREEN_MARGIN - scaledW);
        }
        float y = Math.max(SCREEN_MARGIN, Math.min(op.y() - PAD, sh - SCREEN_MARGIN - scaledH));

        g.pushPose();
        g.translate(x, y);
        g.scale(scale, scale);
        Id style = n.style() == null ? null : Id.parse(n.style().toString());
        int top = 0;
        for (int i = 0; i < tips.size(); i++) {
            g.tooltip(tips.get(i), PAD, top + PAD, style);
            top += h[i] + 2 * PAD + GAP;
        }
        g.popPose();
    }

    /**
     * The preview tooltips of a note, each starting with its header line: level +1 (not at the tier's last level), enchant +1
     * (not past +8) and the Orb of Chaos (+3 up to +9, not on an item already chaosed).
     */
    static List<List<Component>> previews(Note n) {
        List<String> text = new ArrayList<>();
        for (Component c : n.raw()) text.add(c.getString());
        List<List<Component>> out = new ArrayList<>();
        if (UpgradeModel.hasNextLevel(n.gear())) out.add(build(n, UpgradeModel.level(n.gear(), text)));
        if (UpgradeModel.hasNextEnchant(n.gear())) out.add(build(n, UpgradeModel.enchant(n.gear(), 1, text)));
        if (UpgradeModel.canChaos(n.gear())) out.add(build(n, UpgradeModel.chaos(n.gear(), text)));
        return out;
    }

    private static List<Component> build(Note n, UpgradeModel.Result r) {
        List<Component> out = new ArrayList<>();
        out.add(Component.literal(r.header())
                .withStyle(Style.EMPTY.withColor(HEADER).withBold(true)));
        List<Component> lines = new ArrayList<>();
        for (int i = 0; i < n.raw().size(); i++)
            lines.add(edited(n.raw().get(i), r.edits().get(i)));
        // The same roll-quality lines as the item's own tooltip.
        if (Settings.MODULE_HUD.get()) QualityRoll.onTooltip(lines);
        out.addAll(lines);
        return out;
    }

    /** The line with the edits applied, every changed piece in the style of the text it replaces. */
    static Component edited(Component line, List<UpgradeModel.Edit> edits) {
        if (edits.isEmpty()) return line;
        List<String> chars = new ArrayList<>();
        List<Style> styles = new ArrayList<>();
        line.visit(
                (style, s) -> {
                    for (int i = 0; i < s.length(); i++) {
                        chars.add(String.valueOf(s.charAt(i)));
                        styles.add(style);
                    }
                    return Optional.empty();
                },
                Style.EMPTY);
        List<UpgradeModel.Edit> sorted = new ArrayList<>(edits);
        sorted.sort((a, b) -> Integer.compare(a.start(), b.start()));
        StringBuilder text = new StringBuilder();
        List<Style> outStyles = new ArrayList<>();
        int pos = 0;
        for (UpgradeModel.Edit e : sorted) {
            if (e.start() < pos || e.end() > chars.size()) continue;
            for (; pos < e.start(); pos++) append(text, outStyles, chars.get(pos), styles.get(pos));
            Style st = styles.isEmpty() ? Style.EMPTY : styles.get(Math.min(e.start(), styles.size() - 1));
            append(text, outStyles, e.text(), st);
            pos = e.end();
        }
        for (; pos < chars.size(); pos++) append(text, outStyles, chars.get(pos), styles.get(pos));
        return runs(text.toString(), outStyles);
    }

    private static void append(StringBuilder text, List<Style> styles, String s, Style style) {
        text.append(s);
        for (int i = 0; i < s.length(); i++) styles.add(style);
    }

    /** The text as a component of one sibling per run of equal style. */
    private static Component runs(String text, List<Style> styles) {
        MutableComponent out = Component.empty();
        int from = 0;
        for (int i = 1; i <= text.length(); i++) {
            if (i < text.length() && styles.get(i).equals(styles.get(from))) continue;
            out.append(Component.literal(text.substring(from, i)).withStyle(styles.get(from)));
            from = i;
        }
        return out;
    }

    private UpgradePreview() {}
}
