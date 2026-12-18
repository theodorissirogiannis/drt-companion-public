package com.drtheory.companion.platform;

import com.drtheory.companion.core.config.ModInfo;
import net.fabricmc.loader.api.FabricLoader;

/** The jar's version (fabric.mod.json, filled from gradle.properties); "dev" outside a launched game. */
public final class ModVersion {

    public static final String VERSION = FabricLoader.getInstance()
            .getModContainer(ModInfo.MODID)
            .map(c -> c.getMetadata().getVersion().getFriendlyString())
            .orElse("dev");

    private ModVersion() {}
}
