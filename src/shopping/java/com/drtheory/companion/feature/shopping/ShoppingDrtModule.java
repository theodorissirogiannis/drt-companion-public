package com.drtheory.companion.feature.shopping;

import com.drtheory.companion.api.v0.DrtModule;
import com.drtheory.companion.api.v0.InputFailure;
import com.drtheory.companion.api.v0.InputPhase;
import com.drtheory.companion.api.v0.MenuEntry;
import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.api.v0.ModuleDescriptor;
import com.drtheory.companion.api.v0.TickGate;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.core.wipe.WipeReloads;
import com.drtheory.companion.feature.shopping.markers.api.ShopMarkerPlaces;
import com.drtheory.companion.feature.shopping.prices.api.Prices;
import com.drtheory.companion.platform.input.SessionLeft;
import com.drtheory.companion.platform.map.MapPlaces;
import java.util.List;
import net.minecraft.client.Minecraft;

/**
 * The shopping module: the shop panel, the shop tick, the floating shop markers, the trade log (the system-line listener and
 * the Buy dialog hook), the shop close listeners and the {@link MapPlaces} service that gives the map the marked shops. The
 * shop log is read at start and again after a wipe restore ({@link WipeReloads}), whether the module is on or not.
 */
public final class ShoppingDrtModule implements DrtModule {

    /** The module id, {@code drtcompanion:shopping}. */
    public static final Id ID = Id.of("shopping");

    /** The official tick position (after {@code entities}) and HUD position (second of the world overlay). */
    static final int TICK_ORDER = 70;

    @Override
    public ModuleDescriptor descriptor() {
        return new ModuleDescriptor(
                        ID,
                        "module.shopping",
                        ModuleDescriptor.Stage.STABLE,
                        "0",
                        List.of(),
                        List.of(),
                        true,
                        ModuleDescriptor.Activation.SESSION)
                .withOrder(80);
    }

    @Override
    public void register(ModuleContext ctx) {
        ShopsScreen.register(ctx);
        ctx.menus()
                .tab(
                        new MenuEntry(Id.of("shopping", "shops"), ID, "drtcompanion.tab.shops", null, from -> {
                            net.minecraft.client.gui.screens.Screen s = ctx.ui().screen(ShopsScreen.ID, from);
                            return s != null ? s : from;
                        }),
                        "shops",
                        40);
        ShopSettings.register(ctx);
        ShoppingModule.init(ctx);
        ShoppingModule.wire();
        ctx.services().provide(MapPlaces.class, ShopMarkerPlaces.create());
        // The trade rows read the system lines in the order the host calls its listeners; they only write the shop log,
        // which
        // no other listener reads, so their place among the channel, refinery and death readers does not matter.
        ctx.chat().onSystemLine("shop-trades", ShopTrades::onChat);
        ShopLog.preload();
        WipeReloads.register("shopping", ShopLog::reload);
        ctx.ticks().every("shopping", TICK_ORDER, TickGate.NONE, () -> {
            ShoppingModule.tick(Minecraft.getInstance());
            Prices.tick();
        });
        // The price book belongs to the world: cleared when it is left, filled again from the history on a later tick.
        ctx.inputs()
                .row(
                        SessionLeft.class,
                        InputPhase.MONITOR,
                        "shop-prices",
                        "session-left:shop-prices",
                        InputFailure.PASS,
                        l -> {
                            Prices.forget();
                            return false;
                        });
    }
}
