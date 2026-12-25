package com.drtheory.companion.feature.debug;

import com.drtheory.companion.core.diag.ChannelRow;
import com.drtheory.companion.core.diag.Channels;
import com.drtheory.companion.core.diag.debug.DebugSessions;
import com.drtheory.companion.core.diag.debug.SessionWriter;
import com.drtheory.companion.core.io.Failures;
import com.drtheory.companion.core.io.Json;
import com.drtheory.companion.platform.Displays;
import com.drtheory.companion.platform.debug.DebugStore;
import com.drtheory.companion.platform.debug.DebugStreams;
import com.drtheory.companion.platform.debug.DebugStreams.Stream;
import com.drtheory.companion.platform.input.BossBarState;
import com.drtheory.companion.platform.input.ContainerSnapshot;
import com.drtheory.companion.platform.input.EntityAnimated;
import com.drtheory.companion.platform.input.EntitySnapshot;
import com.drtheory.companion.platform.input.Inputs;
import com.drtheory.companion.platform.input.ProjectileSeen;
import com.drtheory.companion.platform.input.Sidebar;
import com.drtheory.companion.platform.input.TabHeader;
import com.drtheory.companion.platform.item.ItemRecord;
import com.drtheory.companion.platform.session.Session;
import com.drtheory.companion.platform.text.Legacy;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.fish.TropicalFish;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;

/**
 * Optional "scrape everything around you" logging (Settings → Debug module; off by default), one switch per stream
 * ({@link DebugStreams.Stream}). Independent of farming runs: it follows only its own switches (and being in a world). Each stretch
 * of debug capture is a session folder drt-companion/debug/<yyyy-MM-dd_HH-mm-ss>/ (see {@link DebugSessions}), created by the first
 * row a stream writes; starting or ending a run never switches the files. A session ends when no stream is on any more, on
 * disconnect or on game exit. Rows keep their {@code run} field. Change-driven so long sessions stay small:
 *   entities.jsonl    every entity within debugRadius: seen / changed (name, health bucket, equipment, text, item) / gone
 *   containers.jsonl  every container screen opened, all slots with full item data (re-dumped when contents change)
 *   hud.jsonl         sidebar scoreboard, tab-list header / footer and boss bars, whenever they change
 *   actionbar.jsonl   action-bar lines (normally ignored), consecutive duplicates skipped
 *   displays.jsonl    item display poses (change-driven, 10 Hz) and boss nameplates with their glyphs, within 32 blocks ({@link DungeonWatch})
 *   player.jsonl      the player's own effects (start / change / end) and Dungeon Key / modifier items in the inventory
 *   dialogs.jsonl     server dialogs (the 2026 Weaponsmith / Armorsmith / Enchanter screens): the whole dialog as the game's codec
 *                     writes it, the screen's widgets, the button actions sent back and the server's clears ({@link DialogCapture})
 * Chat / titles are already in chat.jsonl (logChat).
 *
 * <p>The logger consumes input records: the pushed ones (particles, sounds, payloads, dialogs, action bar) reach it
 * through {@code app.InputTable}; the polled ones (sidebar, tab list, boss bars, container contents) are built here at
 * the logger's own cadence and dispatched back to its handlers ({@link #onSidebar} ...). {@link DebugRows} turns each
 * record into its row. Only the entity pass still reads the level itself, through the tick's {@link EntitySnapshot}.
 */
public final class DebugLogger {

    private static final Map<String, SessionWriter> WRITERS = new java.util.concurrent.ConcurrentHashMap<>();
    /** Every row but the entity rows is built here from the input records the logger is handed (see {@link DebugRows}). */
    private static volatile Function<Component, String> barDescriber = bar -> "";

    private static final DebugRows ROWS =
            new DebugRows(DebugLogger::write, System::currentTimeMillis, bar -> barDescriber.apply(bar));

    /** How a boss bar's text is decoded for the {@code decoded} column of the hud rows (the HUD's parser, from the host). */
    static void describeBars(Function<Component, String> describer) {
        barDescriber = describer;
    }

    private static final Map<Integer, String> SIG = new HashMap<>();
    private static final Map<Integer, Json> LAST = new HashMap<>();
    private static Screen dumpedScreen = null;
    private static int screenAge = 0, tick = 0;

    /** Installs the sink the other modules' channel rows arrive at (the module's {@code register} calls it; the stream gates are the core's). */
    static void install() {
        Channels.sink(DebugLogger::accept);
    }

