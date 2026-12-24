package com.drtheory.companion.platform.mixin;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.dialog.DialogScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Hides the warning button ("this screen was made by the server") of every server dialog. The button is only made invisible:
 * the title's layout still reserves its place, so the title stays centred where it was.
 */
@Mixin(DialogScreen.class)
public abstract class DialogScreenMixin {

    @Inject(method = "createWarningButton", at = @At("RETURN"))
    private void drt$hideWarning(CallbackInfoReturnable<Button> cir) {
        Button b = cir.getReturnValue();
        if (b != null) {
            b.visible = false;
            b.active = false;
        }
    }
}
