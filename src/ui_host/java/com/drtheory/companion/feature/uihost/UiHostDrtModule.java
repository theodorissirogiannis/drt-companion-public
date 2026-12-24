package com.drtheory.companion.feature.uihost;

import com.drtheory.companion.api.v0.DrtModule;
import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.api.v0.ModuleDescriptor;
import com.drtheory.companion.core.id.Id;
import java.util.List;

/**
 * The standard UI host as a module: it offers {@link StandardUiHost} and nothing else. It is required (it has no switch, and
 * safe mode and a bisect leave it on) so a contribution always has a host to draw it; another module can offer a host and
 * the player picks it in the Modules tab (it applies at the next launch).
 */
public final class UiHostDrtModule implements DrtModule {

    /** The module id, {@code drtcompanion:ui_host}. */
    public static final Id ID = Id.of("ui_host");

    @Override
    public ModuleDescriptor descriptor() {
        return new ModuleDescriptor(
                        ID,
                        "module.ui_host",
                        ModuleDescriptor.Stage.EXPERIMENTAL,
                        "0",
                        List.of(),
                        List.of(),
                        true,
                        ModuleDescriptor.Activation.ALWAYS)
                .withOrder(5)
                .withRequired();
    }

    @Override
    public void register(ModuleContext ctx) {
        ctx.ui().host(new StandardUiHost());
    }
}