    private static void accept(ChannelRow row) {
        switch (row) {
            case ChannelRow.Hud r -> hud(r.row());
            case ChannelRow.ActionBar r -> actionBar(r.clean(), r.raw());
            case ChannelRow.VaultParticle r -> vaultParticle(r.id(), r.x(), r.y(), r.z(), r.mapped(), r.currentType());
            case ChannelRow.ChestProbe r ->
                chestProbe(r.particle(), r.x(), r.y(), r.z(), r.type(), r.block(), r.column());
            case ChannelRow.ChestState r ->
                chestState(r.x(), r.y(), r.z(), r.oldBlock(), r.newBlock(), r.oldState(), r.newState(), r.ominous());
            case ChannelRow.FishVariant r -> unknownFishVariant(r.variant(), r.x(), r.y(), r.z());
            case ChannelRow.Perf r -> perf(r.json());
        }
    }

    /** Starts the session folder on the first row a stream writes (no stream writing, no folder). */
    private static void open() {
        DebugSessions s = DebugStore.sessions();
        if (s.current() == null) s.start();
    }

    /** One row into one file of the session, which the first row of a stream starts. */
    static void write(String file, String json) {
        open();
        WRITERS.computeIfAbsent(file, f -> new SessionWriter(DebugStore.sessions(), f))
                .write(json);
    }

    /** End the debug session (switch off, disconnect, game exit). */
    public static void endSession() {
        if (!DebugStore.end()) return;
        // The next folder starts from a clean slate: everything around you is "seen" again.
        resetDedup();
    }

    private static void resetDedup() {
        SIG.clear();
        LAST.clear();
        ROWS.reset();
        dumpedScreen = null;
        DungeonWatch.reset();
    }

    public static void tick(Minecraft mc) {
        if (!DebugStreams.any()) {
            endSession(); // switched off or disconnected
            return;
        }
        if (mc.player == null) return; // briefly between players (respawn): keep the session
        tick++;
        DebugSessions.Session cur = DebugStore.session();
        if (cur != null) cur.refreshMeta(); // server / player are unknown when the session starts before joining
        try {
            if (DebugStreams.enabled(Stream.CONTAINERS)) containers(mc);
            else dumpedScreen = null;
            if (DebugStreams.enabled(Stream.ENTITIES)) {
                DungeonWatch.effects(mc);
                if (tick % 2 == 0) DungeonWatch.displays(mc);
                if (tick % 20 == 0) DungeonWatch.items(mc);
            } else DungeonWatch.reset();
            if (tick % 20 == 0) {
                if (DebugStreams.enabled(Stream.ENTITIES)) entities(mc);
                else {
                    SIG.clear();
                    LAST.clear();
                }
                if (DebugStreams.enabled(Stream.CHANNELS)) ROWS.flushChannels();
            }
        } catch (Throwable t) {
            Failures.boundary("DebugLogger.tick", t);
            // debug capture must never break the game
        }
    }

    // ------------------------------------------------------------------ entities

    private static void entities(Minecraft mc) {
        double r = DebugSettings.DEBUG_RADIUS.get();
        Set<Integer> present = new HashSet<>();
        for (Entity e : EntitySnapshot.of(mc)) {
            if (e == mc.player || e.distanceToSqr(mc.player) > r * r) continue;
            present.add(e.getId());
            Json data = Json.obj();
            String sig = describe(e, data);
            String old = SIG.put(e.getId(), sig);
            if (old == null || !old.equals(sig)) {
                Json row = Session.baseRow(old == null ? "entity_seen" : "entity_changed")
                        .put("entityId", e.getId())
                        .put("uuid", e.getUUID().toString())
                        .put("type", String.valueOf(BuiltInRegistries.ENTITY_TYPE.getKey(e.getType())))
                        .put("x", round(e.getX()))
                        .put("y", round(e.getY()))
                        .put("z", round(e.getZ()))
                        .put("distance", round(Math.sqrt(e.distanceToSqr(mc.player))))
                        .raw("data", data.toString());
                write("entities.jsonl", row.toString());
                LAST.put(
                        e.getId(),
                        Json.obj()
                                .put("type", String.valueOf(BuiltInRegistries.ENTITY_TYPE.getKey(e.getType())))
                                .put("name", Legacy.of(e.getName()))
                                .put("x", round(e.getX()))
                                .put("y", round(e.getY()))
                                .put("z", round(e.getZ())));
            }
        }
        Iterator<Integer> it = SIG.keySet().iterator();
        while (it.hasNext()) {
            Integer id = it.next();
            if (present.contains(id)) continue;
            Entity e = mc.level.getEntity(id);
            boolean dead = e instanceof LivingEntity l && l.isDeadOrDying();
            write(
                    "entities.jsonl",
                    Session.baseRow("entity_gone")
                            .put("entityId", id)
                            .put("reason", dead ? "died" : e == null ? "removed" : "out_of_range")
                            .raw("last", LAST.containsKey(id) ? LAST.get(id).toString() : "null")
                            .toString());
            it.remove();
            LAST.remove(id);
        }
    }

