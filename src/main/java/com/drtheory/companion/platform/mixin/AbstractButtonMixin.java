package com.drtheory.companion.platform.mixin;

import com.drtheory.companion.platform.dialog.DialogLook;
import net.minecraft.client.gui.ActiveTextCollector;
import net.minecraft.client.gui.components.AbstractButton;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** A button of a styled server dialog draws its label in the skin's text colour (the label of a dark vanilla button is white). */
@Mixin(AbstractButton.class)
public abstract class AbstractButtonMixin {

    @ModifyVariable(method = "extractDefaultLabel", at = @At("HEAD"), argsOnly = true)
    private ActiveTextCollector drt$labelColour(ActiveTextCollector real) {
        return DialogLook.label(real, ((AbstractButton) (Object) this).active);
    }
}
