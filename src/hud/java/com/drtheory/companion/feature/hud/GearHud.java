package com.drtheory.companion.feature.hud;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.api.v0.HudPhase;
import com.drtheory.companion.api.v0.ui.DataPalettes;
import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.api.v0.ui.UiAnchor;
import com.drtheory.companion.api.v0.ui.UiContribution;
import com.drtheory.companion.api.v0.ui.UiNode;
import com.drtheory.companion.api.v0.ui.UiSurface;
import com.drtheory.companion.api.v0.ui.VanillaPart;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.feature.hud.tierlock.api.TierLockHud;
import com.drtheory.companion.platform.item.DrItem;
import com.drtheory.companion.platform.item.DrTags;
import com.drtheory.companion.ui.CoreTokens;
import com.drtheory.companion.ui.MeasurePainter;
import com.drtheory.companion.ui.ScaledText;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Left of the HP / EXP frame: durability of the item in hotbar slot 1, the armour and the off-hand crossbow ({@link GearRows}) (% beside each icon, rarity glow). Right of the 1–9 slots: the
 * gem pouch total "held/capacity" over
 * every pouch in the inventory, the hearthstone and the ore and drop counters ({@code OreDropHud}). DR durability comes from dr:durability / dr:max_durability (vanilla damage fallback).
 */
public final class GearHud {

    private static final float ICON = 0.75F, TXT = 0.6F;
    private static ItemStack POUCH_ICON;
    private static long pouchAt = -1;
    private static int pouchGems, pouchCap, pouchCount;

    /** On disconnect: the pouch sums are forgotten and the next frame rescans (the game time restarts in the next world). */
    public static void reset() {
        pouchAt = -1;
        pouchGems = 0;
        pouchCap = 0;
        pouchCount = 0;
        TierLockHud.resetCounters();
    }

    /** The element's layout key and contribution id. */
    static final Id ID = Id.of("hud", "armor");

    private static final int ROW_H = 14, ARMOR_W = 34;

    /**
     * The armour column as a contribution: its bottom edge sits on the trinket column's (so on the slot row) and its right
     * edge on the trinket canvas's left edge, which is 8 px left of the HP / EXP frame; it closes up to there when the
     * trinket column is hidden.
     */
    static UiContribution armorContribution() {
        return UiContribution.of(
                        ID,
                        UiSurface.OVERLAY,
                        new UiAnchor(
                                UiAnchor.Edge.BOTTOM_RIGHT,
                                1,
                                1,
                                null,
                                new UiAnchor.Relative(TrinketHud.ID, UiAnchor.Edge.BOTTOM_LEFT)),
                        40,
                        GearHud::armorModel)
                .visibleWhen(HudSettings.GEAR_HUD)
                .underScreens()
                .inPhase(HudPhase.FRAME);
    }

    private static UiNode armorModel() {
        Minecraft mc = Minecraft.getInstance();
        Player p = mc.player;
        if (p == null || p.isSpectator()) return null;
        return new UiNode.Canvas("armor", ARMOR_W, GearRows.ORDER.size() * ROW_H + 1, (g, w, h, pt) -> drawArmor(g, p));
    }

    /** The durability rows from the painter's origin: the rows' icons start one pixel in. */
    static void drawArmor(Painter g, Player p) {
        int x = 1, rowH = ROW_H, y = 1;
        {
            for (GearRows.Row row : GearRows.ORDER) {
                ItemStack st = switch (row) {
                    case HOTBAR_1 -> p.getInventory().getItem(0);
                    case HEAD -> p.getItemBySlot(EquipmentSlot.HEAD);
                    case CHEST -> p.getItemBySlot(EquipmentSlot.CHEST);
                    case LEGS -> p.getItemBySlot(EquipmentSlot.LEGS);
                    case FEET -> p.getItemBySlot(EquipmentSlot.FEET);
                    case OFFHAND -> p.getItemBySlot(EquipmentSlot.OFFHAND);
                };
                float d = st.isEmpty() ? -1F : DrItem.durability(st);
                if (!GearRows.shows(d)) {
                    y += rowH;
                    continue;
                }
                SlotOverlay.drawSized(g, st, x, y, 12);
                ScaledText.icon(g, st, x, y, ICON);
                text(g, Math.round(d * 100) + "%", x + 15, y + 3, colour(d));
                y += rowH;
            }
        }
    }

