package com.drtheory.companion.feature.map.obs.chests;

import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.api.v0.TickGate;
import com.drtheory.companion.api.v0.fact.ChestDiscovered;
import com.drtheory.companion.api.v0.fact.ChestOpened;
import com.drtheory.companion.api.v0.fact.ChestRewarded;
import com.drtheory.companion.api.v0.fact.ChestSeen;
import com.drtheory.companion.api.v0.fact.ChestStateChanged;
import com.drtheory.companion.core.config.AdvancedMapSettings;
import com.drtheory.companion.core.domain.ChestFinder;
import com.drtheory.companion.core.io.Schema;
import com.drtheory.companion.feature.map.MapPerfKeys;
import com.drtheory.companion.feature.map.obs.api.ObsCategory;
import java.util.List;
import java.util.Map;

/** The chests' part of the map's observation lifecycle: the chest facts, the save tick, the saves and the pack file. */
public final class ChestObs implements ObsCategory {

    public static final ChestObs INSTANCE = new ChestObs();

    private static final int ORDER = 170;

    @Override
    public Map<String, Schema> packFiles() {
        return Map.of("chests.json", ChestStore.SCHEMA);
    }

    @Override
    public void init(ModuleContext ctx) {
        ChestObserver.init(ctx);
    }

    @Override
    public void facts(ModuleContext.Facts facts) {
        facts.subscribe(
                ChestDiscovered.class,
                "chest-discovered",
                f -> ChestObserver.discovered(new ChestFinder.Found(f.x(), f.y(), f.z(), f.block()), f.type()));
        facts.subscribe(ChestOpened.class, "chest-opened", f -> ChestObserver.openedNear(f.x(), f.y(), f.z()));
        facts.subscribe(ChestRewarded.class, "chest-rewarded", f -> ChestObserver.rewardMisc(f.x(), f.y(), f.z()));
        facts.subscribe(ChestSeen.class, "chest-seen", ChestObs::chestSeen);
        facts.subscribe(
                ChestStateChanged.class,
                "chest-state",
                f -> ChestObserver.chestState(f.x(), f.y(), f.z(), f.block(), f.state(), f.ominous()));
    }

    /** A scanned chest block is a world sample: "Pause world sampling" keeps it out of the map's chest records. */
    private static void chestSeen(ChestSeen f) {
        if (AdvancedMapSettings.sampling())
            ChestObserver.chestSeen(f.x(), f.y(), f.z(), f.block(), f.state(), f.ominous());
    }

    @Override
    public List<Tick> ticks() {
        return List.of(
                new Tick("chest-observer", ORDER, TickGate.SAMPLING, MapPerfKeys.OBS_SAVE.id(), ChestObserver::tick));
    }

    @Override
    public void saveNow(String world) {
        ChestObserver.saveNow(world);
    }

    @Override
    public String leaveRow() {
        return "chest-observer";
    }

    @Override
    public void onDisconnect() {
        ChestObserver.saveAll();
    }
}
