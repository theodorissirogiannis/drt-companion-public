package com.drtheory.companion.feature.capture;

import com.drtheory.companion.api.v0.DrtModule;
import com.drtheory.companion.api.v0.InputFailure;
import com.drtheory.companion.api.v0.InputPhase;
import com.drtheory.companion.api.v0.MenuEntry;
import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.api.v0.ModuleDescriptor;
import com.drtheory.companion.api.v0.ServiceRef;
import com.drtheory.companion.api.v0.TickGate;
import com.drtheory.companion.core.diag.Perf;
import com.drtheory.companion.core.domain.profile.ProfileReading;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.core.io.DataDirs;
import com.drtheory.companion.core.io.DataLayout;
import com.drtheory.companion.core.wipe.WipeReloads;
import com.drtheory.companion.feature.capture.browser.api.RunBrowser;
import com.drtheory.companion.feature.capture.conquest.api.ConquestEvents;
import com.drtheory.companion.feature.capture.dashboard.api.Dashboard;
import com.drtheory.companion.feature.capture.drops.api.DropFacts;
import com.drtheory.companion.feature.capture.dungeon.api.DungeonFeature;
import com.drtheory.companion.feature.capture.finds.FindLive;
import com.drtheory.companion.feature.capture.trinket.TrinketCapture;
import com.drtheory.companion.hud.RecentHits;
import com.drtheory.companion.platform.hudtext.RunHud;
import com.drtheory.companion.platform.input.ActionBarLine;
import com.drtheory.companion.platform.input.BlockChanged;
import com.drtheory.companion.platform.input.ChatIntake;
import com.drtheory.companion.platform.input.ChatLine;
import com.drtheory.companion.platform.input.ItemPickup;
import com.drtheory.companion.platform.input.KeyBindings;
import com.drtheory.companion.platform.input.ParticleSeen;
import com.drtheory.companion.platform.input.PlayerAction;
import com.drtheory.companion.platform.input.TitleLine;
import com.drtheory.companion.platform.map.ScannedChunks;
import com.drtheory.companion.platform.run.PastActivity;
import com.drtheory.companion.platform.run.RunLog;
import com.drtheory.companion.platform.run.UpgradeHistory;
import com.drtheory.companion.platform.session.ChestIndex;
import com.drtheory.companion.platform.session.HotZoneQuery;
import com.drtheory.companion.platform.session.KillWatch;
import com.drtheory.companion.platform.session.RunRecorder;
import com.drtheory.companion.platform.session.Session;
import com.drtheory.companion.platform.sound.ProcFeedback;
import com.drtheory.companion.platform.stats.PlayerFinds;
import com.drtheory.companion.platform.stats.PlayerProfile;
import com.mojang.blaze3d.platform.InputConstants;
import java.io.File;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import org.jspecify.annotations.Nullable;

/**
 * The run module (its own source set): the dungeon run recorder with its chat, dungeon and world-event detection, the
 * inventory, kill and chest watchers, the run store and browser, and the stats panel. It registers the capture chain's input
 * rows (dungeon, world, rules, the pickup, particle, block and action rows), the dump and run keys, the run folder's wipe
 * reload and the {@link RunHud} service (the HUD module draws the stats panel, the dungeon notes and the gateway timer
 * through it).
 *
 * <p>The module is required: it cannot be switched off, and safe mode and the bisect never hold it back. Its one switch
 * is the setting "Save runs to disk" ({@code Settings.SAVE_TO_DISK}); with it off the tracking and the live facts still
 * run (Dry, the stats panel) and no run file, day log, run list or upgrade row is written. The services it provides
 * ({@code RunLog}, {@code PastActivity}, {@code UpgradeHistory}, {@code RunHud}, {@code PlayerFinds}, {@code PlayerProfile}) may also be offered by another module.
 * The chat intake ({@link ChatIntake}) and the run recorder the session calls ({@link RunRecorder}) are installed by
 * {@link #wire()}, which the tests that run the trackers without a module host call too.
 */
public final class CaptureDrtModule implements DrtModule {

    /** The map's chest timer: the run module scans chunks for chests and shares the map's row. */
    private static final Perf.Key CHEST_SCAN = Perf.key("map", "chests");

    /** The module id, {@code drtcompanion:capture}. */
    public static final Id ID = Id.of("capture");

    /** The official tick positions; {@code FeaturesTest} pins the sequence. */
    static final int INVENTORY = 80, CHESTS = 100, WORLD_EVENTS = 310;

    private static boolean wired;

    @Override
    public ModuleDescriptor descriptor() {
        return new ModuleDescriptor(
                        ID,
                        "module.capture",
                        ModuleDescriptor.Stage.STABLE,
                        "0",
                        List.of(),
                        List.of(Id.of("map"), Id.of("dungeon")),
                        true,
                        ModuleDescriptor.Activation.SESSION)
                .withOrder(40)
                .withRequired();
    }

