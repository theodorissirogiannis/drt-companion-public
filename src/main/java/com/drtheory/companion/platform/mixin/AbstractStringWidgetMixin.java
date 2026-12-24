package com.drtheory.companion.platform.mixin;

import com.drtheory.companion.platform.dialog.DialogText;
import net.minecraft.client.gui.ActiveTextCollector;
import net.minecraft.client.gui.components.AbstractStringWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * A text widget of a server dialog's body draws through the collector it is given; while the mod draws the buttons of a smith's or
 * the Enchanter's dialog itself, the art of DR's own buttons (glyph runs in its fonts) is left out of that draw. Only the draw: the
 * widget's click and hover use its own collectors.
 */
@Mixin(AbstractStringWidget.class)
public abstract class AbstractStringWidgetMixin {

    @ModifyArg(
            method = "extractWidgetRenderState",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/client/gui/components/AbstractStringWidget;visitLines(Lnet/minecraft/client/gui/ActiveTextCollector;)V"))
    private ActiveTextCollector drt$hideButtonArt(ActiveTextCollector real) {
        return DialogText.drawing((AbstractStringWidget) (Object) this, real);
    }
}
