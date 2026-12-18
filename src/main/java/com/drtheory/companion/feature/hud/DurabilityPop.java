package com.drtheory.companion.feature.hud;

import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.core.text.Strip;
import com.drtheory.companion.platform.item.DrItem;
import com.drtheory.companion.platform.item.DrTags;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Low durability, impossible to miss: once a worn / held piece is at or below 35 % (DR warns from about there:
 * "**28% DURABILITY left on your Royal Full Helmet**"), every further 1 % lost pops its icon in the middle of the
 * screen — it hits big, settles and fades over ~1.2 s with the % under it.
 */
public final class DurabilityPop {

    static final int LOW = 35;
    private static final EquipmentSlot[] SLOTS = {
        EquipmentSlot.HEAD,
        EquipmentSlot.CHEST,
        EquipmentSlot.LEGS,
        EquipmentSlot.FEET,
        EquipmentSlot.MAINHAND,
        EquipmentSlot.OFFHAND
    };
    private static final long POP_MS = 1200L;
    private static final Map<EquipmentSlot, Integer> LAST = new EnumMap<>(EquipmentSlot.class);
    private static final Map<EquipmentSlot, String> LAST_ID = new EnumMap<>(EquipmentSlot.class);
    private static ItemStack popItem = ItemStack.EMPTY;
    private static int popPct;
    private static long popAt;

    /** DR's chat warning names the piece: pop it straight away. */
    public static void warn(String name, int pct) {
        Player p = Minecraft.getInstance() == null ? null : Minecraft.getInstance().player;
        if (p == null) return;
        for (EquipmentSlot s : SLOTS) {
            ItemStack st = p.getItemBySlot(s);
            if (!st.isEmpty() && Strip.strip(st.getHoverName().getString()).contains(name)) {
                pop(st, pct);
                return;
            }
        }
    }

    private static void pop(ItemStack st, int pct) {
        if (!Settings.DURABILITY_POP.get()) return;
        popItem = st.copyWithCount(1);
        popPct = pct;
        popAt = System.currentTimeMillis();
    }

    /** Client tick: watch the % of every worn / held piece; pop on each 1 % drop at or below LOW. */
    public static void tick(Minecraft mc) {
        Player p = mc.player;
        if (p == null) {
            LAST.clear();
            LAST_ID.clear();
            return;
        }
        for (EquipmentSlot s : SLOTS) {
            ItemStack st = p.getItemBySlot(s);
            float d = DrItem.durability(st);
            if (d < 0) {
                LAST.remove(s);
                continue;
            }
            String id = DrItem.str(st, DrTags.DUPE);
            int pct = (int) Math.floor(d * 100);
            Integer last = LAST.get(s);
            boolean same = id != null ? id.equals(LAST_ID.get(s)) : last != null;
            if (same && last != null && pct < last && pct <= LOW) pop(st, pct);
            LAST.put(s, pct);
            LAST_ID.put(s, id);
        }
    }

    public static void render(GuiGraphicsExtractor g, DeltaTracker dt) {
        long age = System.currentTimeMillis() - popAt;
        boolean preview = HudPos.editing();
        if ((popItem.isEmpty() || age > POP_MS) && !preview) return;
        if (preview && (popItem.isEmpty() || age > POP_MS)) age = 300;
        Minecraft mc = Minecraft.getInstance();
        ItemStack st = popItem.isEmpty() ? new ItemStack(Items.IRON_CHESTPLATE) : popItem;
        float t = age / (float) POP_MS;
        // Hit: 4× for the first 15 %, settle to 3×, fade out over the last 40 %.
        float scale = t < 0.15F ? 4F - t / 0.15F : 3F;
        float alpha = t > 0.6F ? 1F - (t - 0.6F) / 0.4F : 1F;
        int cx = g.guiWidth() / 2, cy = g.guiHeight() / 2 - EnergyHud.R - 34;
        HudPos.push(g, "durability");
        int a = (int) (alpha * 0xA0);
        g.fill(cx - 30, cy - 26, cx + 30, cy + 34, a << 24 | 0x2A0A0A);
        g.pose().pushMatrix();
        g.pose().translate(cx - 8 * scale, cy - 8 * scale - 2);
        g.pose().scale(scale, scale);
        g.item(st, 0, 0);
        g.pose().popMatrix();
        String txt = popPct + "% durability";
        EnergyHud.label(g, mc.font, "§c§l" + txt, cx - (int) (mc.font.width(txt) * 0.8F / 2), cy + 24, 0.8F, false);
        HudPos.pop(g);
        HudPos.bounds("durability", cx - 30, cy - 26, 60, 60);
    }

    private DurabilityPop() {}
}
