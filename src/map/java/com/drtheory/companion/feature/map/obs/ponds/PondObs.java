package com.drtheory.companion.feature.map.obs.ponds;

import com.drtheory.companion.api.v0.TickGate;
import com.drtheory.companion.core.io.Schema;
import com.drtheory.companion.feature.map.MapPerfKeys;
import com.drtheory.companion.feature.map.obs.api.ObsCategory;
import java.util.List;
import java.util.Map;

/** The ponds' part of the map's observation lifecycle: the fishing chat, the sampling tick, the saves and the pack file. */
public final class PondObs implements ObsCategory {

    public static final PondObs INSTANCE = new PondObs();

    private static final int ORDER = 150;

    @Override
    public Map<String, Schema> packFiles() {
        return Map.of("ponds.json", PondStore.SCHEMA);
    }

    @Override
    public List<Tick> ticks() {
        return List.of(new Tick("pond-observer", ORDER, TickGate.SAMPLING, MapPerfKeys.PONDS.id(), PondObserver::tick));
    }

    @Override
    public void flush() {
        PondObserver.flush();
    }

    @Override
    public void saveNow(String world) {
        PondObserver.saveNow(world);
    }

    @Override
    public String leaveRow() {
        return "pond-observer";
    }

    @Override
    public void onDisconnect() {
        PondObserver.onDisconnect();
    }

    @Override
    public Row chatRow() {
        return new Row("pond", "chat:pond");
    }

    @Override
    public void onChat(String clean) {
        PondObserver.onChat(clean);
    }
}
