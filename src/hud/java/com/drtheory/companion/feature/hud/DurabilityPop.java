package com.drtheory.companion.feature.hud;

import com.drtheory.companion.api.v0.HudPhase;
import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.api.v0.ui.UiAnchor;
import com.drtheory.companion.api.v0.ui.UiContribution;
import com.drtheory.companion.api.v0.ui.UiNode;
import com.drtheory.companion.api.v0.ui.UiSurface;
import com.drtheory.companion.api.v0.ui.VanillaPart;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.core.text.Strip;
import com.drtheory.companion.platform.item.DrItem;
import com.drtheory.companion.platform.item.DrTags;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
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
        if (!HudSettings.DURABILITY_POP.get()) return;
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

    /** The element's layout key and contribution id. */
    static final Id ID = Id.of("hud", "durability");

    /** The wash's size and the room round it for the item at its largest (4x) and the label. */
    private static final int WASH = 60, PAD_Y = 8, CANVAS = WASH + 2 * PAD_Y;

    /** The wash's centre inside the canvas (the old pixel maths' crosshair-relative point). */
    private static final int CX = CANVAS / 2, CY = PAD_Y + 26;

    /** The pop as a contribution: its wash sits above the crosshair, above the crescents. */
    static UiContribution contribution() {
        return UiContribution.of(
                        ID,
                        UiSurface.OVERLAY,
                        UiAnchor.to(
                                VanillaPart.CROSSHAIR,
                                UiAnchor.Edge.CENTER,
                                UiAnchor.Edge.TOP,
                                0,
                                -(EnergyHud.R + 34 + 26 + PAD_Y)),
                        52,
                        DurabilityPop::model)
                .underScreens()
                .inPhase(HudPhase.PANELS);
    }

    private static UiNode model() {
        long age = System.currentTimeMillis() - popAt;
        if ((popItem.isEmpty() || age > POP_MS) && !HudView.editing()) return null;
        return new UiNode.Canvas("durability", CANVAS, CANVAS, (g, w, h, pt) -> draw(g));
    }

    private static void draw(Painter g) {
        long age = System.currentTimeMillis() - popAt;
        boolean preview = HudView.editing();
        if (preview && (popItem.isEmpty() || age > POP_MS)) age = 300;
        Minecraft mc = Minecraft.getInstance();
        ItemStack st = popItem.isEmpty() ? new ItemStack(Items.IRON_CHESTPLATE) : popItem;
        float t = age / (float) POP_MS;
        // Hit: 4× for the first 15 %, settle to 3×, fade out over the last 40 %.
        float scale = t < 0.15F ? 4F - t / 0.15F : 3F;
        float alpha = t > 0.6F ? 1F - (t - 0.6F) / 0.4F : 1F;
        int cx = CX, cy = CY;
        int a = (int) (alpha * 0xA0);
        g.fill(cx - 30, cy - 26, WASH, WASH, HudTokens.DURABILITY_WASH.withAlphaByte(a));
        g.pushPose();
        g.translate(cx - 8 * scale, cy - 8 * scale - 2);
        g.scale(scale, scale);
        g.stack(st, 0, 0);
        g.popPose();
        String txt = popPct + "% durability";
        EnergyHud.label(g, "§c§l" + txt, cx - (int) (mc.font.width(txt) * 0.8F / 2), cy + 24, 0.8F, false);
    }

    private DurabilityPop() {}
}
