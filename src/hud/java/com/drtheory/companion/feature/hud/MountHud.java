package com.drtheory.companion.feature.hud;

import com.drtheory.companion.api.v0.HudPhase;
import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.api.v0.ui.UiAnchor;
import com.drtheory.companion.api.v0.ui.UiContribution;
import com.drtheory.companion.api.v0.ui.UiNode;
import com.drtheory.companion.api.v0.ui.UiSurface;
import com.drtheory.companion.api.v0.ui.VanillaPart;
import com.drtheory.companion.core.id.Id;
import java.util.Locale;
import net.minecraft.client.Minecraft;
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
        return HudSettings.MOUNT_HUD.get() && mc.player != null && mc.player.getVehicle() instanceof LivingEntity;
    }

    /** The element's layout key and contribution id: the key the player's saved offset has always had. */
    static final Id ID = Id.of("hud", "mount");

    /**
     * The bar as a contribution: its top-left sits left of the slot row's centre and above the frame row (the quest card,
     * the gap and the frame are {@code 2 + 20 + 8 + FRAME_H} high), in the panels phase, shown while the Mount HUD switch is
     * on.
     */
    static UiContribution contribution() {
        int dy = -(2 + 20 + 8 + EnergyHud.FRAME_H + H + 4);
        return UiContribution.of(
                        ID,
                        UiSurface.OVERLAY,
                        UiAnchor.to(
                                VanillaPart.HOTBAR,
                                UiAnchor.Edge.TOP,
                                UiAnchor.Edge.TOP_LEFT,
                                -EnergyHud.FRAME_OFFSET - EnergyHud.FRAME_W,
                                dy),
                        100,
                        MountHud::model)
                .visibleWhen(HudSettings.MOUNT_HUD)
                .inPhase(HudPhase.PANELS);
    }

    /** The bar for the vehicle (null: nothing to show); a sample while the Move HUD editor is open and nothing is ridden. */
    private static UiNode model() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null) return null;
        Entity v = p.getVehicle();
        boolean preview = HudView.editing() && !(v instanceof LivingEntity);
        if (!(v instanceof LivingEntity) && !preview) return null;
        float hp = preview ? 40 : ((LivingEntity) v).getHealth(),
                maxHp = preview ? 53 : ((LivingEntity) v).getMaxHealth();
        String name = preview ? "Mount" : v.getName().getString();
        return new UiNode.Canvas("mount", EnergyHud.FRAME_W, H, (pa, w, h, pt) -> draw(pa, name, hp, maxHp));
    }

    /** The bar at the painter's origin: the name, then the HP bar with the percentage and "x / X HP". */
    static void draw(Painter p, String name, float hp, float maxHp) {
        EnergyHud.label(p, "\u00a76" + name, 1, 0, 0.65F, false);
        float frac = maxHp > 0 ? hp / maxHp : 0;
        EnergyHud.bar(
                p,
                0,
                7,
                EnergyHud.FRAME_W,
                9,
                frac,
                HudTokens.MOUNT_BAR_DARK,
                HudTokens.MOUNT_BAR_LIGHT,
                Math.round(frac * 100) + "%",
                String.format(Locale.ROOT, "%.0f / %.0f HP", Math.ceil(hp), Math.ceil(maxHp)));
    }

    private MountHud() {}
}