    /** Fills data with everything readable about e; returns the change signature (position excluded). */
    private static String describe(Entity e, Json data) {
        StringBuilder sig = new StringBuilder();
        String name = Legacy.of(e.getName());
        data.put("name", name);
        sig.append(name);
        if (e.hasCustomName()) {
            String cn = Legacy.of(e.getCustomName());
            data.put("customName", cn).put("customNameVisible", e.isCustomNameVisible());
            sig.append('|').append(cn);
        }
        data.put("invisible", e.isInvisible()).put("glowing", e.isCurrentlyGlowing());
        if (e instanceof LivingEntity l) {
            float hp = l.getHealth(), max = l.getMaxHealth();
            data.put("health", round(hp)).put("maxHealth", round(max));
            sig.append("|hp").append(max > 0 ? Math.round(hp / max * 10) : 0); // 10 % buckets
            StringBuilder eq = new StringBuilder("{");
            for (EquipmentSlot slot : EquipmentSlot.values()) {
                ItemStack s;
                try {
                    s = l.getItemBySlot(slot);
                } catch (Throwable t) {
                    continue;
                }
                if (s == null || s.isEmpty()) continue;
                ItemRecord r = new ItemRecord(s);
                if (eq.length() > 1) eq.append(',');
                eq.append(Json.str(slot.getName())).append(':').append(compact(r));
                sig.append('|')
                        .append(slot.getName())
                        .append('=')
                        .append(r.itemId)
                        .append('#')
                        .append(r.nbtHash);
            }
            data.raw("equipment", eq.append('}').toString());
        }
        if (e instanceof ItemEntity ie && !ie.getItem().isEmpty()) {
            ItemRecord r = new ItemRecord(ie.getItem());
            data.raw("item", r.toJson().toString());
            sig.append("|item=").append(r.nbtHash).append('x').append(r.count);
        }
        if (e instanceof Display.TextDisplay td) {
            String text = Legacy.of(Displays.text(td));
            data.put("text", text);
            sig.append("|text=").append(text);
        }
        if (e instanceof Display.ItemDisplay id) {
            ItemStack s = Displays.item(id);
            if (s != null && !s.isEmpty()) {
                ItemRecord r = new ItemRecord(s);
                data.raw("item", compact(r));
                sig.append("|display=").append(r.nbtHash);
            }
        }
        if (e instanceof TropicalFish tf) {
            // Pattern + colours, to check later whether the look says which fish (species) it is.
            data.put("pattern", tf.getPattern().getSerializedName())
                    .put("baseColor", tf.getBaseColor().getSerializedName())
                    .put("patternColor", tf.getPatternColor().getSerializedName());
            sig.append("|fish=")
                    .append(tf.getPattern().getSerializedName())
                    .append(tf.getBaseColor().getId())
                    .append(tf.getPatternColor().getId());
        }
        if (e.getVehicle() != null) data.put("vehicle", e.getVehicle().getId());
        return sig.toString();
    }

    static String compact(ItemRecord r) {
        return Json.obj()
                .put("id", r.itemId)
                .put("count", r.count)
                .put("name", r.name)
                .putStrings("lore", r.lore)
                .put("custom", r.snbt.isEmpty() ? null : r.snbt)
                .toString();
    }

    // ------------------------------------------------------------------ containers

    private static void containers(Minecraft mc) {
        Screen s = mc.gui.screen();
        if (!(s instanceof AbstractContainerScreen<?> cs) || s instanceof InventoryScreen) {
            dumpedScreen = null;
            screenAge = 0;
            return;
        }
        if (s != dumpedScreen) {
            dumpedScreen = s;
            screenAge = 0;
            ROWS.containerOpened();
        }
        if (++screenAge < 10) return; // contents arrive a few ticks after the screen opens
        if (screenAge % 20 != 10) return;
        Inputs.dispatch(ContainerSnapshot.take(s, cs, mc.player.getInventory()));
    }

    // ------------------------------------------------------------------ scoreboard / tab list / boss bars

