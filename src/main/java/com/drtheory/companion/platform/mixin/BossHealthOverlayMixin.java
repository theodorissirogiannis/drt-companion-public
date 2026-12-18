package com.drtheory.companion.platform.mixin;

import com.drtheory.companion.platform.GameHooks;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.gui.components.BossHealthOverlay;
import net.minecraft.client.gui.components.LerpingBossEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Hides the boss bars DRT draws restyled: see {@link GameHooks}. */
@Mixin(BossHealthOverlay.class)
public abstract class BossHealthOverlayMixin {

    @WrapOperation(
            method = "extractRenderState",
            at = @At(value = "INVOKE", target = "Ljava/util/Map;values()Ljava/util/Collection;"))
    private Collection<LerpingBossEvent> drt$visible(
            Map<UUID, LerpingBossEvent> events, Operation<Collection<LerpingBossEvent>> original) {
        return GameHooks.visibleBars(events, original.call(events));
    }
}
