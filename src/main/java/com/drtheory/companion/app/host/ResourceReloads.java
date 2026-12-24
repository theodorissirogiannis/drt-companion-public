package com.drtheory.companion.app.host;

import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.core.io.Guard;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.server.packs.resources.ResourceManager;

/**
 * The resource-reload listeners of the modules. Each is registered with the game at once ({@link Registrar}, under
 * {@code drtcompanion:<id>}) and runs, while its owner is active, under the failure guard.
 */
public final class ResourceReloads {

    /** Registers a listener with the game. */
    public interface Registrar {
        /** Registers {@code listener} under {@code drtcompanion:<id>}. */
        void register(String id, Consumer<ResourceManager> listener);
    }

    private final Predicate<Id> active;
    private final Guard guard;
    private final Registrar registrar;

    /** {@code registrar} registers a listener with the game. */
    public ResourceReloads(Predicate<Id> active, Guard guard, Registrar registrar) {
        this.active = active;
        this.guard = guard;
        this.registrar = registrar;
    }

    /** The reload listeners of the running game. */
    static ResourceReloads running(Predicate<Id> active) {
        return new ResourceReloads(active, Guard.shared(), FabricResources::register);
    }

    /** Registers {@code reload} for {@code owner}. */
    void add(Id owner, String id, Consumer<ResourceManager> reload) {
        registrar.register(id, rm -> {
            if (active.test(owner)) guard.run("hook:reload:" + id, () -> reload.accept(rm));
        });
    }
}
