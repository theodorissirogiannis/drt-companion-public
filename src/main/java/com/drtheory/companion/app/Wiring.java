package com.drtheory.companion.app;

import com.drtheory.companion.app.menu.MenuShell;
import com.drtheory.companion.core.config.CompanionConfig;
import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.feature.augment.AugmentModule;
import com.drtheory.companion.feature.channel.ChatChannels;
import com.drtheory.companion.feature.debug.DebugLogger;
import com.drtheory.companion.feature.event.HotZone;
import com.drtheory.companion.feature.hud.BossBarFilter;
import com.drtheory.companion.feature.hud.ChatFeed;
import com.drtheory.companion.feature.hud.ChatFrame;
import com.drtheory.companion.feature.hud.CombatLive;
import com.drtheory.companion.feature.hud.CrossbowHud;
import com.drtheory.companion.feature.hud.DrHudText;
import com.drtheory.companion.feature.hud.NameplateText;
import com.drtheory.companion.feature.hud.OffhandRule;
import com.drtheory.companion.feature.hud.RecentHits;
import com.drtheory.companion.feature.hud.SlotOverlay;
import com.drtheory.companion.feature.hud.UpgradePreview;
import com.drtheory.companion.feature.map.ChunkScanner;
import com.drtheory.companion.feature.map.MapConfigSection;
import com.drtheory.companion.feature.map.MapModule;
import com.drtheory.companion.feature.map.Waypoints;
import com.drtheory.companion.feature.map.obs.DungeonBosses;
import com.drtheory.companion.feature.map.obs.HotZoneRegions;
import com.drtheory.companion.feature.orbing.EnchanterUpgrades;
import com.drtheory.companion.feature.orbing.OrbingModule;
import com.drtheory.companion.feature.protection.ProtectionModule;
import com.drtheory.companion.feature.run.ChestTracker;
import com.drtheory.companion.feature.run.KillTracker;
import com.drtheory.companion.feature.shopping.ShopLog;
import com.drtheory.companion.feature.shopping.ShopMarkerStore;
import com.drtheory.companion.feature.shopping.ShopPlaceStore;
import com.drtheory.companion.feature.shopping.ShopTrades;
import com.drtheory.companion.feature.shopping.ShoppingModule;
import com.drtheory.companion.feature.smith.DialogState;
import com.drtheory.companion.platform.GameHooks;
import com.drtheory.companion.ui.PanelLayer;
import java.util.List;

/**
 * Every registration of the composition root that needs no Fabric: which feature answers which hook, in which order.
 * The mod calls {@link #installPure} first thing at startup (the config extension must be in before the config is
 * loaded); the tests call it too, so they run on the wiring the mod runs on. Fabric callbacks and key mappings stay with
 * the features' {@code init} ({@link Features#INIT}) and {@link Hooks}.
 */
public final class Wiring {

    /** One registration. */
    record Step(String id, Runnable install) {}

    /** The registrations, in order: several hooks keep a list, so the order is the behaviour. */
    static final List<Step> STEPS = List.of(
            new Step("config-map", () -> CompanionConfig.extend(MapConfigSection.INSTANCE)),
            new Step("session-host", SessionHost::install),
            new Step("menu-shell", MenuShell::install),
            new Step("panel-orbing", OrbingModule::registerPanel),
            new Step("panel-shopping", ShoppingModule::registerPanel),
            new Step("panel-protection", ProtectionModule::registerPanel),
            new Step("slot-overlay", () -> GameHooks.onSlot(SlotOverlay::draw)),
            new Step("slot-protection", () -> GameHooks.onSlot(ProtectionModule::outline)),
            new Step("chat-tooltip", () -> GameHooks.chatTooltip(ChatFeed::tooltip)),
            new Step("chat-input-tag", () -> GameHooks.chatInputTag(ChatChannels::inputTag)),
            new Step(
                    "screen-panels",
                    () -> GameHooks.screenPanels((screen, g, mx, my, pt) -> {
                        PanelLayer.draw(screen, g, mx, my, pt);
                        UpgradePreview.draw(g, mx, my);
                    })),
            new Step("chat-frame", () -> GameHooks.chatFrame(ChatFrame.INSTANCE)),
            new Step(
                    "offhand",
                    () -> GameHooks.offhand(off ->
                            OffhandRule.hide(Settings.HIDE_OFFHAND_CROSSBOW.get(), CrossbowHud.isCrossbowItem(off)))),
            new Step("bar-filter", () -> GameHooks.barFilter(BossBarFilter::visible)),
            new Step("nameplate", () -> GameHooks.nameplate(NameplateText::laidOut)),
            new Step("chunk-chests", () -> ChunkScanner.onChunk(ChestTracker::scanChunk)),
            new Step(
                    "bar-describer",
                    () -> DebugLogger.describeBars(bar -> DrHudText.parse(bar).describe(true))),
            new Step("recent-hits", () -> RecentHits.source(KillTracker.HITS)),
            new Step(
                    "combat-bosses",
                    () -> CombatLive.bosses(name -> DungeonBosses.isFixedBoss(MapModule.spawnWorld(), name))),
            new Step("hot-zone-regions", () -> HotZone.regionNames(HotZoneRegions::names)),
            new Step("dialog-enchanter", () -> DialogState.onShown(EnchanterUpgrades::onShown)),
            new Step("dialog-augment", () -> DialogState.onShown(AugmentModule::onDialog)),
            new Step("shop-waypoints", () -> {
                Waypoints.extra(ShopWaypoints::places);
                Waypoints.extraRemover(ShopWaypoints::unmark, ShopWaypoints::unmarkLabel);
            }),
            new Step("dialog-trades", () -> DialogState.onShown(ShopTrades::onDialog)),
            new Step("close-marker", () -> ShoppingModule.addCloseListener(ShopMarkerStore::onClose)),
            new Step("close-places", () -> ShoppingModule.addCloseListener(ShopPlaceStore::onClose)),
            new Step("close-log", () -> ShoppingModule.addCloseListener(ShopLog::onClose)));

    private static boolean done;

    private Wiring() {}

    /** Runs {@link #STEPS} once; calling it again does nothing (the hooks keep lists, a second run would double them). */
    public static synchronized void installPure() {
        if (done) return;
        done = true;
        for (Step s : STEPS) s.install().run();
    }
}
