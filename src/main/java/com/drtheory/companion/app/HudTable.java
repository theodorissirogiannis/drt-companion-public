package com.drtheory.companion.app;

import com.drtheory.companion.api.v0.HudPhase;
import com.drtheory.companion.api.v0.ui.VanillaPart;
import com.drtheory.companion.app.host.HudPhases;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.hud.chat.ChatFeed;
import com.drtheory.companion.platform.HudSeams;
import com.drtheory.companion.platform.QolPolicy;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

/**
 * The vanilla HUD elements the mod replaces (each decorated in place) and the wiring of the phases into
 * Fabric. The DRT elements are contributions to the UI host; the {@link HudPhases} draws them (and the chat), one Fabric
 * layer per phase, each appended after vanilla's layers in phase order.
 * {@code HudTableTest} pins both orders.
 */
public final class HudTable {

    /** How a replaced vanilla element is decorated. */
    public enum Wrap {
        /** The DRT action bar instead of the hotbar while it is on. */
        HOTBAR,
        /** Moved up above the DRT frame row while the action bar layout is on. */
        LIFTED,
        /** Like LIFTED, and not drawn while "Hide held item name" is on (vanilla's name above the hotbar). */
        HELD_NAME,
        /** Hidden while the DRT mount HP bar is on, lifted otherwise. */
        MOUNT_HEALTH,
        /** Hidden while "hide vanilla status" is on. */
        STATUS,
        /** Like STATUS but kept while riding something jumpable (the mount's jump bar). */
        INFO_BAR,
        /** Not drawn where vanilla draws it: {@code chattop}, the last row, draws it above every other element. */
        CHAT_TOP
    }

    /**
     * One replaced vanilla element.
     *
     * @param id vanilla's id
     * @param wrapKind how {@code wrap} decorates the vanilla element
     * @param wrap builds the replacement from vanilla's
     */
    public record Row(Identifier id, Wrap wrapKind, UnaryOperator<HudElement> wrap) {}

    /** The replaced vanilla elements, in the order they are registered. */
    public static final List<Row> REPLACED = List.of(
            // Action bar under the crescents replaces the vanilla hotbar (and off-hand slot) while it is switched on.
            replace(VanillaHudElements.HOTBAR, Wrap.HOTBAR, HudTable::hotbar),
            // Bottom layout: vanilla's held-item name, action-bar text, air bubbles and mount hearts move up above the
            // DRT frame row so they don't sit on top of it.
            replace(VanillaHudElements.HELD_ITEM_TOOLTIP, Wrap.HELD_NAME, HudTable::heldName),
            replace(VanillaHudElements.OVERLAY_MESSAGE, Wrap.LIFTED, HudTable::lifted),
            replace(VanillaHudElements.AIR_BAR, Wrap.LIFTED, HudTable::lifted),
            // Mount hearts: replaced by the DRT mount HP bar (MountHud) while that is on; moved up with the layout
            // otherwise.
            replace(VanillaHudElements.MOUNT_HEALTH, Wrap.MOUNT_HEALTH, HudTable::mountHealth),
            // DR doesn't use vanilla hearts / hunger / XP level (HP, XP, hunger are in the DRT frame). The info bar
            // (XP bar) stays while riding something jumpable: it is the mount's jump bar then.
            replace(VanillaHudElements.HEALTH_BAR, Wrap.STATUS, v -> status(v, VanillaPart.HEALTH_BAR, false)),
            replace(VanillaHudElements.FOOD_BAR, Wrap.STATUS, v -> status(v, VanillaPart.FOOD_BAR, false)),
            replace(
                    VanillaHudElements.EXPERIENCE_LEVEL,
                    Wrap.STATUS,
                    v -> status(v, VanillaPart.EXPERIENCE_LEVEL, false)),
            replace(VanillaHudElements.ARMOR_BAR, Wrap.STATUS, v -> status(v, VanillaPart.ARMOR_BAR, false)),
            replace(VanillaHudElements.INFO_BAR, Wrap.INFO_BAR, v -> status(v, VanillaPart.INFO_BAR, true)),
            // Vanilla chat is drawn by the last row (chattop), so no mod element covers it.
            replace(VanillaHudElements.CHAT, Wrap.CHAT_TOP, HudTable::holdChat));

