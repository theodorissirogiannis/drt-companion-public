package com.drtheory.companion.feature.map;

import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.api.v0.ServiceRef;
import com.drtheory.companion.api.v0.SettingsEntry;
import com.drtheory.companion.api.v0.SettingsPage;
import com.drtheory.companion.core.config.AdvancedMapSettings;
import com.drtheory.companion.core.config.CaveMode;
import com.drtheory.companion.core.config.CompanionConfig;
import com.drtheory.companion.core.config.MiniMapConfig;
import com.drtheory.companion.core.config.NameMode;
import com.drtheory.companion.core.config.Setting;
import com.drtheory.companion.core.io.Lang;
import com.drtheory.companion.feature.map.view.MapLayerToggles;
import com.drtheory.companion.platform.hudtext.EventMinTier;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/**
 * The map module's settings: section {@code map} of drtcompanion.json (the keys are the 3.1.x ones, so no upgrade step moves them) and
 * its tab of the Settings screen. The rift / gateway minimum tier is the event module's: the map reads it through the {@link
 * EventMinTier} service and uses {@link EventMinTier#DEFAULT} while the event module is absent.
 */
public final class MapSettings {

    /** map.deathWaypoint: a waypoint with a skeleton skull where the player died (not in dungeons). */
    public static final Setting<Boolean> DEATH_WAYPOINT = Setting.bool("map", "deathWaypoint", true);

    /** map.riftWaypoints: a waypoint at each rift tear DR announces (the place's hover holds the coordinates). */
    public static final Setting<Boolean> RIFT_WAYPOINTS = Setting.bool("map", "riftWaypoints", true);

    /** map.gatewayWaypoints: the same for infernal gateways. */
    public static final Setting<Boolean> GATEWAY_WAYPOINTS = Setting.bool("map", "gatewayWaypoints", true);

    /** map.compassLetters: N, E, S, W on the minimap frame and the full map's edges. */
    public static final Setting<Boolean> MAP_COMPASS = Setting.bool("map", "compassLetters", true);

    /** map.packWarning: a chat line on the first join of a launch, and a banner on the map screen, while the map pack is missing. */
    public static final Setting<Boolean> MAP_PACK_WARNING = Setting.bool("map", "packWarning", true);

    /** map.moveWithMap: the movement keys work while the full map is open; it fades to 25 % while you move and its clicks go to the world. */
    public static final Setting<Boolean> MAP_MOVE = Setting.bool("map", "moveWithMap", true);

    /** map.routesOnMinimap: the saved routes (the full map's Routes tool) are drawn on the minimap too. */
    public static final Setting<Boolean> MAP_ROUTES_MINI = Setting.bool("map", "routesOnMinimap", true);

    /** map.eliteDrops: a named-elite marker's tooltip lists the elite's drops (stats while Shift is held). */
    public static final Setting<Boolean> MAP_ELITE_DROPS = Setting.bool("map", "eliteDrops", true);

    /** Map: when the cave and height-band layers are scanned: "auto" (underground or in Avalon City), "always", "never". */
    public static final Setting<String> MAP_CAVES = Setting.string("map", "caves", "auto");

    /** map.scan.budgetMs: average milliseconds per client tick the map's chunk scanning may use (debt of a long chunk is paid back by skipping ticks). */
    public static final Setting<Integer> MAP_SCAN_BUDGET_MS = Setting.integer("map", "scan.budgetMs", 2, 1, 20);

    /** map.scan.threads: background threads for saving the observation files (one writer per file, so order is kept). */
    public static final Setting<Integer> MAP_SCAN_THREADS = Setting.integer("map", "scan.threads", 1, 1, 4);

    /** map.mmNames: the minimap's player names, "off", "tab" (while the player-list key is held) or "always". */
    public static final Setting<String> MAP_NAMES = Setting.string("map", "mmNames", "tab");

    private static @Nullable ServiceRef<EventMinTier> eventTier;

    /** The module's settings, for the host to register. */
    public static Setting<?>[] all() {
        return new Setting<?>[] {
            MAP_CAVES,
            MAP_SCAN_BUDGET_MS,
            MAP_SCAN_THREADS,
            MAP_NAMES,
            DEATH_WAYPOINT,
            RIFT_WAYPOINTS,
            GATEWAY_WAYPOINTS,
            MAP_COMPASS,
            MAP_PACK_WARNING,
            MAP_MOVE,
            MAP_ROUTES_MINI,
            MAP_ELITE_DROPS
        };
    }

    /** The smallest rift / gateway tier that gets a waypoint: the event module's setting, every tier while it is absent. */
    public static int eventMinTier() {
        EventMinTier t = eventTier == null ? null : eventTier.find();
        return t == null ? EventMinTier.DEFAULT : t.get();
    }

    /** A row the page draws itself: an on/off switch kept by the map, a choice, a layer. */
    private static final class Cell implements SettingsEntry.Custom.Cell {
        private final Supplier<String> value;
        private final Consumer<Boolean> click;
        private final @Nullable Supplier<String> label;
        private final @Nullable Supplier<String> desc;

