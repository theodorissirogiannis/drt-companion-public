package com.drtheory.companion.app;

import com.drtheory.companion.api.v0.TickGate;
import com.drtheory.companion.api.v0.ui.UiAnchor;
import com.drtheory.companion.api.v0.ui.UiContribution;
import com.drtheory.companion.api.v0.ui.UiInput;
import com.drtheory.companion.api.v0.ui.UiNode;
import com.drtheory.companion.api.v0.ui.UiSurface;
import com.drtheory.companion.api.v0.ui.VanillaPart;
import com.drtheory.companion.app.host.Contributions;
import com.drtheory.companion.app.host.ModuleStates;
import com.drtheory.companion.app.menu.GuiWelcome;
import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.core.diag.Perf;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.core.io.Guard;
import com.drtheory.companion.core.io.PlayerNotices;
import com.drtheory.companion.hud.chat.ChatFeed;
import com.drtheory.companion.platform.ContainerLook;
import com.drtheory.companion.platform.debug.DebugStore;
import com.drtheory.companion.platform.dialog.DialogState;
import com.drtheory.companion.platform.dialog.ProfileReader;
import com.drtheory.companion.platform.hudtext.DrBarsReader;
import com.drtheory.companion.platform.input.EntitySnapshot;
import com.drtheory.companion.platform.input.HudPoller;
import com.drtheory.companion.platform.input.Inputs;
import com.drtheory.companion.platform.session.CastArtifact;
import com.drtheory.companion.platform.session.KillWatch;
import com.drtheory.companion.platform.session.PlayerState;
import com.drtheory.companion.platform.session.SkillStore;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * The official features' tick, reset and stop contributions, registered through the core's {@link Contributions.Owner}
 * the way a module registers its own (until each feature moves into its module). The order is the behaviour (several
 * callbacks share Fabric events and state): ticks run in ascending order, spaced by {@link #STEP} so a module can slot
 * an entry between two of them; resets and stops run in registration order. {@code FeaturesTest} pins all three.
 */
final class CoreContributions {

    /** The gap between two consecutive official tick entries. */
    static final int STEP = 10;

    private final Contributions.Owner o;
    private int next;

    private CoreContributions(Contributions.Owner o) {
        this.o = o;
    }

    static void register(Contributions.Owner o) {
        CoreContributions c = new CoreContributions(o);
        c.registerStops();
        c.registerResets();
        c.registerTicks();
        c.registerInventoryButton();
        // The skill tree is read here, for the HUD's passive rows and the Combat tab's modifiers alike.
        DialogState.onShown(SkillStore::onDialog);
        // The Profile menu's stats, skill nodes, trinkets and shard become core inputs.
        ProfileReader.register();
    }

    private void tick(String id, TickGate gate, Perf.Key perf, Consumer<Minecraft> body) {
        o.tick(id, (++next) * STEP, gate, perf, body);
    }

    private static void entities(Minecraft mc) {
        Inputs.dispatch(EntitySnapshot.take(mc));
    }

    /** Game exit: close the debug session (end time into session.json). */
    private void registerStops() {
        o.onStop("debug-logger", DebugStore::end);
    }

    /**
     * Disconnect from a server, in order, after the features' own disconnect callbacks (the map saves first): what a
     * feature remembers of the world it left is forgotten, so the next world starts empty and nothing stale is drawn.
     */
    private void registerResets() {
        // The boss-bar read model, and what it fed (XP, session location, party), forgotten on disconnect.
        o.onReset("boss-bars-read", DrBarsReader::reset);
        // mob-health-hud, hud-live and the other state of the HUD elements: the hud module resets them.
        o.onReset("player-guild", PlayerState::resetGuild);
        o.onReset("player-shard", PlayerState::resetShard);
        o.onReset("chat-feed", ChatFeed::reset);
        o.onReset("guard", () -> {
            Guard.resetShared();
            GuardNotice.forget(ModuleStates.health());
        });
        o.onReset("player-notices", PlayerNotices::resetShared);
        o.onReset("hud-poller", HudPoller::reset);
        o.onReset("skill-store", SkillStore::reset);
        o.onReset("cast-artifact", CastArtifact::reset);
    }

    /**
     * The "» MENU" tab of the restyled player inventory ({@link Settings#INVENTORY_MENU_BUTTON}): a collapsed-tab look like the
     * side panels', anchored to the bottom of the tabs area so the host sticks it above the divider (or right under the lowest
     * tab when they reach it). A click opens the mod's menu.
     */
    private void registerInventoryButton() {
        o.ui().contribute(UiContribution.of(
                        Id.of("core", "inventory_menu"),
                        UiSurface.SCREEN_SIDE,
                        UiAnchor.to(
                                VanillaPart.INVENTORY_TABS, UiAnchor.Edge.BOTTOM_LEFT, UiAnchor.Edge.BOTTOM_LEFT, 0, 0),
                        100,
                        CoreContributions::menuButton)
                .onScreens(s -> s instanceof InventoryScreen)
                .withInput(new UiInput() {
                    @Override
                    public boolean click(String key, double x, double y, int button) {
                        if (button != InputConstants.MOUSE_BUTTON_LEFT || !"expand".equals(key)) return false;
                        GuiWelcome.openMenu(Minecraft.getInstance());
                        return true;
                    }
                }));
    }

    private static @Nullable UiNode menuButton() {
        if (!Settings.INVENTORY_MENU_BUTTON.get()
                || !(Minecraft.getInstance().gui.screen() instanceof InventoryScreen inv)
                || !ContainerLook.restyled(inv)) return null;
        return new UiNode.Panel(null, List.of(new UiNode.Button("expand", Component.literal("§c» §fMENU"))));
    }

    private void registerTicks() {
        // The boss bars: read here, with the HUD module off too (session location, party status, the event sinks); the
        // HUD module's slot timers follow at order 11.
        tick("bossbars", TickGate.NONE, null, DrBarsReader::tick);
        // The sidebar, tab header and boss bars, dispatched once per change (debug rows, event watch).
        tick("hud-poller", TickGate.NONE, null, HudPoller::tick);
        next++; // augment: its module registers it at this position
        next++; // augment-once: its module registers it at this position
        next++; // orbing: its module registers it at this position
        // The level's entity list, taken once for the six readers below (shopping to the pond observer).
        tick("entities", TickGate.NONE, null, CoreContributions::entities);
        next++; // shopping: its module registers it at this position
        next++; // inventory: the run module registers it at this position
        // The kill watch: kills are seen (and published) with the run module off too; the run module's sink records
        // them.
        tick("kills", TickGate.NONE, null, KillWatch::tick);
        next++; // chest-tracker: the run module registers it at this position
        next++; // debug-logger: the debug module registers it at this position
        next += 9; // region-log to map-perf-log (the map and its observers): the map module registers them at these
        // positions
        next++; // combat: its module registers it at this position
        next++; // hud-live: the hud module registers it at this position
        // event-watch: the event module registers it between this entry and welcome (order 225)
        tick("welcome", TickGate.NONE, null, GuiWelcome::tick);
        next++; // hearthstone: the hud module registers it at this position
        next++; // refinery: its module registers it at this position
        next += 2; // mini-quests and durability-pop: the hud module registers them at these positions
        next++; // death-messages: its module registers it at this position
        next++; // dry: its module registers it at this position
        next++; // waypoints: the map module registers it at this position
        next++; // world-events: the run module registers it at this position
        tick("key-bindings", TickGate.NONE, null, KeyActions::tick);
        tick("auto-save", TickGate.NONE, null, mc -> AutoSave.tick());
        // The artifact a quickcast fires is in the hand for a moment only (the HUD also looks every frame).
        tick("cast-artifact", TickGate.NONE, null, CastArtifact::watch);
    }
}