    /**
     * The hooks the trackers need, installed once per process (the chunk listener keeps a list):
     * the chat intake, the run recorder, and the map-side providers the trackers read. The tests that run the trackers
     * without a module host call it.
     */
    public static synchronized void wire() {
        if (wired) return;
        wired = true;
        ChatIntake.install(new Intake());
        RunRecorder.install(new Recorder());
        ScannedChunks.listen(chunk -> {
            long t = Perf.start();
            ChestTracker.scanChunk(chunk);
            Perf.end(CHEST_SCAN, t);
        });
        RecentHits.source(KillTracker.HITS);
        KillWatch.sink(KillTracker.SINK);
    }

    @Override
    public void register(ModuleContext ctx) {
        RunSettings.register(ctx);
        wire();
        // The map's answers, asked at each use: none while the map module is off or absent.
        ServiceRef<ChestIndex> chests = ctx.services().ref(ChestIndex.class);
        ChestTracker.chestIndex((x, y, z) -> {
            ChestIndex i = chests.find();
            return i == null ? null : i.typeAt(x, y, z);
        });
        ServiceRef<HotZoneQuery> hot = ctx.services().ref(HotZoneQuery.class);
        KillTracker.hotZone((uuid, name, x, y, z, now) -> {
            HotZoneQuery q = hot.find();
            return q == null ? null : q.eliteReason(uuid, name, x, y, z, now);
        });
        RunTracker.facts(ctx.facts());
        ctx.services().provide(RunHud.class, Dashboard.runHud());
        ctx.services().provide(PastActivity.class, new RunHistory(() -> DataDirs.of(DataLayout.CAPTURE)));
        ctx.services().provide(RunLog.class, new StoredRuns());
        ctx.services().provide(UpgradeHistory.class, new UpgradeAttempts());
        ctx.services().provide(PlayerFinds.class, FindLive.finds());
        ctx.services().provide(PlayerProfile.class, FindLive.profile());
        // The stats panel and the run title are this module's own contribution, drawn by the UI host (modular C4a).
        ctx.ui().contribute(Dashboard.contribution());
        RunBrowser.register(ctx);
        ctx.menus()
                .tab(
                        new MenuEntry(Id.of("capture", "browser"), ID, "drtcompanion.tab.runs", null, from -> {
                            net.minecraft.client.gui.screens.Screen s = ctx.ui().screen(RunBrowser.ID, from);
                            return s != null ? s : from;
                        }),
                        "runs",
                        10);
        ctx.lifecycle().onReset("pickup-tracker", DropFacts::resetPickups);
        ctx.lifecycle().onReset("upgrade-tracker", UpgradeTracker::reset);
        ctx.lifecycle().onReset("trinket-transactions", TrinketCapture::reset);
        ctx.chat().onSystemLine("trinket-purchase", TrinketCapture::chat);
        ctx.chat().onSystemLine("upgrades", UpgradeTracker::onChat);
        ctx.chat().onSystemLine("find-guild-perks", FindLive::onChat);
        ctx.lifecycle().onReset("find-tracker", FindLive::reset);
        ctx.lifecycle().onReset("world-events-altar", ConquestEvents::resetAltar);
        ctx.lifecycle().onReset("proc-feedback", ProcFeedback::reset);
        WipeReloads.register("run-store", RunStore::clearCache);

        ModuleContext.Ticks t = ctx.ticks();
        t.every("inventory", INVENTORY, TickGate.NONE, () -> DropFacts.tick(mc()));
        // Not paused: it finds the chests near you that tag a run's chest loot (map records are gated inside).
        t.every("chest-tracker", CHESTS, TickGate.NONE, CHEST_SCAN.id(), () -> ChestTracker.tick(mc()));
        t.every("world-events", WORLD_EVENTS, TickGate.EVERY_200, ConquestEvents::tick);

        rows(ctx.inputs());
        keys(ctx);
    }

