package com.drtheory.companion.app;

import com.drtheory.companion.app.hud.PanelsHud;
import com.drtheory.companion.core.config.ModInfo;
import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.feature.death.DeathAnnouncement;
import com.drtheory.companion.feature.hud.AbilityTimers;
import com.drtheory.companion.feature.hud.ActionBar;
import com.drtheory.companion.feature.hud.BossBars;
import com.drtheory.companion.feature.hud.ChatFeed;
import com.drtheory.companion.feature.hud.CrossbowHud;
import com.drtheory.companion.feature.hud.DpsMeter;
import com.drtheory.companion.feature.hud.DurabilityPop;
import com.drtheory.companion.feature.hud.EnergyHud;
import com.drtheory.companion.feature.hud.GearHud;
import com.drtheory.companion.feature.hud.MiniQuests;
import com.drtheory.companion.feature.hud.MobHealthHud;
import com.drtheory.companion.feature.hud.MountHud;
import com.drtheory.companion.feature.hud.NameplateBars;
import com.drtheory.companion.feature.hud.PotionHud;
import com.drtheory.companion.feature.hud.ProcTitle;
import com.drtheory.companion.feature.hud.ReadyIcons;
import com.drtheory.companion.feature.hud.TrinketHud;
import com.drtheory.companion.feature.hud.WeaponHud;
import com.drtheory.companion.feature.map.Waypoints;
import com.drtheory.companion.feature.map.view.MiniMap;
import com.drtheory.companion.feature.map.view.MoveMap;
import com.drtheory.companion.feature.run.TelemetryHud;
import com.drtheory.companion.feature.shopping.ShopMarkerHud;
import java.util.List;
import java.util.function.UnaryOperator;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

/**
 * Every HUD element the mod registers, in one table and in the order they were registered before it existed: the DRT
 * elements are appended in this order (later draws on top), the vanilla ones are replaced where they stand. The order
 * is its own list, not derived from the features' tick order, and {@code HudTableTest} pins it.
 */
public final class HudTable {

