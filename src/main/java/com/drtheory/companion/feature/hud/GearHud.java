package com.drtheory.companion.feature.hud;

import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.platform.item.DrItem;
import com.drtheory.companion.platform.item.DrTags;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Left of the HP / EXP frame: durability of the item in hotbar slot 1, the armour and the off-hand crossbow ({@link GearRows}) (% beside each icon, rarity glow). Right of the 1–9 slots: the
 * gem pouch total "held/capacity" over
 * every pouch in the inventory, the hearthstone and the ore and drop counters ({@link OreDropHud}). DR durability comes from dr:durability / dr:max_durability (vanilla damage fallback).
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
        OreDropHud.reset();
    }

    public static void render(GuiGraphicsExtractor g, DeltaTracker dt) {
        Minecraft mc = Minecraft.getInstance();
        Player p = mc.player;
        if (p == null || p.isSpectator()) return;
        // Vertical armour column, bottom aligned with the slot row.
        // Trinkets / relics sit right of the armour column (user), so it starts left of them when they are on.
        int right = Settings.TRINKET_HUD.get()
                ? TrinketHud.columnX(g) - 6
                : g.guiWidth() / 2 - EnergyHud.FRAME_OFFSET - EnergyHud.FRAME_W - 8;
        int x = right - 32, rowH = 14;
        int bottom = ActionBar.top(g) + ActionBar.SLOT, y0 = GearRows.top(bottom, rowH), y = y0;
        if (Settings.GEAR_HUD.get()) {
            HudPos.push(g, "armor");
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
                StatPanel.icon(g, st, x, y, ICON);
                text(g, mc, Math.round(d * 100) + "%", x + 15, y + 3, colour(d));
                y += rowH;
            }
            HudPos.pop(g);
            HudPos.bounds("armor", x - 1, y0 - 1, 34, GearRows.ORDER.size() * rowH + 1);
        }
        // Right of the 1–9 slots (past the off-hand slot for left-handed players), on the slot row: pouch, hearthstone.
        x = g.guiWidth() / 2 + (ActionBar.on() ? ActionBar.rowWidth() / 2 : 91) + 6;
        if (mc.options.mainHand().get() == HumanoidArm.LEFT
                && !p.getOffhandItem().isEmpty()) x += ActionBar.SLOT + 6;
        y = ActionBar.top(g) + 3;
        int x0 = x;
        HudPos.push(g, "pouch");
        if (Settings.POUCH_HUD.get()) {
            refreshPouches(p, mc.level != null ? mc.level.getGameTime() : 0);
            if (pouchCount > 0 || HudPos.editing()) {
                if (POUCH_ICON == null) POUCH_ICON = new ItemStack(Items.INK_SAC);
                StatPanel.icon(g, POUCH_ICON, x, y, ICON);
                text(g, mc, "\u00a77Pouch", x + 15, y, 0xFFAAAAAA);
                String v = "\u00a7f" + String.format("%,d", pouchGems) + "\u00a77/" + String.format("%,d", pouchCap);
                text(g, mc, v, x + 15, y + 6, pouchGems >= pouchCap ? 0xFFFF5555 : 0xFFFFFFFF);
                x += 15
                        + Math.max(24, (int)
                                Math.ceil(mc.font.width(String.format("%,d/%,d", pouchGems, pouchCap)) * TXT))
                        + 8;
            }
        }
        if (Settings.HEARTH_HUD.get()) x = Hearthstone.render(g, mc, p, x, y);
        x = OreDropHud.render(g, mc, p, x, y);
        HudPos.pop(g);
        HudPos.bounds("pouch", x0 - 1, y - 1, Math.max(40, x - x0), 14);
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

    private static int colour(float d) {
        return d > 0.5F ? 0xFF55FF55 : d > 0.2F ? 0xFFFFFF55 : 0xFFFF5555;
    }

    static void text(GuiGraphicsExtractor g, Minecraft mc, String s, int x, int y, int c) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(TXT, TXT);
        g.text(mc.font, s, 0, 0, c, true);
        g.pose().popMatrix();
    }

    private GearHud() {}
}
