package com.drtheory.companion.platform;

import java.util.List;
import org.slf4j.Logger;

/**
 * Dev-only ({@code -Ddrt.selftest=true}, set by {@code runClient}): loads every class a mixin targets at startup so an
 * injection error surfaces in the log instead of at the first use. {@link #TARGETS} holds each {@code @Mixin} target
 * once; a unit test keeps it equal to {@code drtcompanion.mixins.json}.
 */
public final class MixinSelfTest {

    /** Binary names of every class a listed mixin, accessor or invoker targets. */
    public static final List<String> TARGETS = List.of(
            "net.minecraft.SystemReport",
            "net.minecraft.client.Minecraft",
            "net.minecraft.client.gui.Font",
            "net.minecraft.client.gui.GuiGraphicsExtractor",
            "net.minecraft.client.gui.Hud",
            "net.minecraft.client.gui.components.AbstractButton",
            "net.minecraft.client.gui.components.AbstractStringWidget",
            "net.minecraft.client.gui.components.BossHealthOverlay",
            "net.minecraft.client.gui.components.ChatComponent",
            "net.minecraft.client.gui.components.PlayerTabOverlay",
            "net.minecraft.client.gui.screens.ChatScreen",
            "net.minecraft.client.gui.screens.Screen",
            "net.minecraft.client.gui.screens.dialog.DialogScreen",
            "net.minecraft.client.gui.screens.inventory.AbstractContainerScreen",
            "net.minecraft.client.gui.screens.inventory.AbstractRecipeBookScreen",
            "net.minecraft.client.gui.screens.inventory.InventoryScreen",
            "net.minecraft.client.gui.screens.recipebook.RecipeBookComponent",
            "net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl",
            "net.minecraft.client.multiplayer.ClientLevel",
            "net.minecraft.client.multiplayer.ClientPacketListener",
            "net.minecraft.client.multiplayer.MultiPlayerGameMode",
            "net.minecraft.world.entity.Display$ItemDisplay",
            "net.minecraft.world.entity.Display$TextDisplay",
            "net.minecraft.world.inventory.Slot");

    private MixinSelfTest() {}

    /** Loads each target and logs the outcome; a failure is logged, not thrown, so one bad mixin shows them all. */
    public static void run(Logger log) {
        for (String c : TARGETS) {
            try {
                Class.forName(c);
                log.info("[selftest] {} loaded - mixin applied", c);
            } catch (Throwable t) {
                log.error("[selftest] mixin target failed to load: " + c, t);
            }
        }
    }
}
