package com.drtheory.companion.feature.qol;

import com.drtheory.companion.platform.QolPolicy;
import com.drtheory.companion.ui.CoreTokens;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * The target crosshair: while the crosshair is on a living mob or player (not an armor stand) inside the player's
 * entity interaction range, vanilla's crosshair sprite is replaced by an X. Vanilla fills {@code Minecraft.hitResult}
 * with an {@link EntityHitResult} only for an entity whose hitbox the view ray crosses within that range
 * ({@code LocalPlayer.raycastHitResult}), so the hit result alone says "in reach and looked at". Vanilla's own
 * conditions for drawing a crosshair (first person, HUD shown) hold because the hook sits inside its crosshair method.
 * The attack indicator is drawn by vanilla after the sprite and stays. The drawing itself is {@link QolPolicy#paintCrosshair}.
 */
final class TargetCrosshair {

    private TargetCrosshair() {}

    /** The "is a target" rule on plain inputs. */
    static boolean isTarget(boolean entityHit, boolean living, boolean armorStand, boolean alive) {
        return entityHit && living && !armorStand && alive;
    }

    /** One pixel of the X, relative to its centre. */
    record Px(int dx, int dy) {}

    /** The pixels of an X whose arms span {@code size} px (rounded up to odd, at least 3), both diagonals, 1 px thick. */
    static List<Px> pixels(int size) {
        int half = Math.max(3, size | 1) / 2;
        List<Px> out = new ArrayList<>();
        for (int i = -half; i <= half; i++) {
            out.add(new Px(i, i));
            if (i != 0) out.add(new Px(i, -i));
        }
        return out;
    }

    static boolean aimedAtTarget(HitResult hit) {
        Entity e = hit instanceof EntityHitResult r ? r.getEntity() : null;
        return isTarget(e != null, e instanceof LivingEntity, e instanceof ArmorStand, e != null && e.isAlive());
    }

    /** The X to draw now (null: vanilla's crosshair): the setting is on and the crosshair is on a target. */
    static QolPolicy.CrosshairShape now() {
        if (!QolSettings.TARGET_CROSSHAIR.get()) return null;
        if (!aimedAtTarget(Minecraft.getInstance().hitResult)) return null;
        List<Px> px = pixels(QolSettings.TARGET_CROSSHAIR_SIZE.get());
        return new QolPolicy.CrosshairShape(
                px.stream().mapToInt(Px::dx).toArray(),
                px.stream().mapToInt(Px::dy).toArray(),
                CoreTokens.WHITE.argb());
    }
}
