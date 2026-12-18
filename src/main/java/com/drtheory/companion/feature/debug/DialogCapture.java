package com.drtheory.companion.feature.debug;

import com.drtheory.companion.core.io.Failures;
import com.drtheory.companion.core.io.Json;
import com.drtheory.companion.platform.session.Session;
import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ServerboundCustomClickActionPacket;
import net.minecraft.network.protocol.game.ServerboundChatCommandPacket;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.dialog.Dialog;

/**
 * Debug capture of server dialogs (debug/dialogs.jsonl). Dungeon Realms rebuilt the Weaponsmith, Armorsmith and Enchanter (2026-12-03) as
 * dialog screens (the vanilla {@code DialogScreen}, title with the warning button), which the container capture never sees. Rows:
 * <ul>
 * <li>{@code dialog}: a dialog the server showed, encoded whole with the game's own {@link Dialog#DIRECT_CODEC} (title, body: messages and
 *     items with all their components, inputs, buttons with their click actions);</li>
 * <li>{@code dialog_screen}: every non-container screen opened in game, with its class, title and the tree of its widgets (class, text,
 *     position, size), to see the layout the player sees;</li>
 * <li>{@code dialog_click}: what the client sends back: a custom click action (id and payload) or a command;</li>
 * <li>{@code dialog_clear}: the server closed the dialog.</li>
 * </ul>
 * Debug only (nothing is written unless debug capture is on); every step is guarded so a capture can never break the game.
 */
public final class DialogCapture {

    private static final int MAX_WIDGETS = 400;

    /** The server showed a dialog (main thread). */
    public static void shown(Dialog d) {
        try {
            Json row = Session.baseRow("dialog").put("type", d.codec().toString());
            Minecraft mc = Minecraft.getInstance();
            var ops = mc.level != null ? RegistryOps.create(JsonOps.INSTANCE, mc.level.registryAccess()) : null;
            JsonElement json = ops != null
                    ? Dialog.DIRECT_CODEC.encodeStart(ops, d).result().orElse(null)
                    : Dialog.DIRECT_CODEC
                            .encodeStart(JsonOps.INSTANCE, d)
                            .result()
                            .orElse(null);
            row.put("title", d.common().title().getString());
            row.raw("dialog", json == null ? null : json.toString());
            if (json == null) row.put("toString", String.valueOf(d));
            DebugLogger.dialog(row);
        } catch (Throwable t) {
            DebugLogger.dialog(Session.baseRow("dialog").put("error", String.valueOf(t)));
        }
    }

    public static void cleared() {
        DebugLogger.dialog(Session.baseRow("dialog_clear"));
    }

    /** A packet the client is about to send: logged when it is a dialog's answer. */
    public static void sent(Packet<?> p) {
        try {
            if (p instanceof ServerboundCustomClickActionPacket c) {
                DebugLogger.dialog(Session.baseRow("dialog_click")
                        .put("action", "custom")
                        .put("id", c.id().toString())
                        .put("payload", c.payload().map(String::valueOf).orElse(null)));
            } else if (p instanceof ServerboundChatCommandPacket c) {
                DebugLogger.dialog(Session.baseRow("dialog_click")
                        .put("action", "command")
                        .put("command", c.command())
                        .put("screen", screenName(Minecraft.getInstance().gui.screen())));
            }
        } catch (Throwable t) {
            Failures.boundary("DialogCapture.sent", t);
        }
    }

    /** A screen finished its layout: dump it when it is not a container (containers have containers.jsonl). */
    public static void screen(Screen s) {
        try {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null
                    || s instanceof AbstractContainerScreen<?>
                    || s.getClass().getName().startsWith("com.drtheory")) return;
            String name = s.getClass().getName();
            if (name.endsWith("ChatScreen") || name.endsWith("PauseScreen") || name.endsWith("ReceivingLevelScreen"))
                return;
            StringBuilder sb = new StringBuilder("[");
            int[] n = {0};
            for (GuiEventListener l : s.children()) widget(l, sb, n, 0);
            sb.append(']');
            DebugLogger.dialog(Session.baseRow("dialog_screen")
                    .put("screen", name)
                    .put("title", s.getTitle().getString())
                    .put("width", s.width)
                    .put("height", s.height)
                    .raw("widgets", sb.toString()));
        } catch (Throwable t) {
            DebugLogger.dialog(Session.baseRow("dialog_screen").put("error", String.valueOf(t)));
        }
    }

    private static void widget(GuiEventListener l, StringBuilder sb, int[] n, int depth) {
        if (n[0]++ >= MAX_WIDGETS || depth > 12) return;
        if (sb.length() > 1) sb.append(',');
        Json j = Json.obj().put("class", l.getClass().getName()).put("depth", depth);
        if (l instanceof AbstractWidget w) {
            j.put("text", w.getMessage().getString())
                    .put("x", w.getX())
                    .put("y", w.getY())
                    .put("w", w.getWidth())
                    .put("h", w.getHeight())
                    .put("active", w.active)
                    .put("visible", w.visible);
        }
        sb.append(j);
        if (l instanceof ContainerEventHandler c) for (GuiEventListener ch : c.children()) widget(ch, sb, n, depth + 1);
    }

    private static String screenName(Screen s) {
        return s == null ? null : s.getClass().getName();
    }

    private DialogCapture() {}
}
