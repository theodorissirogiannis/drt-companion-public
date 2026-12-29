package com.drtheory.companion.feature.map.obs.live;

import com.drtheory.companion.core.config.CompanionConfig;
import com.drtheory.companion.core.config.NamedElites;
import com.drtheory.companion.core.diag.Perf;
import com.drtheory.companion.core.domain.worldevent.HotZone;
import com.drtheory.companion.core.text.Nameplate;
import com.drtheory.companion.feature.map.MapModule;
import com.drtheory.companion.feature.map.MapPerfKeys;
import com.drtheory.companion.feature.map.atlas.AtlasData;
import com.drtheory.companion.feature.map.atlas.AtlasStore;
import com.drtheory.companion.feature.map.obs.live.api.LiveMob;
import com.drtheory.companion.feature.map.obs.live.api.LivePlayer;
import com.drtheory.companion.feature.map.obs.live.api.LiveSnapshot;
import com.drtheory.companion.feature.map.obs.spawns.api.HotPromotions;
import com.drtheory.companion.platform.Displays;
import com.drtheory.companion.platform.hudtext.DrHudText;
import com.drtheory.companion.platform.input.EntitySnapshot;
import com.drtheory.companion.platform.session.SessionLocation;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;

/**
 * What the client tracks right now, for the live-entities overlay (map and minimap) and {@code SpawnObserver}: the mobs
 * (with name, level, tier, bold = elite and HP as DR's nameplate says) and the other players and NPCs ({@link PlayerKind}: DR's NPCs are player entities, told apart by the tab list).
 * <p>
 * Positions in a snapshot are those of the scan; a frame draws each entity at its own interpolated position
 * ({@link LivePos}), so only the <i>list</i> of entities and their parsed names are 200 ms old.
 * <p>
 * One scan of {@code level.entitiesForRendering()} every {@value #POLL_MS} ms, shared by every reader: {@link #snapshot}
 * returns the cached result and only rescans when it is older than that (or the level changed). A scan is a type check
 * per entity (a few hundred at most); only living non-player mobs are then looked at more closely (their passengers for
 * DR's nameplate text display, parsed by {@link DrHudText#plate}), so it costs well under a millisecond and nothing
 * while no one asks (the map screen and the observer ask; the HUD does not).
 * <p>
 * A mob is a living entity of any type that carries a DR nameplate ("☣ Friendly Bandit [Lv 15]" in a text display riding
 * it) or a custom name with a colour or level (the older form: "§fNaive Bandit", "§aLoyal Wolf" on a wolf, "§dAltar Guardian"
 * on an iron golem); see {@link MobRule} for what never counts (mounts, armor stands, NPCs, tropical fish). Name colour gives the tier (see {@link MobNames}), a bold name makes it an elite.
 */
public final class LiveEntities {

    public static final long POLL_MS = 200L;

    private static final LiveSnapshot EMPTY = new LiveSnapshot(null, 0, List.of(), List.of(), List.of());
    private static volatile LiveSnapshot last = EMPTY;
    /** A mob whose plate could not be read in one scan stays for a second instead of blinking out. */
    private static final MobMemory memory = new MobMemory();

    private static Object memoryLevel;

    /** The latest scan, rescanned first when it is stale. Empty without a level. Call from the client thread. */
    public static LiveSnapshot snapshot(Minecraft mc) {
        if (mc.level == null || mc.player == null) return last = EMPTY;
        long now = System.currentTimeMillis();
        LiveSnapshot s = last;
        if (s.level() == mc.level && now - s.at() < POLL_MS) return s;
        long perfT = Perf.start();
        List<LiveMob> mobs = new ArrayList<>();
        List<LivePlayer> players = new ArrayList<>(), npcs = new ArrayList<>();
        Set<UUID> listed = new HashSet<>();
        Set<String> unread = new HashSet<>();
        ClientPacketListener conn = mc.getConnection();
        if (conn != null)
            for (PlayerInfo pi : conn.getListedOnlinePlayers())
                listed.add(pi.getProfile().id());
        for (Entity e : EntitySnapshot.of(mc)) {
            if (e.isRemoved()) continue;
            if (e instanceof Player p) {
                if (p == mc.player) continue;
                UUID id = p.getUUID();
                String plate = plateText(p);
                boolean npc = PlayerKind.classify(
                                listed.contains(id),
                                id.version(),
                                p.getGameProfile().name(),
                                plate)
                        == PlayerKind.NPC;
                Object skin = p instanceof AbstractClientPlayer acp ? acp.getSkin() : null;
                String name = npc
                        ? PlayerKind.npcName(
                                plate,
                                p.hasCustomName() ? p.getCustomName().getString() : null,
                                p.getName().getString())
                        : p.getName().getString();
                (npc ? npcs : players)
                        .add(new LivePlayer(
                                id.toString(),
                                name,
                                p.getX(),
                                p.getY(),
                                p.getZ(),
                                p.getYRot(),
                                new Track(p),
                                npc,
                                skin,
                                npc ? PlayerKind.npcRole(plate) : ""));
            } else if (e instanceof LivingEntity le && !(e instanceof ArmorStand) && le.isAlive()) {
                LiveMob m = mob(le);
                if (m != null) mobs.add(m);
                else unread.add(le.getUUID().toString());
            }
        }
        Perf.end(MapPerfKeys.LIVE_ENTITIES, perfT);
        mobs.replaceAll(m -> m.elite() && HotPromotions.SHARED.seen(m.uuid(), m.x(), m.y(), m.z(), now)
                ? m.asNormal()
                : m); // a hot zone's purple burst promoted it: an ordinary mob
        if (hotHere(mc, now))
            mobs.replaceAll(
                    LiveMob::asNormal); // a hot zone makes ordinary mobs elite: here they count as ordinary ones (no
        // glow, plain spawn areas)
        if (memoryLevel != mc.level) {
            memory.clear();
            HotPromotions.SHARED.reset();
            memoryLevel = mc.level;
        }
        mobs = memory.apply(now, mobs, unread);
        return last = new LiveSnapshot(mc.level, now, mobs, players, npcs);
    }

