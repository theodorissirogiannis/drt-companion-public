package com.drtheory.companion.feature.dry;

import com.drtheory.companion.api.v0.DrtModule;
import com.drtheory.companion.api.v0.MenuEntry;
import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.api.v0.ModuleDescriptor;
import com.drtheory.companion.api.v0.TickGate;
import com.drtheory.companion.core.domain.event.DungeonBinChanged;
import com.drtheory.companion.core.domain.stats.LootFacts;
import com.drtheory.companion.core.dry.DryFacts;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.platform.run.PastActivity;
import java.util.List;

/**
 * The dry module: the dry-streak tracker's tick, its forgetting on disconnect and its save on exit. Capture announces
 * what the tally counts as {@code DryFacts} and provides the recorded history ({@code PastActivity}), so the module requires {@code capture}. The dry screen opens from
 * the menu ({@code app.menu}).
 */
public final class DryDrtModule implements DrtModule {

    /** The module id, {@code drtcompanion:dry}. */
    public static final Id ID = Id.of("dry");

    /** The official tick position (after {@code death-messages}); {@code FeaturesTest} pins the sequence. */
    static final int TICK_ORDER = 290;

    @Override
    public ModuleDescriptor descriptor() {
        return new ModuleDescriptor(
                        ID,
                        "module.dry",
                        ModuleDescriptor.Stage.STABLE,
                        "0",
                        List.of(Id.of("capture")),
                        List.of(),
                        true,
                        ModuleDescriptor.Activation.SESSION)
                .withOrder(42);
    }

    @Override
    public void register(ModuleContext ctx) {
        DrySettings.register(ctx);
        DryScreen.register(ctx);
        ctx.menus()
                .tab(
                        new MenuEntry(Id.of("dry", "screen"), ID, "drtcompanion.tab.dry", null, from -> {
                            net.minecraft.client.gui.screens.Screen s = ctx.ui().screen(DryScreen.ID, from);
                            return s != null ? s : from;
                        }),
                        "dry",
                        70,
                        DrySettings.DRY_TRACKER::get); // the Dry tab is hidden while the tracker is off
        DryLive.past(ctx.services().ref(PastActivity.class));
        ctx.facts().subscribe(DryFacts.Kill.class, "dry-kill", DryLive::onKill);
        ctx.facts().subscribe(DryFacts.EliteKill.class, "dry-elite-kill", DryLive::onEliteKill);
        ctx.facts().subscribe(DryFacts.GearDrop.class, "dry-gear", DryLive::onGear);
        ctx.facts().subscribe(DryFacts.DungeonDone.class, "dry-dungeon", DryLive::onDungeon);
        sub(ctx, LootFacts.MobKill.class);
        sub(ctx, LootFacts.ItemFromKill.class);
        sub(ctx, LootFacts.TreasureScroll.class);
        sub(ctx, LootFacts.Proc.class);
        sub(ctx, LootFacts.ProfessionTreasure.class);
        sub(ctx, LootFacts.OreMined.class);
        sub(ctx, LootFacts.FishCaught.class);
        sub(ctx, LootFacts.TitanKilled.class);
        sub(ctx, LootFacts.TrinketResult.class);
        sub(ctx, LootFacts.DungeonResult.class);
        ctx.facts().subscribe(DungeonBinChanged.class, "dry-collection-bin", event -> DryLive.binChanged());
        ctx.lifecycle().onReset("dry-live", DryLive::reset);
        ctx.lifecycle().onStop("dry-live-flush", DryLive::flush);
        ctx.ticks().every("dry", TICK_ORDER, TickGate.NONE, DryLive::tick);
    }

    private static <T extends LootFacts> void sub(ModuleContext ctx, Class<T> type) {
        ctx.facts().subscribe(type, "dry-" + type.getSimpleName(), DryLive::onLoot);
    }
}
