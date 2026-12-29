package com.drtheory.companion.feature.qol.death;

import com.drtheory.companion.api.v0.ServiceRef;
import com.drtheory.companion.api.v0.fact.EnchantStats;
import com.drtheory.companion.api.v0.fact.PlayerSlain;
import com.drtheory.companion.core.domain.DrWorlds;
import com.drtheory.companion.core.domain.DropRule;
import com.drtheory.companion.core.domain.Elimination;
import com.drtheory.companion.core.domain.LevelUp;
import com.drtheory.companion.core.domain.Rarity;
import com.drtheory.companion.core.domain.SlainLine;
import com.drtheory.companion.core.domain.event.EnchantFailed;
import com.drtheory.companion.core.domain.world.NamedPlace;
import com.drtheory.companion.core.io.DataDirs;
import com.drtheory.companion.core.io.DataLayout;
import com.drtheory.companion.feature.qol.death.DeathMessages.On;
import com.drtheory.companion.platform.item.DrItem;
import com.drtheory.companion.platform.item.DrTags;
import com.drtheory.companion.platform.map.PlaceNames;
import com.drtheory.companion.platform.session.OnlinePlayers;
import com.drtheory.companion.platform.session.PlayerState;
import com.drtheory.companion.platform.session.SessionLocation;
import com.drtheory.companion.platform.sound.ProcSounds;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * The Minecraft side of the death messages. When the player dies it counts the death for the character, remembers where they stood
 * and what they carried, and a moment later (the kill line can arrive a few ticks after the death) chooses one message and shows it as a
 * {@link DeathAnnouncement}; when the player kills another player, the kill messages are tried. Nothing is sent to chat. Everything
 * runs on the client thread.
 */
public final class DeathWatch {

    /** The kill line is read at most this long before the death is reported. */
    private static final long SLAIN_WINDOW_MS = 4000L;
    /** The death is announced this long after it is reported, so a kill line that follows it is known. */
    private static final long DELAY_MS = 300L;
    /** The loadout kept is taken at least this long before the death (the inventory is emptied by it). */
    private static final long LOADOUT_MARGIN_MS = 1500L;

    private static final long LOADOUT_EVERY_MS = 500L;
    /** DR's region tab counts as current for this long after it was drawn. */
    private static final long REGION_FRESH_MS = 10_000L;

    private static @Nullable ServiceRef<PlaceNames> places;

    private record Slain(SlainLine line, boolean weaponNamed, long at) {}

    private record Place(String region, String sub, boolean dungeon, boolean rift, boolean outpost) {}

    private record Pending(long at, int deaths, Place place, Loadout loadout) {}

    private static final EnchantStreak STREAK = new EnchantStreak();
    private static final Loadout.Ring RING = new Loadout.Ring(10);
    private static long loadoutAt;
    private static Slain lastSlain;
    private static Pending pending;
    private static int lastLine;
    private static int memoryDeaths;
    /** A death and an elimination (or two death signals) this close together are one death. */
    private static final long SAME_DEATH_MS = 10_000L;

    private static long diedAt;

    /** Client tick: keeps the loadout history while the player is alive and announces a death that has waited long enough. */
    public static void tick(Minecraft mc) {
        long now = System.currentTimeMillis();
        Player p = mc.player;
        if (p != null && p.getHealth() > 0 && !p.isDeadOrDying() && now - loadoutAt >= LOADOUT_EVERY_MS) {
            loadoutAt = now;
            RING.add(now, loadoutOf(p));
        }
        if (pending != null && now - pending.at() >= DELAY_MS) {
            Pending d = pending;
            pending = null;
            announce(d);
        }
    }

    private static final RampageCounter RAMPAGES = new RampageCounter();
    private static final String PENTAKILL = "assets/drtcompanion/sounds/death/pentakill.ogg";

    /** Any player killed a player (chat line): the fifth kill within five minutes announces a rampage with the pentakill sound. */
    public static void playerKilled(String killer) {
        if (!DeathSettings.RAMPAGE_ALERTS.get()) return;
        if (!RAMPAGES.kill(killer, System.currentTimeMillis())) return;
        DeathAnnouncement.show(killer + " is on a rampage", true);
        ProcSounds.playBundled(PENTAKILL);
    }

