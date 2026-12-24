package com.drtheory.companion.app.host;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;

/** The Fabric side of {@link ResourceReloads}: the one place a reload listener is registered with the game. */
final class FabricResources {

    /** The latest listener of each id: the game takes an id once, so a module that registers again (tests start several hosts) replaces its listener. */
    private static final Map<String, Consumer<ResourceManager>> LISTENERS = new ConcurrentHashMap<>();

    static void register(String id, Consumer<ResourceManager> listener) {
        if (LISTENERS.put(id, listener) != null) return;
        ResourceLoader.get(PackType.CLIENT_RESOURCES)
                .registerReloadListener(
                        Identifier.fromNamespaceAndPath("drtcompanion", id),
                        (ResourceManagerReloadListener) rm -> LISTENERS.get(id).accept(rm));
    }

    private FabricResources() {}
}
