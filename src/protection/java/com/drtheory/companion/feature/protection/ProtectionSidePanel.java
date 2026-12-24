package com.drtheory.companion.feature.protection;

import com.drtheory.companion.api.v0.ui.UiAnchor;
import com.drtheory.companion.api.v0.ui.UiContribution;
import com.drtheory.companion.api.v0.ui.UiInput;
import com.drtheory.companion.api.v0.ui.UiNode;
import com.drtheory.companion.api.v0.ui.UiSurface;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.platform.item.ItemSnbt;
import com.drtheory.companion.ui.CoreTokens;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;

/**
 * The Protection panel as a {@link UiSurface#SCREEN_SIDE} contribution of the shared design: it docks right of the survival
 * inventory. The model is nodes only: the status as a {@code Line}, the marking modes, the item lock and the collapse as
 * {@code Button}s, the protected items as a window of rows (a name and a remove button) that the host's scroll input moves.
 * Collapsed, it is one button that opens it.
 */
final class ProtectionSidePanel {

    static final Id PANEL = Id.of("protection", "panel");
    /** The list rows shown at once; the scroll input moves the window. */
    static final int ROWS = 6;

    private static final int ICON = 16;
    private static final int ROW_W = 96;

    private ProtectionSidePanel() {}

    /** What the panel shows: every state is a plain value, so the model is built without the game. */
    record View(
            boolean collapsed,
            String status,
            boolean marking,
            boolean unprotecting,
            boolean lockOn,
            String message,
            List<String> names,
            List<String> snbts,
            int scroll) {}

    static UiContribution contribution() {
        return UiContribution.of(
                        PANEL,
                        UiSurface.SCREEN_SIDE,
                        UiAnchor.at(UiAnchor.Edge.TOP_RIGHT),
                        2,
                        () -> panel(Minecraft.getInstance().gui.screen()))
                .onScreens(s -> s instanceof InventoryScreen)
                .withInput(input());
    }

    private static UiNode panel(Screen s) {
        if (s == null || !ProtectionModule.visible(s)) return null;
        return panel(ProtectionModule.view());
    }

    /** The first row of the list window for {@code scroll}, kept inside the list. */
    static int clampScroll(int scroll, int items) {
        return Math.max(0, Math.min(scroll, Math.max(0, items - ROWS)));
    }

    static UiNode panel(View v) {
        if (v.collapsed())
            return new UiNode.Panel(null, List.of(new UiNode.Button("expand", Component.literal("§c» §fPROTECTION"))));
        List<UiNode> c = new ArrayList<>();
        c.add(new UiNode.Button("collapse", Component.literal("§7« collapse")));
        c.add(UiNode.Line.of("§7status", v.status()));
        c.add(new UiNode.Grid(
                2,
                List.of(
                        new UiNode.Button("mark", Component.literal(v.marking() ? "§eCancel" : "Mark item")),
                        new UiNode.Button(
                                "unprotect", Component.literal(v.unprotecting() ? "§eCancel" : "Unprotect")))));
        c.add(new UiNode.Button(
                "lock", Component.literal(v.lockOn() ? "§cItem lock: ON (click to turn off)" : "Item lock: off")));
        c.add(UiNode.Line.of(
                v.message().isEmpty() ? "§8Protected items refuse orbs, affixes and scrolls" : v.message(), ""));
        List<String> names = v.names();
        int from = clampScroll(v.scroll(), names.size());
        if (names.isEmpty()) c.add(UiNode.Line.of("§8no protected items", ""));
        for (int i = from; i < Math.min(names.size(), from + ROWS); i++)
            c.add(new UiNode.Grid(
                    2,
                    List.of(
                            row(
                                    i,
                                    names.get(i),
                                    i < v.snbts().size() ? v.snbts().get(i) : null),
                            new UiNode.Button("del:" + i, Component.literal("§c✕")))));
        if (names.size() > ROWS)
            c.add(UiNode.Line.of(
                    "§8" + (from + 1) + "-" + Math.min(names.size(), from + ROWS) + " of " + names.size(), ""));
        c.add(UiNode.Line.of("§8Mark: left-click an item (right-click or Esc cancels)", ""));
        return new UiNode.Panel(Component.literal("§lPROTECTION"), c);
    }

    /** A list row's item icon and name, drawn by the host through the painter. */
    private static UiNode row(int index, String name, @Nullable String snbt) {
        Component label = Component.literal("§f" + name);
        return new UiNode.Canvas("row:" + index, ROW_W, ICON, (p, w, h, pt) -> {
            ItemStack icon = snbt == null ? ItemStack.EMPTY : ItemSnbt.decode(snbt);
            p.stack(icon.isEmpty() ? new ItemStack(Items.BARRIER) : icon, 0, 0);
            p.text(label, ICON + 2, (ICON - p.lineHeight()) / 2 + 1, CoreTokens.TEXT);
        });
    }

    /** Button keys to the panel's actions, the wheel to the list; both ignored once the module is switched off. */
    static UiInput input() {
        return new UiInput() {
            @Override
            public boolean click(String key, double x, double y, int button) {
                if (!ProtectionModule.enabled()) return false;
                return button == InputConstants.MOUSE_BUTTON_LEFT && ProtectionModule.press(key);
            }

            @Override
            public boolean scroll(String key, double x, double y, double amount) {
                if (!ProtectionModule.enabled()) return false;
                ProtectionModule.scrollBy(-(int) Math.signum(amount));
                return true;
            }
        };
    }
}
