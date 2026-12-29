package com.drtheory.companion.feature.maptools;

import com.drtheory.companion.api.v0.DrtModule;
import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.api.v0.ModuleDescriptor;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.feature.map.view.MapToolsHook;
import com.drtheory.companion.feature.maptools.export.PackExport;
import com.drtheory.companion.feature.maptools.packs.ZipPackSources;
import com.drtheory.companion.feature.maptools.view.MapToolsImpl;
import com.drtheory.companion.feature.maptools.view.PackVersionScreen;
import java.util.List;

/**
 * The maintainer map tools (not part of the shipped jar): the region paint mode with its Dev view, the Export / Rescan 5x5 / Sources buttons
 * and the pack version screen. It requires the map module and plugs into the map screen through {@link MapToolsHook}; without it the map has
 * no tool buttons, no paint mode and no Dev view. Build it in with {@code -Pdrt.modules=all,maptools}.
 */
public final class MaptoolsDrtModule implements DrtModule {

    /** The module id, {@code drtcompanion:maptools}. */
    public static final Id ID = Id.of("maptools");

    @Override
    public ModuleDescriptor descriptor() {
        return new ModuleDescriptor(
                        ID,
                        "module.maptools",
                        ModuleDescriptor.Stage.EXPERIMENTAL,
                        "0",
                        List.of(Id.of("map")),
                        List.of(),
                        true,
                        ModuleDescriptor.Activation.ALWAYS,
                        Id.of("map"))
                .withOrder(55);
    }

    @Override
    public void register(ModuleContext ctx) {
        MaptoolsSettings.register(ctx);
        MapToolsHook.install(new MapToolsImpl());
        PackVersionScreen.register(ctx);
        ZipPackSources.register(ctx);
        ctx.ticks().every("maptools.export-report", () -> {
            PackExport.reportExport();
            ZipPackSources.tick();
        });
    }
}