        Cell(
                Supplier<String> value,
                Consumer<Boolean> click,
                @Nullable Supplier<String> label,
                @Nullable Supplier<String> desc) {
            this.value = value;
            this.click = click;
            this.label = label;
            this.desc = desc;
        }

        @Override
        public String value() {
            return value.get();
        }

        @Override
        public void click(boolean up, boolean shift) {
            click.accept(up);
        }

        @Override
        public @Nullable String label() {
            return label == null ? null : label.get();
        }

        @Override
        public @Nullable String desc() {
            return desc == null ? null : desc.get();
        }
    }

    private static String onOff(boolean on) {
        return Lang.get(on ? "drtcompanion.menu.on" : "drtcompanion.menu.off");
    }

    /** An on/off row over a switch the map stores itself (a layer, a minimap flag, an advanced setting). */
    private static SettingsEntry flag(
            String key,
            BooleanSupplier on,
            Consumer<Boolean> set,
            @Nullable Supplier<String> label,
            @Nullable Supplier<String> desc) {
        return new SettingsEntry.Custom(
                key, new Cell(() -> onOff(on.getAsBoolean()), up -> set.accept(!on.getAsBoolean()), label, desc));
    }

    private static SettingsEntry choice(String key) {
        return new SettingsEntry.Custom(
                key,
                new Cell(
                        () -> MiniMapConfig.choiceLabel(key),
                        up -> MiniMapConfig.stepChoice(key, up ? 1 : -1),
                        null,
                        null));
    }

    private static SettingsEntry miniFlag(MiniMapConfig.Flag f) {
        return flag("mm." + f.id, () -> MiniMapConfig.on(f), v -> MiniMapConfig.set(f, v), null, null);
    }

    /** The module's tab of the Settings screen. */
    static SettingsPage page() {
        List<SettingsEntry> e = new ArrayList<>();
        e.add(new SettingsEntry.Header("layers"));
        for (MapLayerToggles.Layer l : MapLayerToggles.Layer.values())
            e.add(flag(l.rowKey(), () -> MapLayerToggles.on(l), on -> MapLayerToggles.set(l, on), l::label, l::desc));
        e.add(new SettingsEntry.Custom(
                "mapCaves",
                new Cell(
                        () -> CaveMode.parse(MAP_CAVES.get()).id(),
                        up -> {
                            CaveMode m = CaveMode.parse(MAP_CAVES.get());
                            CompanionConfig.update(
                                    MAP_CAVES, (up ? m.next() : m.next().next()).id());
                        },
                        null,
                        null)));
        e.add(new SettingsEntry.Toggle("compassLetters", MAP_COMPASS));
        e.add(new SettingsEntry.Toggle("packWarning", MAP_PACK_WARNING));
        e.add(new SettingsEntry.Toggle("moveWithMap", MAP_MOVE));
        e.add(new SettingsEntry.Toggle("routesOnMinimap", MAP_ROUTES_MINI));
        e.add(new SettingsEntry.Toggle("eliteDrops", MAP_ELITE_DROPS));
        e.add(new SettingsEntry.Header("minimap"));
        e.add(miniFlag(MiniMapConfig.Flag.ON));
        for (String k : List.of("mmSize", "mmZoom", "mmLayer", "mmOpacity")) e.add(choice(k));
        e.add(new SettingsEntry.Custom(
                "mmNames",
                new Cell(
                        () -> NameMode.parse(MAP_NAMES.get()).label(),
                        up -> {
                            NameMode m = NameMode.parse(MAP_NAMES.get());
                            CompanionConfig.update(MAP_NAMES, (up ? m.next() : m.previous()).id());
                        },
                        null,
                        null)));
        e.add(miniFlag(MiniMapConfig.Flag.ELITES));
        e.add(miniFlag(MiniMapConfig.Flag.COORDS));
        e.add(new SettingsEntry.Header("waypoints"));
        e.add(new SettingsEntry.Toggle("deathWaypoint", DEATH_WAYPOINT));
        e.add(new SettingsEntry.Toggle("riftWaypoints", RIFT_WAYPOINTS));
        e.add(new SettingsEntry.Toggle("gatewayWaypoints", GATEWAY_WAYPOINTS));
        e.add(new SettingsEntry.Header("advancedMap"));
        for (AdvancedMapSettings s : AdvancedMapSettings.values()) {
            if (s == AdvancedMapSettings.PAINT_TOOL || s == AdvancedMapSettings.MAP_TOOLS)
                continue; // the maptools module's rows
            e.add(flag(s.rowKey(), s::on, s::set, s::label, s::desc));
        }
        return SettingsPage.tab(MapDrtModule.ID, MapDrtModule.ID, null, "wipes", 0, e);
    }

    /** Registers the settings, the tab and the event-tier reader with the host. */
    public static void register(ModuleContext ctx) {
        eventTier = ctx.services().ref(EventMinTier.class);
        ctx.settings().register(all());
        ctx.settings().page(page());
    }

    private MapSettings() {}
}
