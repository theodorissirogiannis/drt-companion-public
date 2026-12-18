package com.drtheory.companion.ui;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

/**
 * The one place the side panels beside a screen (Protection, Orbing, Augment, Shopping) are drawn. {@code Screen}
 * queues the hovered item's tooltip while it extracts its content and draws it afterwards; Fabric's
 * {@code afterExtract} runs after that, so a panel drawn there covers the tooltip of an item next to it. The
 * {@code ScreenMixin} calls {@link #draw} between the two instead, so every panel is under the item tooltips, and the
 * tooltip a panel queues for itself is drawn with them.
 */
public final class PanelLayer {

    /** Draws one panel for a screen. */
    @FunctionalInterface
    public interface Draw {
        void draw(Screen screen, GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick);
    }

    private static final Map<Object, Map<String, Draw>> DRAWS = new WeakHashMap<>();

    private PanelLayer() {}

    /** Sets {@code owner}'s panel on {@code screen}, replacing the one it set before (a screen re-inits on resize). */
    public static void set(Screen screen, String owner, Draw draw) {
        put(screen, owner, draw);
    }

    static void put(Object key, String owner, Draw draw) {
        DRAWS.computeIfAbsent(key, s -> new LinkedHashMap<>()).put(owner, draw);
    }

    /** How many panels {@code screen} has (the tests). */
    static int count(Object screen) {
        Map<String, Draw> m = DRAWS.get(screen);
        return m == null ? 0 : m.size();
    }

    /** Draws the panels of {@code screen} in the order their owners first set them. */
    public static void draw(Screen screen, GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        drawKey(screen, screen, g, mouseX, mouseY, partialTick);
    }

    static void drawKey(Object key, Screen screen, GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        Map<String, Draw> m = DRAWS.get(key);
        if (m == null) return;
        for (Draw d : m.values()) d.draw(screen, g, mouseX, mouseY, partialTick);
    }
}