    /** The debug handlers of the polled records ({@code platform.input.HudPoller} dispatches them on change, {@code app.InputTable} registers them). */
    public static void onSidebar(Sidebar s) {
        if (!DebugStreams.on(Stream.HUD)) return;
        ROWS.sidebar(s);
    }

    public static void onTabHeader(TabHeader t) {
        if (!DebugStreams.on(Stream.HUD)) return;
        ROWS.tabList(t);
    }

    public static void onBossBars(BossBarState b) {
        if (!DebugStreams.on(Stream.HUD)) return;
        ROWS.bossBars(b);
    }

    public static void onContainer(ContainerSnapshot c) {
        if (!DebugStreams.on(Stream.CONTAINERS)) return;
        ROWS.container(c);
    }

    // ------------------------------------------------------------------ pushed rows

    /** Called from ChatContext for GAME_INFO (action-bar) lines. */
    private static void actionBar(String clean, String raw) {
        if (!DebugStreams.on(Stream.ACTION_BAR) || ROWS.repeatsAction(clean)) return;
        ROWS.writeAction(clean, raw);
    }

    /** A row for debug/dialogs.jsonl ({@link DialogCapture}). */
    public static void dialog(Json row) {
        if (!DebugStreams.on(Stream.DIALOGS)) return;
        ROWS.dialog(row);
    }

    /** A row for debug/hud.jsonl from elsewhere (e.g. CrossbowHud's off-hand state changes). */
    private static void hud(Json row) {
        if (!DebugStreams.on(Stream.EVENTS)) return;
        ROWS.hud(row);
    }

    /** Server particle packets (altar / rift / chest effects), deduplicated per type + block every 2 s. */
    public static void particle(String type, double x, double y, double z, int count) {
        particle(type, x, y, z, count, null);
    }

    /** As above, with the particle's tint ("#rrggbb", null when it has none): the colour is part of the dedup key and a {@code color} column. */
    public static void particle(String type, double x, double y, double z, int count, String color) {
        if (!DebugStreams.on(Stream.PARTICLES)) return;
        ROWS.particle(type, x, y, z, count, color);
    }

    /**
     * A sound the server played (debug only), into particles.jsonl as a {@code sound} row: id, position, volume, pitch and the entity id
     * when it was played on an entity (-1 otherwise). The same sound on the same block within 500 ms is written once.
     */
    public static void sound(String id, double x, double y, double z, float volume, float pitch, int entity) {
        if (!DebugStreams.on(Stream.SOUNDS)) return;
        ROWS.sound(id, x, y, z, volume, pitch, entity);
    }

    /**
     * A particle over a vault block (within {@code VaultChests.REACH_*} of it): one {@code vault_particle} row per particle id
     * and vault every 2 s, with the vault position, the type that id maps to ({@code mapped}, null = not a known type id),
     * the type the vault has now, and how many packets of that id were seen over vaults so far ({@code idSeen}); it exists
     * to learn the real particle ids of food / normal / elite vaults (the unknown ids are the interesting rows).
     */
    private static void vaultParticle(String id, int vx, int vy, int vz, String mapped, String currentType) {
        if (!DebugStreams.on(Stream.PROBES)) return;
        ROWS.vaultParticle(id, vx, vy, vz, mapped, currentType);
    }

    /**
     * The first typed chest particle (happy_villager / end_rod / dragon_breath) at a spot: one {@code chest_probe} row with the
     * particle id and position, the type it means, the block the chest was recorded at ("none" = no chest-like block found) and
     * {@code column}, the block ids (and block-entity types) of the 3x5x3 column under the particle, so a test shows what DR's
     * loot chest block really is.
     */
    private static void chestProbe(
            String particle, double x, double y, double z, String type, String block, String column) {
        if (!DebugStreams.on(Stream.PROBES)) return;
        ROWS.chestProbe(particle, x, y, z, type, block, column);
    }

    /**
     * Any block / state change at a known chest position (trial spawner or vault): one {@code chest_state} row with the old and new
     * block ids and states, so a test shows what DR's chest does when it is opened (state, ominous flag, block replaced).
     */
    private static void chestState(
            int x, int y, int z, String oldBlock, String newBlock, String oldState, String newState, boolean ominous) {
        if (!DebugStreams.on(Stream.PROBES)) return;
        ROWS.chestState(x, y, z, oldBlock, newBlock, oldState, newState, ominous);
    }

    /** A tropical fish whose variant (pattern/base colour/pattern colour) is not in {@code FishVariants}: once per variant, so the table can be extended. */
    private static void unknownFishVariant(String variant, double x, double y, double z) {
        if (!DebugStreams.on(Stream.PROBES)) return;
        ROWS.unknownFishVariant(variant, x, y, z);
    }

