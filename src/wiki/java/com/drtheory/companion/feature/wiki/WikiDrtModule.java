package com.drtheory.companion.feature.wiki;

import com.drtheory.companion.api.v0.DrtModule;
import com.drtheory.companion.api.v0.MenuEntry;
import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.api.v0.ModuleDescriptor;
import com.drtheory.companion.api.v0.ServiceRef;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.platform.wiki.WikiEnvs;
import java.util.List;

/**
 * The wiki module: the dungeon and guild wiki viewer. It has no tick, reset or HUD element; its menu entry opens the viewer
 * screen ({@link WikiScreen}), which reads the map's data through the host's {@link WikiEnvs} service. Its descriptor says {@code ALWAYS}: the viewer needs no session to be usable.
 */
public final class WikiDrtModule implements DrtModule {

    /** The module id, {@code drtcompanion:wiki}. */
    public static final Id ID = Id.of("wiki");

    @Override
    public ModuleDescriptor descriptor() {
        return new ModuleDescriptor(
                        ID,
                        "module.wiki",
                        ModuleDescriptor.Stage.STABLE,
                        "0",
                        List.of(),
                        List.of(Id.of("map")),
                        true,
                        ModuleDescriptor.Activation.ALWAYS)
                .withOrder(100);
    }

    @Override
    public void register(ModuleContext ctx) {
        ServiceRef<WikiEnvs> envs = ctx.services().ref(WikiEnvs.class);
        WikiScreen.register(ctx, envs);
        MenuEntry viewer = new MenuEntry(Id.of("wiki", "viewer"), ID, "drtcompanion.menuButtons.wiki", null, from -> {
            net.minecraft.client.gui.screens.Screen s = ctx.ui().screen(WikiScreen.ID, from);
            return s != null ? s : from;
        });
        ctx.menus().tab(viewer, WikiScreen.MENU_TAB, 80); // the tab row's last tab, after Dry (70)
    }
}
