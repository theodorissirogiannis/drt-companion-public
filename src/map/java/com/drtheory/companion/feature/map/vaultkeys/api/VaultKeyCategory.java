package com.drtheory.companion.feature.map.vaultkeys.api;

import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.api.v0.TickGate;
import com.drtheory.companion.api.v0.fact.MobKilled;
import com.drtheory.companion.core.io.Schema;
import com.drtheory.companion.feature.map.MapPerfKeys;
import com.drtheory.companion.feature.map.obs.api.ObsCategory;
import com.drtheory.companion.feature.map.obs.live.api.LiveMob;
import com.drtheory.companion.feature.map.vaultkeys.VaultKeyObserver;
import com.drtheory.companion.feature.map.vaultkeys.VaultKeyStats;
import java.util.List;
import java.util.Map;

/** The entry point of the vault keys for the map: their part of the observation lifecycle (see {@link ObsCategory}). */
public final class VaultKeyCategory implements ObsCategory {

    public static final VaultKeyCategory INSTANCE = new VaultKeyCategory();

    private static final int ORDER = 190;

    /** The kills a vault needs before its key chance counts as observed. */
    public static final int MIN_KILLS = VaultKeyStats.MIN_KILLS;

    /** A mob seen by the spawn observer, for the key attribution. */
    public static void sighting(LiveMob m) {
        VaultKeyObserver.sighting(m);
    }

    @Override
    public Map<String, Schema> packFiles() {
        return Map.of("vault_keys.json", VaultKeyStats.SCHEMA);
    }

    @Override
    public void init(ModuleContext ctx) {
        VaultKeyObserver.init(ctx);
    }

    @Override
    public List<Tick> ticks() {
        return List.of(new Tick(
                "vault-key-observer", ORDER, TickGate.SAMPLING, MapPerfKeys.OBS_SAVE.id(), VaultKeyObserver::tick));
    }

    @Override
    public void saveNow(String world) {
        VaultKeyObserver.saveNow(world);
    }

    @Override
    public String leaveRow() {
        return "vault-key-observer";
    }

    @Override
    public void onDisconnect() {
        VaultKeyObserver.flushAll();
    }

    @Override
    public Row chatRow() {
        return new Row("vault-key", "chat:vaultKey");
    }

    @Override
    public void onChat(String clean) {
        VaultKeyObserver.onChat(clean);
    }

    @Override
    public void onKill(MobKilled k) {
        VaultKeyObserver.onKill(k.uuid(), k.baseName(), k.tier(), k.bold(), k.x(), k.y(), k.z(), k.othersNearby());
    }

    private VaultKeyCategory() {}
}
