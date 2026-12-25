package com.drtheory.companion.feature.map;

import com.drtheory.companion.api.v0.DrtModule;
import com.drtheory.companion.api.v0.MenuEntry;
import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.api.v0.ModuleDescriptor;
import com.drtheory.companion.api.v0.TickGate;
import com.drtheory.companion.core.config.CompanionConfig;
import com.drtheory.companion.core.config.MiniMapConfig;
import com.drtheory.companion.core.domain.worldevent.HotZone;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.feature.map.atlas.AtlasStore;
import com.drtheory.companion.feature.map.atlas.MapPlaceNames;
import com.drtheory.companion.feature.map.obs.ChestObserver;
import com.drtheory.companion.feature.map.obs.DungeonBosses;
import com.drtheory.companion.feature.map.obs.HotZoneRegions;
import com.drtheory.companion.feature.map.obs.NpcObserver;
import com.drtheory.companion.feature.map.obs.PondObserver;
import com.drtheory.companion.feature.map.obs.RegionLog;
import com.drtheory.companion.feature.map.obs.SpawnObserver;
import com.drtheory.companion.feature.map.obs.VaultKeyObserver;
import com.drtheory.companion.feature.map.view.GuiMap;
import com.drtheory.companion.feature.map.view.MiniMap;
import com.drtheory.companion.feature.map.view.MoveMap;
import com.drtheory.companion.feature.map.view.PoiEditor;
import com.drtheory.companion.platform.hudtext.FixedBosses;
import com.drtheory.companion.platform.map.MapPlaces;
import com.drtheory.companion.platform.map.PlaceNames;
import com.drtheory.companion.platform.session.SessionHooks;
import com.drtheory.companion.platform.wiki.WikiEnvs;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import net.minecraft.client.Minecraft;

/**
 * The map module (its own source set): the live scan and the observers' ticks, the waypoints, the minimap and the parked
 * full map on the HUD, the forgetting of the event waypoints and the parked map on disconnect, its input rows and facts
 * ({@link MapInputs}), its keys, its part of the config, the wiki's link to the map's data ({@link WikiHost}), the
 * settings' layer rows ({@link MapLayerRows}) and the hooks the other modules read it through (the combat module's fixed
 * bosses, the hot-zone region names, the shopping module's extra places). Registration only records hooks; the stores
 * and the pack are opened by {@link MapModule#start} once the host has started ({@link SessionHooks#onLaunch}). The map
 * screen opens from the menu and needs no session, so the descriptor says {@code ALWAYS}.
 */
public final class MapDrtModule implements DrtModule {

    /** The module id, {@code drtcompanion:map}. */
    public static final Id ID = Id.of("map");

    /** The official tick positions; {@code FeaturesTest} pins the sequence. */
    static final int REGION_LOG = 120,
            MAP = 130,
            MOVE_MAP = 140,
            PONDS = 150,
            SPAWNS = 160,
            CHESTS = 170,
            NPCS = 180,
            VAULT_KEYS = 190,
            PERF_LOG = 200,
            WAYPOINTS = 300;

    private static boolean wired;

    /**
     * The hooks that stay installed whatever the module's switch says, once per process (the lists they feed keep what they are
     * given): the map's part of the config (the module starts after the file was read: it gets the calls it missed), what
     * the core and the other modules ask of the map (the combat module's fixed bosses (the {@code FixedBosses} service), the hot-zone region names, the
     * shopping module's extra places) and the settings' layer rows. The tests that read the config or the settings without
     * a module host call it.
     */
    public static synchronized void wire() {
        if (wired) return;
        wired = true;
        CompanionConfig.extendLoaded(MapConfigSection.INSTANCE);
        HotZone.regionNames(HotZoneRegions::names);
        Waypoints.extra(ExtraPlaces::places);
        Waypoints.extraRemover(ExtraPlaces::remove, ExtraPlaces::removeLabel);
    }

    @Override
    public ModuleDescriptor descriptor() {
        return new ModuleDescriptor(
                        ID,
                        "module.map",
                        ModuleDescriptor.Stage.STABLE,
                        "0",
                        List.of(),
                        List.of(),
                        true,
                        ModuleDescriptor.Activation.ALWAYS)
                .withOrder(50);
    }