    /** Disconnect: forgets everything of the world that was left. */
    public static void reset() {
        RING.clear();
        lastSlain = null;
        pending = null;
        STREAK.reset();
        RAMPAGES.reset();
        DeathAnnouncement.reset();
    }

    /** A kill line (DR prints it for every kill, a mob's too) whose victim is the player: kept for the death that follows it. */
    public static void slain(PlayerSlain e) {
        Optional<SlainLine> line = SlainLine.parse(e.raw());
        if (line.isEmpty()) return;
        lastSlain = new Slain(
                line.get(),
                WeaponFlair.namedOrLored(e.weaponLore()) || WeaponFlair.renamed(e.weapon()),
                System.currentTimeMillis());
    }

    /** The player died (deduplicated by the caller): counts it and takes the snapshot the message is chosen from. */
    public static void died() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null || mc.level == null) return;
        long now = System.currentTimeMillis();
        if (now - diedAt < SAME_DEATH_MS) return;
        diedAt = now;
        int deaths = count(mc.player);
        pending = new Pending(now, deaths, placeOf(mc), RING.before(now, LOADOUT_MARGIN_MS));
    }

    /** The player killed another player: the kill messages are tried ({@code runKills}: their kills in this run, this one included). */
    public static void killed(String victim, int runKills) {
        if (!DeathSettings.DEATH_MESSAGES.get()) return;
        DeathContext c = DeathContext.empty().withKill(runKills, victim);
        show(DeathMessages.pick(DeathMessages.bundled(), On.KILL, c, ThreadLocalRandom.current(), lastLine), true);
    }

    /**
     * A system line (colour codes removed): a failed enchant scroll or a destroyed item ends the enchant streak; the player's own
     * elimination in a dungeon or rift passage is their death there (DR prints no death-penalty line and the player does not die);
     * "New Level: N" tries the level messages.
     */
    public static void onChat(String clean) {
        if (EnchantFailed.parse(clean) != null) STREAK.failed();
        Minecraft mc = Minecraft.getInstance();
        String me = mc == null || mc.player == null ? null : mc.player.getName().getString();
        if (Elimination.isOf(clean, me)) died();
        java.util.OptionalInt level = LevelUp.parse(clean);
        if (level.isPresent() && DeathSettings.DEATH_MESSAGES.get())
            show(
                    DeathMessages.pick(
                            DeathMessages.bundled(),
                            On.LEVEL,
                            DeathContext.empty().withLevel(level.getAsInt()),
                            ThreadLocalRandom.current(),
                            lastLine),
                    true);
    }

    /** Gear the player gathered as a fresh drop ({@code rarity}: DR's effective rarity): the drop messages are tried where they stand. */
    public static void dropped(String rarity) {
        if (!DeathSettings.DEATH_MESSAGES.get()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null || mc.level == null) return;
        Rarity r = Rarity.parse(rarity);
        Place p = placeOf(mc);
        DeathContext c = DeathContext.empty()
                .withPlace(p.region(), p.sub(), p.dungeon(), p.rift(), p.outpost())
                .withDrop(r == Rarity.MYTHIC || r == Rarity.RED_MYTHIC);
        show(DeathMessages.pick(DeathMessages.bundled(), On.DROP, c, ThreadLocalRandom.current(), lastLine), true);
    }

    /**
     * An item the player holds changed (same dupe id, different data): when it was an enchant or an Orb of Chaos that made the third
     * success in a row, the line-80 message is shown. Client thread.
     */
    public static void itemChanged(EnchantStats before, EnchantStats after) {
        if (!STREAK.observe(before, after) || !DeathSettings.DEATH_MESSAGES.get()) return;
        show(
                DeathMessages.pick(
                        DeathMessages.bundled(),
                        On.ENCHANT,
                        DeathContext.empty(),
                        ThreadLocalRandom.current(),
                        lastLine),
                true);
    }

    private static void announce(Pending d) {
        if (!DeathSettings.DEATH_MESSAGES.get()) return;
        DeathContext c = DeathContext.empty()
                .withDeaths(d.deaths())
                .withPlace(
                        d.place().region(),
                        d.place().sub(),
                        d.place().dungeon(),
                        d.place().rift(),
                        d.place().outpost())
                .withLoadout(d.loadout());
        Slain s = lastSlain;
        if (s != null && d.at() - s.at() <= SLAIN_WINDOW_MS && s.at() <= d.at() + DELAY_MS) {
            SlainLine l = s.line();
            boolean player = l.isPlayer(OnlinePlayers::isOnline);
            c = c.withKiller(l.name(), player, s.weaponNamed(), player ? 0 : l.colourTier());
        }
        show(DeathMessages.pick(DeathMessages.bundled(), On.DEATH, c, ThreadLocalRandom.current(), lastLine), false);
    }

    private static void show(DeathMessages.Message m, boolean kill) {
        if (m == null) return;
        lastLine = m.line();
        DeathAnnouncement.show(m.text(), kill);
    }

    /** The character's deaths including this one; counted in {@code deaths.json}, else for this launch only. */
    private static int count(Player p) {
        File dir = DataDirs.of(DataLayout.QOL);
        if (dir == null) return ++memoryDeaths;
        return DeathCounter.increment(dir, PlayerState.characterKey(p.getUUID()));
    }

    /** Where the place names come from (the map's service, the same rule as the party frame's); handed over at registration. */
    public static void bind(ServiceRef<PlaceNames> ref) {
        places = ref;
    }

    private static Place placeOf(Minecraft mc) {
        String dim = mc.level.dimension().identifier().toString();
        boolean dungeon = DrWorlds.isDungeonDimension(dim), rift = DrWorlds.isRiftDimension(dim);
        String region = null, sub = null;
        boolean outpost = false;
        PlaceNames service = places == null ? null : places.find();
        if (!dungeon && !rift && service != null) {
            NamedPlace n = service.at(mc.player.getX(), mc.player.getZ());
            if (n != null) {
                region = n.region();
                sub = n.place();
                outpost = n.outpost();
            }
        }
        SessionLocation.PlayerBar tab = SessionLocation.playerBar();
        if (region == null
                && sub == null
                && tab != null
                && System.currentTimeMillis() - SessionLocation.parsedAt() <= REGION_FRESH_MS) {
            region = tab.area() != null && !tab.area().isBlank() ? tab.area() : null;
            if (tab.region() != null && !tab.region().isBlank() && !tab.region().equals(region)) sub = tab.region();
        }
        return new Place(region, sub, dungeon, rift, outpost);
    }

    /** What the player carries now: epic or better drops, a fishing spear, a pickaxe, a scythe in slot 1. */
    private static Loadout loadoutOf(Player p) {
        Inventory inv = p.getInventory();
        List<ItemStack> items = new ArrayList<>(inv.getNonEquipmentItems());
        List<String> types = new ArrayList<>(items.size());
        for (ItemStack st : items) types.add(st.isEmpty() ? null : DrItem.str(st, DrTags.TYPE));
        boolean[] counted = DropRule.counted(types);
        boolean epic = false, spear = false, pick = false;
        for (int i = 0; i < items.size(); i++) {
            String type = types.get(i);
            if ("FISHING_SPEAR".equals(type)) spear = true;
            else if ("PICKAXE".equals(type)) pick = true;
            if (counted[i] && betterThanRare(DrItem.str(items.get(i), DrTags.RARITY))) epic = true;
        }
        boolean scythe = !items.isEmpty()
                && !items.get(0).isEmpty()
                && "WEAPON".equals(types.get(0))
                && BuiltInRegistries.ITEM
                        .getKey(items.get(0).getItem())
                        .getPath()
                        .endsWith("_hoe");
        return new Loadout(epic, spear, pick, scythe);
    }

    private static boolean betterThanRare(String rarity) {
        Rarity r = Rarity.parse(rarity);
        return r != null && r.rank() >= Rarity.EPIC.rank();
    }

    private DeathWatch() {}
}