    /** The capture chain and the trackers' observers, in the order they ran when the core listed them. */
    private static void rows(ModuleContext.Inputs in) {
        // The capture chain: only while capturing, and the dungeon tracker may consume a line.
        in.row(
                ChatLine.class,
                InputPhase.DEFAULT,
                "dungeon",
                "chat:dungeon",
                InputFailure.PASS,
                line -> Session.capturing() && DungeonFeature.onLine(line.clean(), line.hoverItem()));
        in.row(
                ChatLine.class,
                InputPhase.DEFAULT,
                "world",
                "chat:world",
                InputFailure.PASS,
                line -> Session.capturing() && ConquestEvents.onLine(line));
        in.row(
                ChatLine.class,
                InputPhase.DEFAULT,
                "rules",
                "chat:rules",
                InputFailure.PASS,
                line -> Session.capturing() && ChatEvents.rules(line));
        // A Profile menu page the dialog reader read: the live Item, Gem and Key Find and the profile log.
        in.row(ProfileReading.class, InputPhase.MONITOR, "find-tracker", "find-tracker", InputFailure.PASS, r -> {
            FindLive.onProfile(r);
            return false;
        });
        // The take-item packet, read before vanilla removes the ground item.
        in.row(ItemPickup.class, InputPhase.MONITOR, "pickup-tracker", "pickup-tracker", InputFailure.PASS, p -> {
            DropFacts.onCollect(p.itemEntityId(), p.collectorId(), p.amount());
            return false;
        });
        // The action bar: parsed like a GAME_INFO line, then DRT's timers take their part out of it.
        in.row(ActionBarLine.class, InputPhase.MODIFY, "chat-context", "chat-context", InputFailure.PASS, l -> {
            ChatContext.onMessage(l.text(), "GAME_INFO");
            return false;
        });
        in.row(TitleLine.class, InputPhase.MONITOR, "chat-context", "chat-context", InputFailure.PASS, l -> {
            ChatContext.onTitle(l.kind().name(), l.text());
            return false;
        });
        // Particles: the chest type, then the world events.
        in.row(ParticleSeen.class, InputPhase.MONITOR, "chest-tracker", "chest-tracker", InputFailure.PASS, p -> {
            ChestTracker.onParticle(p.type(), p.x(), p.y(), p.z());
            return false;
        });
        in.row(ParticleSeen.class, InputPhase.MONITOR, "world-events", "world-events", InputFailure.PASS, p -> {
            ConquestEvents.onParticle(p.type(), p.x(), p.y(), p.z(), p.count());
            return false;
        });
        // A block of the client level changed: the chest tracker, after the map's chunk queue.
        in.row(
                BlockChanged.class,
                InputPhase.MONITOR,
                "chest-tracker",
                "ClientLevelMixin.drt$mapBlockChanged#2",
                InputFailure.PASS,
                b -> {
                    ChestTracker.onBlockUpdate(b.pos(), b.oldState(), b.newState());
                    return false;
                });
        // The player's own attacks and uses: the chest click, then the altar (use only); the kill watch's attack row is
        // the core's.
        in.row(PlayerAction.class, InputPhase.MONITOR, "chest-click", "chest-click", InputFailure.PASS, a -> {
            if (a.kind() != PlayerAction.Kind.ATTACK_ENTITY) ChestTracker.click(a.pos());
            return false;
        });
        in.row(PlayerAction.class, InputPhase.MONITOR, "altar", "altar", InputFailure.PASS, a -> {
            // Altars: remember which end portal frame is in use (offerings come from the inventory, see WorldEvents).
            if (a.kind() == PlayerAction.Kind.USE_BLOCK && a.state().getBlock() == Blocks.END_PORTAL_FRAME)
                ConquestEvents.altarClick(a.pos());
            return false;
        });
    }

    /** The dump key (also inside container screens, where keybinds don't fire) and the run key. */
    private static void keys(ModuleContext ctx) {
        ModuleContext.Keys k = ctx.keys();
        k.mapping("dump", "key.drtcompanion.dump", InputConstants.KEY_NUMPAD9, () -> DropFacts.manualDump(false));
        k.mapping("run", "key.drtcompanion.run", InputConstants.KEY_NUMPAD7, CaptureDrtModule::runKey);
        // Keybinds don't fire inside screens: read the dump key there so bank / chest contents can be sampled.
        ctx.screens().afterInit("dump-key", (screen, in) -> {
            if (!(screen instanceof AbstractContainerScreen<?>)) return;
            in.afterKey((s, key) -> {
                if (KeyBindings.dump().matches(key)) DropFacts.manualDump(true);
                return true;
            });
        });
    }

    /** Ctrl too: with Num Lock on, some systems turn Shift + Numpad 7 into Home. */
    private static void runKey() {
        boolean shift = InputConstants.isKeyDown(InputConstants.KEY_LSHIFT)
                || InputConstants.isKeyDown(InputConstants.KEY_RSHIFT)
                || InputConstants.isKeyDown(InputConstants.KEY_LCONTROL)
                || InputConstants.isKeyDown(InputConstants.KEY_RCONTROL);
        if (shift) RunTracker.end("manual");
        else RunTracker.startNew();
    }

    private static Minecraft mc() {
        return Minecraft.getInstance();
    }

    /** The chat pipeline's front end: the chat context turns a game message into chat records. */
    private static final class Intake implements ChatIntake.Reader {
        @Override
        public void message(Component message, String type, int kinds) {
            ChatContext.onMessage(message, type, kinds);
        }

        @Override
        public @Nullable ItemStack hoverStack(Component message) {
            return ChatContext.hoverStack(message);
        }

        @Override
        public boolean hidesDropLines() {
            return ChatEvents.hidesDropLines();
        }

        @Override
        public void liveHud(String clean) {
            ChatEvents.liveHud(clean);
            // The dungeon chat names the dungeon with the run module off too: the T5 helper and the kill tiers read it.
            if (!Session.capturing()) DungeonFeature.onLine(clean, null);
        }
    }

    /** The session's view of the run tracker. */
    private static final class Recorder implements RunRecorder.Recorder {
        @Override
        public void init(File baseDir) {
            RunTracker.init(baseDir);
        }

        @Override
        public @Nullable String id() {
            return RunTracker.id();
        }

        @Override
        public void resumePending() {
            RunTracker.resumePending();
        }

        @Override
        public void saveCurrent() {
            RunTracker.saveCurrent();
        }

        @Override
        public void count(String category, String key, long n) {
            RunTracker.count(category, key, n);
        }
    }
}