    /** The pouch element's layout key and contribution id. */
    static final Id POUCH_ID = Id.of("hud", "pouch");

    /**
     * The pouch row as a contribution: right of the slot row's right edge (6 px away, 1 px of the canvas border in), 3 px below
     * its top. A left-handed player's off-hand slot sits on that side, so the canvas keeps its room free on its left.
     */
    static UiContribution pouchContribution() {
        return UiContribution.of(
                        POUCH_ID,
                        UiSurface.OVERLAY,
                        UiAnchor.to(VanillaPart.HOTBAR, UiAnchor.Edge.TOP_RIGHT, UiAnchor.Edge.TOP_LEFT, 5, 2),
                        41,
                        GearHud::pouchModel)
                .underScreens()
                .inPhase(HudPhase.FRAME);
    }

    private static UiNode pouchModel() {
        Minecraft mc = Minecraft.getInstance();
        Player p = mc.player;
        if (p == null || p.isSpectator()) return null;
        boolean leftHanded = mc.options.mainHand().get() == HumanoidArm.LEFT;
        int room = leftHanded && !p.getOffhandItem().isEmpty() ? ActionBar.SLOT + 6 : 0;
        // One dry run measures the row: pouch, hearthstone and the counters side by side, each as wide as its text.
        int x0 = room + 1, end = drawRow(MeasurePainter.INSTANCE, mc, p, x0, 1);
        if (end == x0 && !HudView.editing()) return null;
        int w = room + Math.max(40, end - x0);
        return new UiNode.Canvas("pouch", w, 14, (g, cw, ch, pt) -> drawRow(g, mc, p, x0, 1));
    }

    /** The row from {@code x}: the gem pouch total, the hearthstone, the ore and drop counters; returns the x after them. */
    private static int drawRow(Painter g, Minecraft mc, Player p, int x, int y) {
        if (HudSettings.POUCH_HUD.get()) {
            refreshPouches(p, mc.level != null ? mc.level.getGameTime() : 0);
            if (pouchCount > 0 || HudView.editing()) {
                if (POUCH_ICON == null) POUCH_ICON = new ItemStack(Items.INK_SAC);
                ScaledText.icon(g, POUCH_ICON, x, y, ICON);
                text(g, "\u00a77Pouch", x + 15, y, HudTokens.GREY_TEXT);
                String v = "\u00a7f" + String.format(Locale.ROOT, "%,d", pouchGems) + "\u00a77/"
                        + String.format(Locale.ROOT, "%,d", pouchCap);
                text(g, v, x + 15, y + 6, pouchGems >= pouchCap ? HudTokens.TEXT_RED : CoreTokens.WHITE);
                x += 15
                        + Math.max(24, (int) Math.ceil(
                                mc.font.width(String.format(Locale.ROOT, "%,d/%,d", pouchGems, pouchCap)) * TXT))
                        + 8;
            }
        }
        if (HudSettings.HEARTH_HUD.get()) x = Hearthstone.render(g, mc, p, x, y);
        return TierLockHud.renderCounters(g, mc, p, x, y);
    }

    /** Sum every gem pouch in the inventory (gem_value = held, lore "holds Ng" = capacity); twice a second. */
    private static void refreshPouches(Player p, long now) {
        if (now - pouchAt < 10 && pouchAt >= 0) return;
        pouchAt = now;
        int gems = 0, cap = 0, n = 0;
        Inventory inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack st = inv.getItem(i);
            if (st.isEmpty() || !"GEM_POUCH".equals(DrItem.str(st, DrTags.TYPE))) continue;
            n++;
            gems += Math.max(0, DrItem.num(st, DrTags.GEM_VALUE, 0));
            cap += DrItem.pouchCapacity(st);
        }
        pouchGems = gems;
        pouchCap = cap;
        pouchCount = n;
    }

    private static ColourToken colour(float d) {
        return d > 0.5F ? DataPalettes.drText('a') : d > 0.2F ? DataPalettes.drText('e') : HudTokens.TEXT_RED;
    }

    public static void text(Painter g, String s, int x, int y, ColourToken c) {
        g.pushPose();
        g.translate(x, y);
        g.scale(TXT, TXT);
        g.text(Component.literal(s), 0, 0, c, true);
        g.popPose();
    }

    private GearHud() {}
}
