package com.drtheory.companion.platform.mixin;

import com.drtheory.companion.core.diag.CrashSection;
import net.minecraft.SystemReport;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Adds the "DRT Companion" lines (version, launch id, guard states, top failures, upgrade state) to the game's "System
 * Details" of every crash report. The text comes from {@link CrashSection}, which never throws; the catch here is for the
 * rest: a failure in the crash path must not hide the crash.
 */
@Mixin(SystemReport.class)
public abstract class SystemReportMixin {

    @Shadow
    public abstract void setDetail(String name, String value);

    @Inject(method = "<init>", at = @At("TAIL"))
    private void drt$section(CallbackInfo ci) {
        try {
            CrashSection.details().forEach(this::setDetail);
        } catch (Throwable t) {
            // the crash report goes on without our lines
        }
    }
}
