package com.drtheory.companion.platform;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;

/**
 * What the mixins ask of the mod at the places they hook into the game. The mixins call only this class; the composition root installs
 * the answers (the HUD's slot overlay, the chat frame, the boss bar and nameplate policies ...). Until it does, every hook leaves the game as
 * it is.
 */
public final class GameHooks {

    /** Draws behind an inventory slot's item. */
    @FunctionalInterface
    public interface SlotDraw {
        void draw(GuiGraphicsExtractor g, ItemStack stack, int x, int y);
    }

    /** Draws the item tooltip of the DRT chat sections over the chat screen. */
    @FunctionalInterface
    public interface ChatTooltip {
        void draw(GuiGraphicsExtractor g, Font font, int mouseX, int mouseY);
    }

    /** The legacy-coded channel tag drawn in front of the typed text of the chat input (empty: none). */
    @FunctionalInterface
    public interface ChatInputTag {
        String of(String typed);
    }

    /** Draws the side panels of a screen after its content and before its tooltips. */
    @FunctionalInterface
    public interface ScreenPanels {
        void draw(Screen screen, GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick);
    }

    /** The movable, scalable frame of the vanilla chat: drawing is pushed and popped around it, the mouse is mapped back. */
    public interface ChatFrame {
        /** Before the chat draws: the box ({@code x}, {@code y}, {@code w}, {@code h}) it fills at the default place. */
        void push(GuiGraphicsExtractor g, int x, int y, int w, int h);

        /** The mouse x in the chat's own space. */
        int mouseX(int mouseX);

        /** The mouse y in the chat's own space. */
        int mouseY(int mouseY);

        /** After the chat drew. */
        void pop(GuiGraphicsExtractor g);
    }

    /** Whether vanilla's off-hand hotbar slot should see the off hand as empty. */
    @FunctionalInterface
    public interface OffhandPolicy {
        boolean hides(ItemStack offhand);
    }

    /** The boss bars vanilla should draw. */
    @FunctionalInterface
    public interface BarFilter {
        Collection<LerpingBossEvent> visible(Map<UUID, LerpingBossEvent> events, Collection<LerpingBossEvent> all);
    }

    /** The text vanilla lays out for a text display riding {@code vehicle} (null when it rides nothing). */
    @FunctionalInterface
    public interface NameplatePolicy {
        Component laidOut(Component text, Entity vehicle);
    }

    private static final List<SlotDraw> SLOT_DRAWS = new CopyOnWriteArrayList<>();

    private static final ScreenPanels NO_PANELS = (screen, g, mx, my, pt) -> {};
    private static final ChatTooltip NO_TOOLTIP = (g, font, mx, my) -> {};
    private static final ChatInputTag NO_INPUT_TAG = typed -> "";
    private static final OffhandPolicy NO_OFFHAND = off -> false;
    private static final BarFilter ALL_BARS = (events, all) -> all;
    private static final NameplatePolicy PLAIN_NAMEPLATE = (text, vehicle) -> text;

    private static volatile ChatTooltip chatTooltip = NO_TOOLTIP;
    private static volatile ChatInputTag chatInputTag = NO_INPUT_TAG;
    private static volatile ScreenPanels screenPanels = NO_PANELS;

    private static final ChatFrame NO_FRAME = new ChatFrame() {
        @Override
        public void push(GuiGraphicsExtractor g, int x, int y, int w, int h) {}

        @Override
        public int mouseX(int mouseX) {
            return mouseX;
        }

        @Override
        public int mouseY(int mouseY) {
            return mouseY;
        }

        @Override
        public void pop(GuiGraphicsExtractor g) {}
    };

    private static volatile ChatFrame chatFrame = NO_FRAME;
    private static volatile OffhandPolicy offhand = NO_OFFHAND;
    private static volatile BarFilter barFilter = ALL_BARS;
    private static volatile NameplatePolicy nameplate = PLAIN_NAMEPLATE;

    /** The hooks that are not the do-nothing default, in a fixed order (the wiring test). */
    public static List<String> installed() {
        List<String> out = new java.util.ArrayList<>();
        for (int i = 0; i < SLOT_DRAWS.size(); i++) out.add("slot" + i);
        if (chatTooltip != NO_TOOLTIP) out.add("chatTooltip");
        if (chatInputTag != NO_INPUT_TAG) out.add("chatInputTag");
        if (screenPanels != NO_PANELS) out.add("screenPanels");
        if (chatFrame != NO_FRAME) out.add("chatFrame");
        if (offhand != NO_OFFHAND) out.add("offhand");
        if (barFilter != ALL_BARS) out.add("barFilter");
        if (nameplate != PLAIN_NAMEPLATE) out.add("nameplate");
        return out;
    }

    /** Adds a slot drawer; they run in the order they were added. */
    public static void onSlot(SlotDraw draw) {
        SLOT_DRAWS.add(draw);
    }

    public static void chatTooltip(ChatTooltip t) {
        chatTooltip = t;
    }

    public static void chatInputTag(ChatInputTag t) {
        chatInputTag = t;
    }

    /** The channel tag for the chat input holding {@code typed}, legacy-coded; empty for none. */
    public static String chatInputTag(String typed) {
        return chatInputTag.of(typed);
    }

    public static void screenPanels(ScreenPanels p) {
        screenPanels = p;
    }

    /** A screen is about to draw its deferred elements (the item tooltips). */
    public static void screenPanels(Screen screen, GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        screenPanels.draw(screen, g, mouseX, mouseY, partialTick);
    }

    public static void chatFrame(ChatFrame f) {
        chatFrame = f;
    }

    public static void offhand(OffhandPolicy p) {
        offhand = p;
    }

    public static void barFilter(BarFilter f) {
        barFilter = f;
    }

    public static void nameplate(NameplatePolicy p) {
        nameplate = p;
    }

    /** An inventory slot is about to draw its item. */
    public static void slot(GuiGraphicsExtractor g, ItemStack stack, int x, int y) {
        for (SlotDraw d : SLOT_DRAWS) d.draw(g, stack, x, y);
    }

    public static void chatTooltip(GuiGraphicsExtractor g, Font font, int mouseX, int mouseY) {
        chatTooltip.draw(g, font, mouseX, mouseY);
    }

    public static ChatFrame chatFrame() {
        return chatFrame;
    }

    public static boolean hidesOffhand(ItemStack offhand) {
        return GameHooks.offhand.hides(offhand);
    }

    public static Collection<LerpingBossEvent> visibleBars(
            Map<UUID, LerpingBossEvent> events, Collection<LerpingBossEvent> all) {
        return barFilter.visible(events, all);
    }

    public static Component nameplate(Component text, Entity vehicle) {
        return nameplate.laidOut(text, vehicle);
    }

    private GameHooks() {}
}
