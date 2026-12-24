package com.drtheory.companion.platform;

import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.core.io.Guard;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;
import java.util.function.Supplier;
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

    /** How a server dialog is drawn: {@code backdrop} before its widgets, {@code overlay} after them (and before its tooltips). */
    public record DialogSkin(ScreenPanels backdrop, ScreenPanels overlay) {}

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

    /** The owner of a policy installed without one: the base, which always runs. */
    private static final Id CORE = Id.of("core");

    /** Who may run (the module host: a mixin cannot be switched off, so its policy is skipped instead). */
    private static volatile Predicate<Id> ownersRun = id -> true;

    private static final ChatTooltip NO_TOOLTIP = (g, font, mx, my) -> {};
    private static final ChatInputTag NO_INPUT_TAG = typed -> "";
    private static final OffhandPolicy NO_OFFHAND = off -> false;
    private static final BarFilter ALL_BARS = (events, all) -> all;
    private static final NameplatePolicy PLAIN_NAMEPLATE = (text, vehicle) -> text;

    private static volatile ChatTooltip chatTooltip = NO_TOOLTIP;
    private static volatile ChatInputTag chatInputTag = NO_INPUT_TAG;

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
    private static volatile boolean chatPushed;
    private static volatile OffhandPolicy offhand = NO_OFFHAND;
    private static volatile BarFilter barFilter = ALL_BARS;
    private static volatile NameplatePolicy nameplate = PLAIN_NAMEPLATE;

    /** The hooks that are not the do-nothing default, in a fixed order (the wiring test). */
    public static List<String> installed() {
        List<String> out = new java.util.ArrayList<>();
        if (chatTooltip != NO_TOOLTIP) out.add("chatTooltip");
        if (chatInputTag != NO_INPUT_TAG) out.add("chatInputTag");
        if (slotUi != NO_SLOT_UI) out.add("slotUi");
        if (chatFrame != NO_FRAME) out.add("chatFrame");
        if (offhand != NO_OFFHAND) out.add("offhand");
        if (barFilter != ALL_BARS) out.add("barFilter");
        if (nameplate != PLAIN_NAMEPLATE) out.add("nameplate");
        return out;
    }

    /** Forgets every panel {@code owner} installed (a module that goes away takes its policies with it). */
    public static void removeOwner(Id owner) {
        EXTRA_PANELS.removeIf(p -> p.owner().equals(owner));
    }

    /** Sets who may run: the policies of an owner it rejects are skipped (and run again when it accepts). */
    public static void ownersRun(Predicate<Id> runs) {
        ownersRun = runs;
    }

    /** Whether the module {@code owner} may run now (true when no host is installed or it does not know the id). */
    public static boolean ownerRuns(Id owner) {
        return ownersRun.test(owner);
    }

    public static void chatTooltip(ChatTooltip t) {
        chatTooltip = t;
    }

    public static void chatInputTag(ChatInputTag t) {
        chatInputTag(CORE, t);
    }

    /** As {@link #chatInputTag(ChatInputTag)}, owned by a module: empty while {@link #ownersRun} rejects {@code owner}. */
    public static void chatInputTag(Id owner, ChatInputTag t) {
        chatInputTag = typed -> ownersRun.test(owner) ? t.of(typed) : "";
    }

    /** The channel tag for the chat input holding {@code typed}, legacy-coded; empty for none. */
    public static String chatInputTag(String typed) {
        return call("chatInputTag", () -> chatInputTag.of(typed), () -> "");
    }

    /** Adds a panel layer a module draws after the core's own, skipped while {@link #ownersRun} rejects {@code owner}. */
    public static void screenPanels(Id owner, ScreenPanels p) {
        OwnedPanels entry = new OwnedPanels(owner, p);
        if (!EXTRA_PANELS.contains(entry)) EXTRA_PANELS.add(entry);
    }

    private record OwnedPanels(Id owner, ScreenPanels panels) {}

    private static final List<OwnedPanels> EXTRA_PANELS = new CopyOnWriteArrayList<>();

    /** A screen is about to draw its deferred elements (the item tooltips). */
    public static void screenPanels(Screen screen, GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        for (OwnedPanels p : EXTRA_PANELS)
            if (ownersRun.test(p.owner()))
                run("screenPanels", () -> p.panels().draw(screen, g, mouseX, mouseY, partialTick));
    }

    private static volatile DialogSkin dialogSkin;

    /** Sets how the server's dialog screens are drawn (the core's own, not owned by a module). */
    public static void dialogSkin(DialogSkin skin) {
        dialogSkin = skin;
    }

    /** A dialog screen is about to draw its widgets ({@code before}) or has drawn them. */
    public static void dialogSkin(Screen screen, boolean before, GuiGraphicsExtractor g, int mx, int my, float pt) {
        DialogSkin d = dialogSkin;
        if (d == null || !com.drtheory.companion.platform.dialog.DialogLook.inScope(screen.getClass())) return;
        run("dialogSkin", () -> (before ? d.backdrop() : d.overlay()).draw(screen, g, mx, my, pt));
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

    /** Draws the UI decorations of a slot: its index in the container, then where it sits. */
    @FunctionalInterface
    public interface SlotUi {
        void draw(GuiGraphicsExtractor g, ItemStack stack, int index, int x, int y);
    }

    private static final SlotUi NO_SLOT_UI = (g, stack, index, x, y) -> {};
    private static volatile SlotUi slotUi = NO_SLOT_UI;

    /** Installs the one drawer of slot decorations (the core's UI surfaces). */
    public static void slotUi(SlotUi d) {
        slotUi = d;
    }

    /** An inventory slot (number {@code index} of its container) is about to draw its item. */
    public static void slot(GuiGraphicsExtractor g, ItemStack stack, int index, int x, int y) {
        SlotUi d = slotUi;
        if (d != NO_SLOT_UI) run("slotUi", () -> d.draw(g, stack, index, x, y));
    }

    public static void chatTooltip(GuiGraphicsExtractor g, Font font, int mouseX, int mouseY) {
        run("chatTooltip", () -> chatTooltip.draw(g, font, mouseX, mouseY));
    }

    public static ChatFrame chatFrame() {
        return chatFrame;
    }

    public static boolean hidesOffhand(ItemStack offhand) {
        return call("offhand", () -> GameHooks.offhand.hides(offhand), () -> false);
    }

    public static Collection<LerpingBossEvent> visibleBars(
            Map<UUID, LerpingBossEvent> events, Collection<LerpingBossEvent> all) {
        return call("barFilter", () -> barFilter.visible(events, all), () -> all);
    }

    public static Component nameplate(Component text, Entity vehicle) {
        return call("nameplate", () -> nameplate.laidOut(text, vehicle), () -> text);
    }

    /**
     * Runs a hook that observes the game. A throw is logged and counted as {@code hook:<name>}; after three in a minute
     * the hook is off until the next disconnect, and the game carries on as vanilla.
     */
    public static void run(String name, Runnable body) {
        Guard.shared().run("hook:" + name, body);
    }

    /** Runs a hook that replaces or wraps a vanilla value: on a throw (or while it is off) the answer is {@code vanilla}'s. */
    public static <T> T call(String name, Supplier<T> body, Supplier<T> vanilla) {
        return Guard.shared().call("hook:" + name, body, vanilla);
    }

    /** Before the chat draws: pushes the frame around the box {@code box} computes; the matching pop only follows a push that worked. */
    public static void pushChat(Runnable pushing) {
        chatPushed = false;
        run("chatFrame", () -> {
            pushing.run();
            chatPushed = true;
        });
    }

    /** After the chat drew: pops the frame that {@link #pushChat} pushed. */
    public static void popChat(GuiGraphicsExtractor g) {
        if (!chatPushed) return;
        chatPushed = false;
        run("chatFrame", () -> chatFrame.pop(g));
    }

    /** The mouse x in the chat's own space; the real x when the frame fails. */
    public static int chatMouseX(int mouseX) {
        return call("chatFrame", () -> chatFrame.mouseX(mouseX), () -> mouseX);
    }

    /** The mouse y in the chat's own space; the real y when the frame fails. */
    public static int chatMouseY(int mouseY) {
        return call("chatFrame", () -> chatFrame.mouseY(mouseY), () -> mouseY);
    }

    private GameHooks() {}
}
