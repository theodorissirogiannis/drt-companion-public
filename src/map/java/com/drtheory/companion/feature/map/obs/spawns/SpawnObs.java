package com.drtheory.companion.feature.map.obs.spawns;

import com.drtheory.companion.api.v0.TickGate;
import com.drtheory.companion.api.v0.fact.MobKilled;
import com.drtheory.companion.core.io.Schema;
import com.drtheory.companion.feature.map.MapPerfKeys;
import com.drtheory.companion.feature.map.obs.api.ObsCategory;
import com.drtheory.companion.feature.map.obs.spawns.api.HotPromotions;
import com.drtheory.companion.platform.input.ParticleSeen;
import java.util.List;
import java.util.Map;

/** The spawn areas' and elites' part of the map's observation lifecycle: kills, the hot-zone particles, ticks, saves and the pack files. */
public final class SpawnObs implements ObsCategory {

    public static final SpawnObs INSTANCE = new SpawnObs();

    private static final int ORDER = 160;

    @Override
    public Map<String, Schema> packFiles() {
        return Map.of("spawns.json", SpawnStore.SCHEMA, "elites.json", EliteSpawns.SCHEMA);
    }

    @Override
    public List<Tick> ticks() {
        return List.of(
                new Tick("spawn-observer", ORDER, TickGate.SAMPLING, MapPerfKeys.SPAWNS.id(), SpawnObserver::tick));
    }

    @Override
    public void flush() {
        SpawnObserver.flush();
    }

    @Override
    public void saveNow(String world) {
        SpawnObserver.saveNow(world);
    }

    @Override
    public String leaveRow() {
        return "spawn-observer";
    }

    @Override
    public void onDisconnect() {
        SpawnObserver.onDisconnect();
    }

    @Override
    public void onKill(MobKilled k) {
        SpawnObserver.onKill(k.uuid(), k.x(), k.y(), k.z());
    }

    @Override
    public Row particleRow() {
        return new Row("hot-promotions", "hot-promotions");
    }

    @Override
    public void onParticle(ParticleSeen p) {
        HotPromotions.SHARED.onParticle(p.type(), p.x(), p.y(), p.z(), p.count(), p.atMillis());
    }
}
