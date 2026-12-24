package com.drtheory.companion.hud.chat;

import com.drtheory.companion.api.v0.ui.UiLayout;
import com.drtheory.companion.hud.HostLayout;
import com.drtheory.companion.hud.HudVisibility;
import java.util.function.IntSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;

/**
 * Where the bound host's layout puts a chat element (the vanilla chat and the DRT / EXP / Damage / Guild sections, which the core
 * still draws itself): each element draws between {@link #push} and {@link #pop}, translated by the player's offset (plus the shift
 * that keeps it on screen) and scaled around its top-left, and reports where it drew (before the offset) with {@link #bounds}.
 * With no host bound there is no layout and nothing is drawn.
 */
final class ChatPlace {

    private static IntSupplier guiWidth =
            () -> Minecraft.getInstance().getWindow().getGuiScaledWidth();
    private static IntSupplier guiHeight =
            () -> Minecraft.getInstance().getWindow().getGuiScaledHeight();

    /** A test fixes the GUI-scaled screen size; a non-positive size restores the window's. */
    static void useScreen(int w, int h) {
        guiWidth = w <= 0 ? () -> Minecraft.getInstance().getWindow().getGuiScaledWidth() : () -> w;
        guiHeight = h <= 0 ? () -> Minecraft.getInstance().getWindow().getGuiScaledHeight() : () -> h;
    }

    /** Where the element drew this frame (its own coordinates, before the offset). */
    static void bounds(String id, int x, int y, int w, int h) {
        HostLayout.get().reportBounds(id, x, y, w, h);
    }

    /** Offset, then scale around the element's top-left; an Only-chat element is drawn at zero size unless the chat or the editor is open. */
    static void push(GuiGraphicsExtractor g, String id) {
        g.pose().pushMatrix();
        UiLayout l = HostLayout.get();
        boolean chatOpen = Minecraft.getInstance().gui.screen() instanceof ChatScreen;
        if (!HostLayout.hosted() || !HudVisibility.of(l.mode(id)).shown(chatOpen, l.editing())) {
            g.pose().scale(0F, 0F);
            return;
        }
        l.settle(id, guiWidth.getAsInt(), guiHeight.getAsInt());
        int[] at = shift(id);
        g.pose().translate(at[0], at[1]);
        int pct = l.pct(id);
        int[] b = l.bounds(id);
        if (pct != 100 && b != null) {
            float s = pct / 100F;
            g.pose().translate(b[0], b[1]);
            g.pose().scale(s, s);
            g.pose().translate(-b[0], -b[1]);
        }
    }

    static void pop(GuiGraphicsExtractor g) {
        g.pose().popMatrix();
    }

    /** The translation of the element: its offset plus the shift that keeps it on screen (0 while it has not been drawn). */
    static int[] shift(String id) {
        UiLayout l = HostLayout.get();
        int[] rect = l.screenRect(id, guiWidth.getAsInt(), guiHeight.getAsInt());
        int[] b = l.bounds(id);
        if (rect == null || b == null) return new int[] {l.dx(id), l.dy(id)};
        return new int[] {rect[0] - b[0], rect[1] - b[1]};
    }

    /** Screen x -> the element's own (unmoved, unscaled) coordinates: chat hit-testing. */
    static double unX(String id, double mx) {
        int[] b = HostLayout.get().bounds(id);
        int x = b == null ? 0 : b[0];
        return (mx - shift(id)[0] - x) / scale(id) + x;
    }

    static double unY(String id, double my) {
        int[] b = HostLayout.get().bounds(id);
        int y = b == null ? 0 : b[1];
        return (my - shift(id)[1] - y) / scale(id) + y;
    }

    private static float scale(String id) {
        return HostLayout.get().pct(id) / 100F;
    }

    private ChatPlace() {}
}