    @Override
    public void register(ModuleContext ctx) {
        MapSettings.register(ctx);
        MapModule.register(ctx);
        // The combat records ask which names are fixed bosses of the world you are in.
        ctx.services().provide(FixedBosses.class, name -> DungeonBosses.isFixedBoss(MapModule.spawnWorld(), name));
        ChestObserver.init(ctx);
        VaultKeyObserver.init(ctx);
        SessionHooks.onLaunch(ID, "map", MapModule::start);
        MapPackNotice.register(ctx);
        SessionHooks.onFlush(ID, "map", () -> {
            RegionLog.flush();
            PondObserver.flush();
            SpawnObserver.flush();
        });
        wire();
        ExtraPlaces.bind(ctx.services().ref(MapPlaces.class)); // the marked shops, while the shopping module is active
        ctx.services().provide(WikiEnvs.class, WikiHost::new); // the wiki viewer's link to the map's data
        // the party frame's place line: the region and sub-region of the world drawn now
        ctx.services()
                .provide(
                        PlaceNames.class, (x, z) -> MapPlaceNames.find(AtlasStore.data(), MapModule.drawWorld(), x, z));
        PoiEditor.register(ctx);
        MapInputs.rows(ctx.inputs());
        MapInputs.facts(ctx.facts());
        keys(ctx.keys());
        ctx.menus().tab(new MenuEntry(GuiMap.ID, ID, "drtcompanion.tab.map", null, GuiMap::screenFor), "map", 50);
        ctx.lifecycle().onReset("event-waypoints", EventWaypoints::reset);
        ctx.lifecycle().onReset("move-map", MoveMap::reset);

        ModuleContext.Ticks t = ctx.ticks();
        t.every("region-log", REGION_LOG, TickGate.SAMPLING, MapPerfKeys.REGION_LOG.id(), () -> RegionLog.tick(mc()));
        t.every("map", MAP, TickGate.NONE, () -> MapModule.tick(mc()));
        t.every("move-map", MOVE_MAP, TickGate.NONE, () -> MoveMap.tick(mc()));
        t.every("pond-observer", PONDS, TickGate.SAMPLING, MapPerfKeys.PONDS.id(), () -> PondObserver.tick(mc()));
        t.every("spawn-observer", SPAWNS, TickGate.SAMPLING, MapPerfKeys.SPAWNS.id(), () -> SpawnObserver.tick(mc()));
        t.every("chest-observer", CHESTS, TickGate.SAMPLING, MapPerfKeys.OBS_SAVE.id(), () -> ChestObserver.tick(mc()));
        t.every("npc-observer", NPCS, TickGate.SAMPLING, MapPerfKeys.OBS_SAVE.id(), () -> NpcObserver.tick(mc()));
        t.every(
                "vault-key-observer",
                VAULT_KEYS,
                TickGate.SAMPLING,
                MapPerfKeys.OBS_SAVE.id(),
                () -> VaultKeyObserver.tick(mc()));
        t.every("map-perf-log", PERF_LOG, TickGate.NONE, MapPerfLog::tick);
        t.every("waypoints", WAYPOINTS, TickGate.NONE, () -> Waypoints.tick(mc()));

        // Ungated: each draws (or skips) by its own settings; wiki waypoints show whether or not the HUD module is on.
        ctx.ui().contribute(Waypoints.contribution());
        ctx.ui().contribute(MiniMap.contribution());
        GuiMap.register(ctx); // the map screen and, while the player moves, its small copy on the HUD
    }

    /** The map key and the minimap's zoom and switch keys. */
    private static void keys(ModuleContext.Keys k) {
        k.mapping("open-map", "key.drtcompanion.openMap", InputConstants.KEY_M, () -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.gui.screen() == null && mc.level != null) GuiMap.open();
        });
        k.mapping(
                "minimap-zoom-in",
                "key.drtcompanion.minimapZoomIn",
                InputConstants.KEY_EQUALS,
                () -> MiniMapConfig.stepZoom(1));
        k.mapping(
                "minimap-zoom-out",
                "key.drtcompanion.minimapZoomOut",
                InputConstants.KEY_MINUS,
                () -> MiniMapConfig.stepZoom(-1));
        k.mapping(
                "toggle-minimap",
                "key.drtcompanion.toggleMinimap",
                InputConstants.UNKNOWN.getValue(),
                () -> MiniMapConfig.set(MiniMapConfig.Flag.ON, !MiniMapConfig.on(MiniMapConfig.Flag.ON)));
    }

    private static Minecraft mc() {
        return Minecraft.getInstance();
    }
}
