package com.drtheory.companion.feature.hud;

import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.platform.item.DrItem;
import com.drtheory.companion.platform.item.DrTags;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Potion charges, like the hearthstone tracker: "Potions 3/5 · 0:50". DR shows "[3/5] Potions: [50s]" on the action
 * bar while a charge is recharging (AbilityTimers hides that segment and feeds it here); when the segment has been
 * gone for a few seconds you are back at full. Sits right of the 8–9 slot pair, next to slot 8.
 * Icon: the potion in slot 8 if there is one (its own tier / form texture), else the last potion you drank, else
 * the first potion in your hotbar.
 * Since the 2026-11 update DR shows no action-bar text: while a charge recharges its status row draws a health-potion
 * slot with the charges left ("4") and an overlay shrinking over the recharge; time left = overlay × the recharge
 * length (DrSlots: learned, 60 s until then; max charges learned, default 5).
 */
public final class PotionHud {

    private static int cur = -1, max = 5;
    private static long nextAt, seenAt;
    private static ItemStack lastUsed = ItemStack.EMPTY;

    /** On disconnect: the charges, the recharge and the remembered potion are forgotten (DR sends them again). */
    public static void reset() {
        cur = -1;
        max = 5;
        nextAt = 0;
        seenAt = 0;
        lastUsed = ItemStack.EMPTY;
    }

    /** "[3/5] Potions: [50s]". */
    public static void update(int c, int m, int secs) {
        long now = System.currentTimeMillis();
        if (cur >= 0 && c < cur) {
            lastUsedFromHotbar();
        }
        cur = c;
        max = m;
        long next = now + secs * 1000L;
        if (Math.abs(next - nextAt) > 1000L) nextAt = next;
        seenAt = now;
    }

    /** A potion charge was just spent: remember the potion that is gone from the selected slot's neighbourhood. */
    private static void lastUsedFromHotbar() {
        Player p = Minecraft.getInstance().player;
        if (p == null) return;
        ItemStack held = p.getMainHandItem();
        if ("POTION".equals(DrItem.str(held, DrTags.TYPE))) lastUsed = held.copyWithCount(1);
    }

    private static ItemStack icon(Player p) {
        Inventory inv = p.getInventory();
        ItemStack s8 = inv.getItem(7);
        if ("POTION".equals(DrItem.str(s8, DrTags.TYPE))) return s8;
        if (!lastUsed.isEmpty()) return lastUsed;
        for (int i = 0; i < 9; i++) if ("POTION".equals(DrItem.str(inv.getItem(i), DrTags.TYPE))) return inv.getItem(i);
        return new ItemStack(Items.POTION);
    }

    public static void render(GuiGraphicsExtractor g, DeltaTracker dt) {
        Minecraft mc = Minecraft.getInstance();
        Player p = mc.player;
        if (!Settings.POTION_HUD.get() || p == null || p.isSpectator() || HudPos.hiddenByScreen(mc)) return;
        long now = System.currentTimeMillis();
        boolean recharging = cur >= 0 && now - seenAt < 3000L;
        int mx = max;
        long next = nextAt;
        DrSlots.Cd dr = DrSlots.get("potion_health");
        if (DrSlots.active()) { // DR's slot: present = recharging, its count = charges left, its overlay = time left
            mx = DrSlots.potionMax();
            recharging = dr.present && dr.count >= 0;
            cur = recharging ? dr.count : mx;
            float left = dr.secondsLeft();
            next = recharging && left >= 0 ? now + (long) (left * 1000) : -1;
        }
        if (cur < 0 && !HudPos.editing() && !hasPotion(p)) return;
        int c = recharging ? cur : mx;
        int[] at = ActionBar.slot8(g);
        int x = at[0], y = at[1];
        HudPos.push(g, "potions");
        g.fill(x, y, x + 54, y + ActionBar.BIG, 0x60101318);
        StatPanel.icon(g, icon(p), x + 2, y + 3, 1F);
        GearHud.text(g, mc, "§7Potions", x + 20, y + 4, 0xFFAAAAAA);
        String v = (c > 0 ? "§a" : "§c") + c + "§7/" + mx;
        if (recharging) {
            if (next < 0) v += " §8· §7" + Math.round(dr.remaining() * 100) + "%";
            else {
                long left = Math.max(0, next - now) / 1000L;
                v += " §8· §f" + (left / 60) + ":" + String.format("%02d", left % 60);
            }
        }
        GearHud.text(g, mc, v, x + 20, y + 12, 0xFFFFFFFF);
        HudPos.pop(g);
        HudPos.bounds("potions", x, y, 54, ActionBar.BIG);
    }

    private static boolean hasPotion(Player p) {
        for (int i = 0; i < 9; i++)
            if ("POTION".equals(DrItem.str(p.getInventory().getItem(i), DrTags.TYPE))) return true;
        return false;
    }

    private PotionHud() {}
}