    /** Whether a hot zone runs in the region the player is in: the region tab's area (when it drew lately), else the region outline under the player. */
    public static boolean hotHere(Minecraft mc, long now) {
        if (HotZone.region(now) == null) return false;
        SessionLocation.PlayerBar pl = SessionLocation.playerBar();
        String region = pl != null && now - SessionLocation.parsedAt() <= 3000L ? pl.area() : null;
        if (region == null) {
            AtlasData d = AtlasStore.data();
            String world = MapModule.observedWorld();
            if (d != null && world != null) region = d.regionAt(world, mc.player.getX(), mc.player.getZ());
        }
        return HotZone.appliesTo(region, now);
    }

    /** The text of the nameplate text display riding the player entity (DR draws names and class tags there), or null. */
    private static String plateText(Player p) {
        String plate = null;
        for (Entity pass : p.getPassengers()) {
            if (pass instanceof Display.TextDisplay td) {
                plate = Displays.text(td).getString();
                if (!plate.isBlank()) break;
            }
        }
        return plate;
    }

    private static LiveMob mob(LivingEntity e) {
        DrHudText.Plate pl = null;
        for (Entity p : e.getPassengers()) {
            if (!(p instanceof Display.TextDisplay td)) continue;
            pl = DrHudText.plate(Displays.text(td));
            if (pl != null) break;
        }
        String uuid = e.getUUID().toString();
        if (pl != null) {
            if (!MobRule.isMob(typeId(e), e instanceof AbstractHorse, true, null, false)) return null;
            float frac = pl.cells > 0 ? Math.min(1F, (pl.filled + pl.guard) / (float) pl.cells) : 0F;
            return build(
                    uuid,
                    pl.name,
                    pl.level,
                    pl.bold,
                    MobNames.tier(pl.nameRgb, pl.level),
                    pl.hasHealth() ? pl.hp : -1,
                    frac,
                    e);
        }
        if (!e.hasCustomName()) return null;
        Component c = e.getCustomName();
        int[] rgb = {-1};
        boolean[] bold = {false}, styled = {false};
        c.visit(
                (Style st, String text) -> {
                    if (text.isBlank() || rgb[0] >= 0) return Optional.empty();
                    styled[0] = st.getColor() != null;
                    rgb[0] = st.getColor() != null ? st.getColor().getValue() : 0xFFFFFF;
                    bold[0] = st.isBold();
                    return Optional.empty();
                },
                Style.EMPTY);
        String text = c.getString();
        if (!MobRule.isMob(typeId(e), e instanceof AbstractHorse, false, text, styled[0])) return null;
        int level = plateLevel(e); // an unhurt mob's plate is one line without a bar: the level is read from it
        OptionalInt tagged = Nameplate.levelTag(text);
        if (tagged.isPresent()) {
            level = tagged.getAsInt();
            text = Nameplate.withoutLevelTag(text);
        }
        if (text.indexOf('▌') >= 0)
            return null; // a health bar replaced the name (in combat): the plate path handles those
        return build(uuid, text, level, bold[0], MobNames.tier(rgb[0] < 0 ? 0xFFFFFF : rgb[0], level), -1, 0F, e);
    }

    /** The level on the mob's nameplate (a text display riding it), 0 when it has none or shows none. */
    private static int plateLevel(LivingEntity e) {
        for (Entity p : e.getPassengers()) {
            if (!(p instanceof Display.TextDisplay td)) continue;
            int lv = DrHudText.levelOf(Displays.text(td));
            if (lv > 0) return lv;
        }
        return 0;
    }

    private static String typeId(Entity e) {
        return EntityType.getKey(e.getType()).toString();
    }

    private static LiveMob build(
            String uuid, String rawName, int level, boolean bold, int tier, int hp, float frac, Entity e) {
        String name = rawName.replaceFirst("^[^\\p{L}\\p{N}]+\\s*", "").trim();
        if (name.isEmpty()) return null;
        boolean named = NamedElites.match(CompanionConfig.namedElites(), name)
                != null; // a named elite: elite and whole-name base even with a plain plate
        return new LiveMob(
                uuid,
                name,
                MobNames.base(name, CompanionConfig.namedElites()),
                level,
                tier,
                bold || named,
                hp,
                frac,
                e.getX(),
                e.getY(),
                e.getZ(),
                new Track(e),
                EntityType.getKey(e.getType()).toString());
    }

    /** The entity's position at a partial tick: last tick's to this tick's ({@code xo} to {@code getX}), as the game renders it. */
    private record Track(Entity e) implements LivePos {
        public double x(float pt) {
            return Mth.lerp(pt, e.xo, e.getX());
        }

        public double y(float pt) {
            return Mth.lerp(pt, e.yo, e.getY());
        }

        public double z(float pt) {
            return Mth.lerp(pt, e.zo, e.getZ());
        }
    }

    private LiveEntities() {}
}
