package com.drtheory.companion.feature.hud;

import com.drtheory.companion.core.config.Settings;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

/**
 * Riding: the mount's HP as a bar like the player's (%, x / X HP) — its jump charge is the top ability bar (AbilityTimers),
 * right above the HP / EXP frame. Replaces the vanilla mount hearts / jump bar while on.
 */
public final class MountHud {

    static final int H = 18;

    public static boolean riding(Minecraft mc) {
        return Settings.MOUNT_HUD.get() && mc.player != null && mc.player.getVehicle() instanceof LivingEntity;
    }

    public static void render(GuiGraphicsExtractor g, DeltaTracker dt) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (!Settings.MOUNT_HUD.get() || p == null || HudPos.hiddenByScreen(mc)) return;
        Entity v = p.getVehicle();
        boolean preview = HudPos.editing() && !(v instanceof LivingEntity);
        if (!(v instanceof LivingEntity) && !preview) return;
        int x = g.guiWidth() / 2 - EnergyHud.FRAME_OFFSET - EnergyHud.FRAME_W, y = ActionBar.frameTop(g) - H - 4;
        float hp = preview ? 40 : ((LivingEntity) v).getHealth(),
                maxHp = preview ? 53 : ((LivingEntity) v).getMaxHealth();
        String name = preview ? "Mount" : v.getName().getString();
        HudPos.push(g, "mount");
        EnergyHud.label(g, mc.font, "§6" + name, x + 1, y, 0.65F, false);
        float frac = maxHp > 0 ? hp / maxHp : 0;
        EnergyHud.bar(
                g,
                mc.font,
                x,
                y + 7,
                EnergyHud.FRAME_W,
                9,
                frac,
                EnergyHud.alpha(0xFF92400E),
                EnergyHud.alpha(0xFFD97706),
                Math.round(frac * 100) + "%",
                String.format("%.0f / %.0f HP", Math.ceil(hp), Math.ceil(maxHp)));
        // The jump charge is the top bar of the ability / combat / cast stack under the crosshair (AbilityTimers).
        HudPos.pop(g);
        HudPos.bounds("mount", x, y, EnergyHud.FRAME_W, H);
    }

    private MountHud() {}
}