    /** Vanilla's chat element, kept by {@link #holdChat} for {@link #chatTop}. */
    private static HudElement vanillaChat;

    private static volatile Predicate<Id> replaced = part -> false;

    private HudTable() {}

    /** Binds the registry the vanilla hooks ask whether a part is replaced (the module host's, once it exists). */
    static void bindReplaced(Predicate<Id> registry) {
        replaced = registry;
    }

    /** Whether a module replaces {@code part} right now. */
    public static boolean replaced(Id part) {
        return replaced.test(part);
    }

    private static Row replace(Identifier vanilla, Wrap kind, UnaryOperator<HudElement> wrap) {
        return new Row(vanilla, kind, wrap);
    }

    /**
     * Registers the replacements, then one Fabric layer per phase after vanilla's layers, in phase order; the layer
     * draws the core's draw of its phase.
     */
    public static void register(HudPhases registry) {
        registry.chat(HudTable::chatTop);
        for (Row r : REPLACED) {
            HudElementRegistry.replaceElement(r.id(), HudGuard.replacement("hud:" + r.id().getPath(), r.wrap())::apply);
        }
        for (int p = 0; p < HudPhase.ORDER.size(); p++) {
            int phase = p;
            Id id = HudPhase.ORDER.get(p);
            HudElementRegistry.addLast(
                    Identifier.fromNamespaceAndPath(id.namespace(), id.path()), (g, dt) -> registry.draw(phase, g, dt));
        }
    }

    /** Replaces vanilla's chat layer by nothing and keeps it to draw it in the last row. */
    private static HudElement holdChat(HudElement vanilla) {
        vanillaChat = vanilla;
        return (g, dt) -> {};
    }

    /** Vanilla chat (hidden with the rest of the HUD on F1, like any replaced element), then the chat sections. */
    static void chatTop(GuiGraphicsExtractor g, DeltaTracker dt) {
        HudElement chat = vanillaChat;
        if (chat != null && !Minecraft.getInstance().gui.hud.isHidden()) chat.extractRenderState(g, dt);
        ChatFeed.render(g, dt);
    }

    private static HudElement hotbar(HudElement vanilla) {
        return (g, dt) -> {
            if (!replaced(VanillaPart.HOTBAR)) vanilla.extractRenderState(g, dt);
        };
    }

    /** The vanilla element, moved up above the DRT frame row while the action bar layout is on. */
    private static HudElement lifted(HudElement vanilla) {
        return (g, dt) -> drawLifted(vanilla, g, dt);
    }

    private static void drawLifted(HudElement vanilla, GuiGraphicsExtractor g, DeltaTracker dt) {
        if (!replaced(VanillaPart.HOTBAR)) {
            vanilla.extractRenderState(g, dt);
            return;
        }
        g.pose().pushMatrix();
        g.pose().translate(0, -HudSeams.vanillaLift(g));
        vanilla.extractRenderState(g, dt);
        g.pose().popMatrix();
    }

    private static HudElement heldName(HudElement vanilla) {
        return (g, dt) -> {
            if (QolPolicy.hideHeldName()) return;
            drawLifted(vanilla, g, dt);
        };
    }

    private static HudElement mountHealth(HudElement vanilla) {
        return (g, dt) -> {
            if (replaced(VanillaPart.MOUNT_HEALTH)) return;
            drawLifted(vanilla, g, dt);
        };
    }

    private static HudElement status(HudElement vanilla, Id part, boolean info) {
        return (g, dt) -> {
            Minecraft mc = Minecraft.getInstance();
            // While riding the vanilla bar is the jump bar: kept unless the DRT mount bars replace it.
            boolean riding = info && mc.player != null && mc.player.jumpableVehicle() != null && !HudSeams.mountBar(mc);
            if (!replaced(part) || riding) vanilla.extractRenderState(g, dt);
        };
    }
}