    /** How a replaced vanilla element is decorated; {@link #NONE} for an added element. */
    public enum Wrap {
        NONE,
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
     * One row of the table.
     *
     * @param id the element's id: ours (added last) or vanilla's (replaced)
     * @param replaces true for a vanilla element that {@code wrap} decorates
     * @param gated for added elements: drawn only while the HUD module is on
     * @param wrapKind how {@code wrap} decorates the vanilla element ({@link Wrap#NONE} for an added one)
     * @param element the added element
     * @param wrap for a replaced element: builds the replacement from vanilla's
     */
    public record Row(
            Identifier id,
            boolean replaces,
            boolean gated,
            Wrap wrapKind,
            HudElement element,
            UnaryOperator<HudElement> wrap) {}

    public static final List<Row> ROWS = List.of(
            add("hud", true, TelemetryHud::render),
            add("gear", true, GearHud::render),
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
            replace(VanillaHudElements.HEALTH_BAR, Wrap.STATUS, v -> status(v, false)),
            replace(VanillaHudElements.FOOD_BAR, Wrap.STATUS, v -> status(v, false)),
            replace(VanillaHudElements.EXPERIENCE_LEVEL, Wrap.STATUS, v -> status(v, false)),
            replace(VanillaHudElements.ARMOR_BAR, Wrap.STATUS, v -> status(v, false)),
            replace(VanillaHudElements.INFO_BAR, Wrap.INFO_BAR, v -> status(v, true)),
            // Vanilla chat is drawn by the last row (chattop), so no mod element covers it.
            replace(VanillaHudElements.CHAT, Wrap.CHAT_TOP, HudTable::holdChat),
            // Wiki waypoints draw whether or not the HUD module is on (they were set on purpose).
            add("waypoints", false, Waypoints::render),
            add("shopmarkers", false, ShopMarkerHud::render),
            add("nameplates", true, NameplateBars::render),
            add("mobhealth", true, MobHealthHud::render),
            add("bossbars", true, BossBars::render),
            add("abilities", true, AbilityTimers::render),
            add("ready", true, ReadyIcons::render),
            add("weapon", true, WeaponHud::render),
            add("trinkets", true, TrinketHud::render),
            add("potions", true, PotionHud::render),
            add("crossbow", true, CrossbowHud::render),
            add("panels", true, PanelsHud::render),
            add("dps", true, DpsMeter::render),
            add("mount", true, MountHud::render),
            add("quests", true, MiniQuests::render),
            add("durability", true, DurabilityPop::render),
            add("proctitle", true, ProcTitle::render),
            add("energy", true, EnergyHud::render),
            add("minimap", false, MiniMap::render), // after the stats panel: it sits under it
            add("movemap", false, MoveMap::render), // the full map parked while the player moves
            // The death message: ungated, its own setting switches it (Quality of Life); under the chat, over
            // everything else.
            add("deathmessage", false, DeathAnnouncement::render),
            // Last: vanilla chat and the DRT / EXP / guild chat sections are the topmost HUD layer while they show.
            add("chattop", false, HudTable::chatTop));

    /** Vanilla's chat element, kept by {@link #holdChat} for {@link #chatTop}. */
    private static HudElement vanillaChat;

    private HudTable() {}

    private static Row add(String path, boolean gated, HudElement element) {
        return new Row(Identifier.fromNamespaceAndPath(ModInfo.MODID, path), false, gated, Wrap.NONE, element, null);
    }

    private static Row replace(Identifier vanilla, Wrap kind, UnaryOperator<HudElement> wrap) {
        return new Row(vanilla, true, false, kind, null, wrap);
    }

    /** Registers every row with Fabric, in table order. */
    public static void register() {
        for (Row r : ROWS) {
            if (r.replaces()) HudElementRegistry.replaceElement(r.id(), r.wrap()::apply);
            else HudElementRegistry.addLast(r.id(), r.gated() ? gated(r.element()) : r.element());
        }
    }

    /** A DRT HUD element that draws only while the HUD module is on (Settings → HUD). */
    private static HudElement gated(HudElement e) {
        return (g, dt) -> {
            if (Settings.MODULE_HUD.get()) e.extractRenderState(g, dt);
        };
    }

    /** Replaces vanilla's chat layer by nothing and keeps it to draw it in the last row. */
    private static HudElement holdChat(HudElement vanilla) {
        vanillaChat = vanilla;
        return (g, dt) -> {};
    }

    /** Vanilla chat (hidden with the rest of the HUD on F1, like any replaced element), then the chat sections. */
    private static void chatTop(GuiGraphicsExtractor g, DeltaTracker dt) {
        HudElement chat = vanillaChat;
        if (chat != null && !Minecraft.getInstance().gui.hud.isHidden()) chat.extractRenderState(g, dt);
        ChatFeed.render(g, dt);
    }

    private static HudElement hotbar(HudElement vanilla) {
        return (g, dt) -> {
            if (ActionBar.on()) ActionBar.render(g, dt);
            else vanilla.extractRenderState(g, dt);
        };
    }

    /** The vanilla element, moved up above the DRT frame row while the action bar layout is on. */
    private static HudElement lifted(HudElement vanilla) {
        return (g, dt) -> drawLifted(vanilla, g, dt);
    }

    private static void drawLifted(HudElement vanilla, GuiGraphicsExtractor g, DeltaTracker dt) {
        if (!ActionBar.on()) {
            vanilla.extractRenderState(g, dt);
            return;
        }
        g.pose().pushMatrix();
        g.pose().translate(0, -ActionBar.vanillaLift(g));
        vanilla.extractRenderState(g, dt);
        g.pose().popMatrix();
    }

    private static HudElement heldName(HudElement vanilla) {
        return (g, dt) -> {
            if (Settings.HIDE_HELD_NAME.get()) return;
            drawLifted(vanilla, g, dt);
        };
    }

    private static HudElement mountHealth(HudElement vanilla) {
        return (g, dt) -> {
            if (Settings.MOUNT_HUD.get()) return;
            drawLifted(vanilla, g, dt);
        };
    }

    private static HudElement status(HudElement vanilla, boolean info) {
        return (g, dt) -> {
            Minecraft mc = Minecraft.getInstance();
            // While riding the vanilla bar is the jump bar: kept unless the DRT mount bars replace it.
            boolean riding = info && mc.player != null && mc.player.jumpableVehicle() != null && !MountHud.riding(mc);
            if (!Settings.HIDE_VANILLA_STATUS.get() || riding) vanilla.extractRenderState(g, dt);
        };
    }
}
