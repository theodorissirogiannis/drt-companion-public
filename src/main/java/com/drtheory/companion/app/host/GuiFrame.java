package com.drtheory.companion.app.host;

import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.api.v0.ui.UiFrame;
import com.drtheory.companion.api.v0.ui.VanillaPart;
import com.drtheory.companion.app.HudTable;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.platform.HudSeams;
import com.drtheory.companion.platform.Screens;
import com.drtheory.companion.ui.GuiPainter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import org.jspecify.annotations.Nullable;

/** What the core hands a UI host for one call: a painter over the frame's graphics and the screen's numbers. */
record GuiFrame(
        Painter painter,
        int width,
        int height,
        int mouseX,
        int mouseY,
        float partialTick,
        @Nullable Screen screen,
        int containerX,
        int containerY,
        int containerWidth,
        int containerHeight)
        implements UiFrame {

    @Override
    public int hudMargin() {
        return com.drtheory.companion.core.config.Settings.HUD_MARGIN.get();
    }

    @Override
    public boolean editing() {
        return com.drtheory.companion.hud.HostLayout.get().editing();
    }

    @Override
    public double @Nullable [] project(double x, double y, double z) {
        return painter.project(x, y, z);
    }

    /**
     * The vanilla parts' bounds from the game's own layout numbers: the bottom rows sit on the hotbar (the DRT slot row while
     * a module replaces it), and the held-item name, action-bar text and air bubbles lift with the HUD module's frame row.
     */
    @Override
    public int @Nullable [] bounds(Id part) {
        Minecraft mc = Minecraft.getInstance();
        int cx = width / 2;
        int lift = HudTable.replaced(VanillaPart.HOTBAR) ? HudSeams.vanillaLift(height) : 0;
        if (part.equals(VanillaPart.HOTBAR)) {
            int[] row = HudTable.replaced(VanillaPart.HOTBAR) ? HudSeams.hotbar(width, height) : null;
            return row != null ? row : new int[] {cx - 91, height - 22, 182, 22};
        } else if (part.equals(VanillaPart.OFFHAND_SLOT)) {
            boolean right = mc.options.mainHand().get() == net.minecraft.world.entity.HumanoidArm.RIGHT;
            return new int[] {right ? cx - 91 - 29 : cx + 91, height - 23, 29, 24};
        } else if (part.equals(VanillaPart.HEALTH_BAR)) {
            return new int[] {cx - 91, height - 39, 81, 9};
        } else if (part.equals(VanillaPart.ARMOR_BAR)) {
            return new int[] {cx - 91, height - 49, 81, 9};
        } else if (part.equals(VanillaPart.FOOD_BAR) || part.equals(VanillaPart.MOUNT_HEALTH)) {
            return new int[] {cx + 10, height - 39, 81, 9};
        } else if (part.equals(VanillaPart.AIR_BAR)) {
            return new int[] {cx + 10, height - 49 - lift, 81, 9};
        } else if (part.equals(VanillaPart.INFO_BAR)) {
            return new int[] {cx - 91, height - 29, 182, 5};
        } else if (part.equals(VanillaPart.EXPERIENCE_LEVEL)) {
            return new int[] {cx - 8, height - 35, 16, 9};
        } else if (part.equals(VanillaPart.HELD_ITEM_NAME)) {
            return new int[] {cx - 60, height - 59 - lift, 120, 9};
        } else if (part.equals(VanillaPart.ACTION_BAR)) {
            return new int[] {cx - 60, height - 68 - lift, 120, 9};
        } else if (part.equals(VanillaPart.DIALOG_BODY)) {
            return dialogBody();
        } else if (part.equals(VanillaPart.SCREEN)) {
            return new int[] {0, 0, width, height};
        } else if (part.equals(VanillaPart.CROSSHAIR)) {
            return new int[] {cx, height / 2, 0, 0};
        } else if (part.equals(VanillaPart.BOSS_BARS)) {
            return new int[] {cx - 91, 12, 182, 19};
        } else if (part.equals(VanillaPart.INVENTORY_TABS)) {
            if (!(screen instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen inv)
                    || !com.drtheory.companion.platform.ContainerLook.restyled(inv)) return null;
            int[] t = com.drtheory.companion.core.domain.InventoryLayout.tabsArea();
            return new int[] {containerX + t[0], containerY + t[1], t[2], t[3]};
        } else if (part.equals(VanillaPart.CHAT_TOP)) {
            double scale = mc.options.chatScale().get();
            int chatW = (int) Math.ceil(net.minecraft.client.gui.components.ChatComponent.getWidth(
                                    mc.options.chatWidth().get())
                            * scale)
                    + 4;
            int chatH = (int) Math.ceil(net.minecraft.client.gui.components.ChatComponent.getHeight(
                            mc.options.chatHeightUnfocused().get())
                    * scale);
            return new int[] {2, height - 40 - chatH, chatW, chatH};
        }
        return null;
    }

    /** The area under a server dialog's action buttons, or null when the screen is not one or it has under 60 px of room. */
    private int @Nullable [] dialogBody() {
        if (screen == null || Screens.isContainer(screen)) return null;
        int[] a = com.drtheory.companion.platform.dialog.DialogState.actionsBelow(screen);
        if (a == null) return null;
        int top = a[1] + 4;
        int room = (a[3] >= 0 ? a[3] - 4 : height - Math.max(0, hudMargin())) - top;
        return room < 60 ? null : new int[] {a[0], top, a[2] - a[0], room};
    }

    /** The frame of the running game; {@code g} is null for a call that only measures (input). */
    static UiFrame running(
            @Nullable GuiGraphicsExtractor g, @Nullable Screen screen, int mouseX, int mouseY, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        boolean container = screen != null && Screens.docks(screen);
        return new GuiFrame(
                new GuiPainter(g, mc.font),
                mc.getWindow().getGuiScaledWidth(),
                mc.getWindow().getGuiScaledHeight(),
                mouseX,
                mouseY,
                partialTick,
                screen,
                container ? Screens.left(screen) : 0,
                container ? Screens.top(screen) : 0,
                container ? Screens.width(screen) : 0,
                container ? Screens.height(screen) : 0);
    }
}