    /** A {@code perf} row: {@code json} is the object of {@code Perf.report} (per-subsystem ms, queue lengths). */
    private static void perf(String json) {
        if (!DebugStreams.on(Stream.PERF)) return;
        ROWS.perf(json);
    }

    /**
     * A custom payload arrived from the server (main thread). One row per channel id per 10 s, {@code count} = payloads
     * since the previous row. No contents; the size is not known (vanilla discards unknown payloads while decoding).
     * The server's channel registration ({@code minecraft:register}, {@code c:register}) is such a payload too, so it
     * shows up as the first row of its id on each connection.
     */
    public static void channel(String id) {
        if (!DebugStreams.on(Stream.CHANNELS)) return;
        ROWS.channel(id);
    }

    /** Projectile id -> when it was added (for its flight time); bounded, so a projectile that never leaves is forgotten. */
    private static final Map<Integer, Long> FLYING = new LinkedHashMap<>(64, 0.75f, false) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Integer, Long> e) {
            return size() > 512;
        }
    };

    /**
     * entities.jsonl {@code projectile_spawn} / {@code projectile_gone}: a projectile within the debug radius, its owner (and
     * whether that is you), position and velocity; when it goes, how long it flew and the living entity nearest to where it
     * ended (within 4 blocks), which is the one a bolt that hit something hit.
     */
    static void projectile(ProjectileSeen p) {
        if (!DebugStreams.enabled(Stream.ENTITIES)) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        Entity e = p.projectile();
        double r = DebugSettings.DEBUG_RADIUS.get();
        if (e.distanceToSqr(mc.player) > r * r) return;
        long now = System.currentTimeMillis();
        Json row = Session.baseRow(p.gone() ? "projectile_gone" : "projectile_spawn")
                .put("entityId", e.getId())
                .put("type", String.valueOf(BuiltInRegistries.ENTITY_TYPE.getKey(e.getType())))
                .put("owner", p.ownerId())
                .put("mine", p.ownerId() == mc.player.getId())
                .put("x", round(e.getX()))
                .put("y", round(e.getY()))
                .put("z", round(e.getZ()))
                .put("speed", round(e.getDeltaMovement().length()))
                .put("distance", round(Math.sqrt(e.distanceToSqr(mc.player))));
        if (!p.gone()) {
            FLYING.put(e.getId(), now);
            row.put("vx", round(e.getDeltaMovement().x))
                    .put("vy", round(e.getDeltaMovement().y))
                    .put("vz", round(e.getDeltaMovement().z));
        } else {
            Long born = FLYING.remove(e.getId());
            if (born != null) row.put("flightMs", now - born);
            LivingEntity near = null;
            double best = 16;
            for (Entity o : EntitySnapshot.of(mc)) {
                if (!(o instanceof LivingEntity l) || o.getId() == p.ownerId()) continue;
                double d = l.getBoundingBox().distanceToSqr(e.position());
                if (d < best) {
                    best = d;
                    near = l;
                }
            }
            if (near != null)
                row.put("nearId", near.getId())
                        .put("nearUuid", near.getUUID().toString())
                        .put("nearType", String.valueOf(BuiltInRegistries.ENTITY_TYPE.getKey(near.getType())))
                        .put("nearName", Legacy.of(near.getName()))
                        .put("nearDist", round(Math.sqrt(best)));
        }
        write("entities.jsonl", row.toString());
    }

    /**
     * entities.jsonl {@code animate}: an animation of an entity within the debug radius (other players' swings, crit sparks on
     * a target), with who it is.
     */
    static void animated(EntityAnimated a) {
        if (!DebugStreams.enabled(Stream.ENTITIES)) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        Entity e = mc.level.getEntity(a.entityId());
        if (e == null) return;
        double r = DebugSettings.DEBUG_RADIUS.get();
        if (e.distanceToSqr(mc.player) > r * r) return;
        write(
                "entities.jsonl",
                Session.baseRow("animate")
                        .put("entityId", e.getId())
                        .put("uuid", e.getUUID().toString())
                        .put("type", String.valueOf(BuiltInRegistries.ENTITY_TYPE.getKey(e.getType())))
                        .put("name", Legacy.of(e.getName()))
                        .put("action", a.action())
                        .put("distance", round(Math.sqrt(e.distanceToSqr(mc.player))))
                        .toString());
    }

    private static double round(double v) {
        return Math.round(v * 100) / 100.0;
    }

    private DebugLogger() {}
}
