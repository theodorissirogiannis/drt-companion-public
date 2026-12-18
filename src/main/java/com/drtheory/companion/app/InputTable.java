package com.drtheory.companion.app;

import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.feature.augment.AugmentModule;
import com.drtheory.companion.feature.debug.DebugLogger;
import com.drtheory.companion.feature.debug.DebugStreams;
import com.drtheory.companion.feature.debug.DebugStreams.Stream;
import com.drtheory.companion.feature.debug.DialogCapture;
import com.drtheory.companion.feature.hud.AbilityTimers;
import com.drtheory.companion.feature.hud.CombatLive;
import com.drtheory.companion.feature.hud.NbtTooltip;
import com.drtheory.companion.feature.hud.QualityRoll;
import com.drtheory.companion.feature.hud.UpgradePreview;
import com.drtheory.companion.feature.map.ChunkScanner;
import com.drtheory.companion.feature.map.MapModule;
import com.drtheory.companion.feature.map.obs.HotPromotions;
import com.drtheory.companion.feature.protection.ProtectionHook;
import com.drtheory.companion.feature.refinery.Refinery;
import com.drtheory.companion.feature.run.ChatContext;
import com.drtheory.companion.feature.run.ChestTracker;
import com.drtheory.companion.feature.run.KillTracker;
import com.drtheory.companion.feature.run.PickupTracker;
import com.drtheory.companion.feature.run.WorldEvents;
import com.drtheory.companion.feature.run.parse.ChatLine;
import com.drtheory.companion.feature.smith.DialogState;
import com.drtheory.companion.platform.input.ActionBarLine;
import com.drtheory.companion.platform.input.BlockChanged;
import com.drtheory.companion.platform.input.BossBarState;
import com.drtheory.companion.platform.input.ChunkLoaded;
import com.drtheory.companion.platform.input.ContainerClick;
import com.drtheory.companion.platform.input.ContainerSnapshot;
import com.drtheory.companion.platform.input.Dialog;
import com.drtheory.companion.platform.input.EntitySnapshot;
import com.drtheory.companion.platform.input.Inputs;
import com.drtheory.companion.platform.input.ItemPickup;
import com.drtheory.companion.platform.input.Outbound;
import com.drtheory.companion.platform.input.ParticleSeen;
import com.drtheory.companion.platform.input.Payload;
import com.drtheory.companion.platform.input.PlayerAction;
import com.drtheory.companion.platform.input.Sidebar;
import com.drtheory.companion.platform.input.SoundHeard;
import com.drtheory.companion.platform.input.TabHeader;
import com.drtheory.companion.platform.input.TitleLine;
import com.drtheory.companion.platform.input.Tooltip;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.block.Blocks;

/**
 * Which handlers see each input record, in which order: the one place that lists them (like {@code Features.TICKS} for
 * the tick). Every mixin and Fabric callback builds a {@code platform.input} record and calls {@link Inputs#dispatch};
 * the order per type is the order the same calls had before the records existed. A handler that returns true consumes
 * the input (a guard cancelling a send).
 */
public final class InputTable {

    private InputTable() {}

    /** The dispatcher with every handler registered. */
    public static Inputs build() {
        return Inputs.builder()
                // Chat, system, action-bar and title text: the pipeline lists its own handlers (ChatPipeline).
                .observe(ChatLine.class, "chat-pipeline", ChatPipeline::dispatch)
                // The take-item packet, read before vanilla removes the ground item.
                .observe(
                        ItemPickup.class,
                        "pickup-tracker",
                        p -> PickupTracker.onCollect(p.itemEntityId(), p.collectorId(), p.amount()))
                // The action bar: parsed like a GAME_INFO line, then DRT's timers take their part out of it.
                .observe(ActionBarLine.class, "chat-context", l -> ChatContext.onMessage(l.text(), "GAME_INFO"))
                .on(ActionBarLine.class, "ability-timers", AbilityTimers::onActionBar)
                .observe(
                        TitleLine.class,
                        "chat-context",
                        l -> ChatContext.onTitle(l.kind().name(), l.text()))
                // Particles: the hot-zone promotion, the chest type, the world events, then the debug row.
                .observe(
                        ParticleSeen.class,
                        "hot-promotions",
                        p -> HotPromotions.SHARED.onParticle(p.type(), p.x(), p.y(), p.z(), p.count(), p.atMillis()))
                .observe(
                        ParticleSeen.class,
                        "chest-tracker",
                        p -> ChestTracker.onParticle(p.type(), p.x(), p.y(), p.z()))
                .observe(
                        ParticleSeen.class,
                        "world-events",
                        p -> WorldEvents.onParticle(p.type(), p.x(), p.y(), p.z(), p.count()))
                .observe(
                        ParticleSeen.class,
                        "debug-logger",
                        p -> DebugLogger.particle(p.type(), p.x(), p.y(), p.z(), p.count(), p.colour()))
                .observe(
                        SoundHeard.class, "combat-procs", s -> CombatLive.sound(s.id(), s.pitch(), s.x(), s.y(), s.z()))
                .observe(
                        SoundHeard.class,
                        "debug-logger",
                        s -> DebugLogger.sound(s.id(), s.x(), s.y(), s.z(), s.volume(), s.pitch(), s.entityId()))
                // A dialog the server showed or cleared: the smiths read DialogState; the debug capture logs it.
                .observe(Dialog.class, "dialog-state", d -> {
                    if (d.isCleared()) DialogState.cleared();
                    else DialogState.shown(d.shown());
                })
                .observe(Dialog.class, "dialog-capture", d -> {
                    if (!DebugStreams.on(Stream.DIALOGS)) return;
                    if (d.isCleared()) DialogCapture.cleared();
                    else DialogCapture.shown(d.shown());
                })
                // A packet about to be sent: Protection may cancel a dialog answer (and then nothing logs it).
                .isolated(
                        Outbound.class,
                        "protection",
                        "ClientCommonPacketListenerMixin.drt$send",
                        o -> ProtectionHook.blocksSend(o.packet()))
                // The player's own click on a smith dialog's Augment button: a manual roll for the augment history.
                .observe(Outbound.class, "augment-manual", o -> AugmentModule.onSend(o.packet()))
                .observe(Outbound.class, "dialog-capture", o -> {
                    if (DebugStreams.on(Stream.DIALOGS)) DialogCapture.sent(o.packet());
                })
                // Every container click, before its packet is built: the Protection guard.
                .on(
                        ContainerClick.class,
                        "protection",
                        c -> ProtectionHook.blocks(c.containerId(), c.slot(), c.button(), c.input(), c.player()))
                // The same click on the Village Refinery's screen: the ore count may change by hand, not by smelting.
                .observe(ContainerClick.class, "refinery", c -> Refinery.onClick())
                // A plugin channel's id, for debug channels.jsonl; the handler hops to the main thread itself.
                .observe(
                        Payload.class,
                        "debug-logger",
                        p -> Minecraft.getInstance().execute(() -> DebugLogger.channel(p.id())))
                // A block of the client level changed: the map's chunk queue, then the vault chests (each fails alone).
                .observeIsolated(
                        BlockChanged.class,
                        "chunk-scanner",
                        "ClientLevelMixin.drt$mapBlockChanged",
                        b -> ChunkScanner.onBlockChanged(b.level(), b.pos(), b.oldState(), b.newState()))
                .observeIsolated(
                        BlockChanged.class,
                        "chest-tracker",
                        "ClientLevelMixin.drt$mapBlockChanged#2",
                        b -> ChestTracker.onBlockUpdate(b.pos(), b.oldState(), b.newState()))
                // A chunk finished loading: the map scans it and its southern and eastern neighbours.
                .observe(ChunkLoaded.class, "map", c -> MapModule.onChunkLoaded(c.level(), c.x(), c.z()))
                // The player's own attacks and uses: the kill tracker, then the chest click, then the altar (use only).
                .observe(PlayerAction.class, "kill-tracker", a -> {
                    if (a.kind() == PlayerAction.Kind.ATTACK_ENTITY) KillTracker.onAttack(a.player(), a.entity());
                })
                .observe(PlayerAction.class, "chest-click", a -> {
                    if (a.kind() != PlayerAction.Kind.ATTACK_ENTITY) ChestTracker.click(a.pos());
                })
                .observe(PlayerAction.class, "altar", a -> {
                    // Altars: remember which end portal frame is in use (offerings come from the inventory, see
                    // WorldEvents).
                    if (a.kind() == PlayerAction.Kind.USE_BLOCK && a.state().getBlock() == Blocks.END_PORTAL_FRAME)
                        WorldEvents.altarClick(a.pos());
                })
                // Hold Shift over gear: its lines are noted before the other handlers change them, for the upgrade
                // preview.
                .observe(
                        Tooltip.class,
                        "upgrade-preview",
                        t -> UpgradePreview.onTooltip(
                                t.stack(),
                                t.lines(),
                                InputConstants.isKeyDown(InputConstants.KEY_LSHIFT)
                                        || InputConstants.isKeyDown(InputConstants.KEY_RSHIFT)))
                // The item tooltip being built: the quality roll line, with the HUD module on.
                .observe(Tooltip.class, "quality-roll", t -> {
                    if (Settings.MODULE_HUD.get()) QualityRoll.onTooltip(t.lines());
                })
                // Hold Alt over an item: its custom data (NBT) under the tooltip, when the setting is on.
                .observe(
                        Tooltip.class,
                        "nbt-tooltip",
                        t -> NbtTooltip.onTooltip(
                                t.stack(),
                                t.lines(),
                                InputConstants.isKeyDown(InputConstants.KEY_LALT)
                                        || InputConstants.isKeyDown(InputConstants.KEY_RALT)))
                // The debug logger's polled sources, built at its own cadence in DebugLogger.tick.
                .observe(Sidebar.class, "debug-logger", DebugLogger::onSidebar)
                .observe(TabHeader.class, "debug-logger", DebugLogger::onTabHeader)
                .observe(BossBarState.class, "debug-logger", DebugLogger::onBossBars)
                .observe(ContainerSnapshot.class, "debug-logger", DebugLogger::onContainer)
                // The client tick's entity list, kept for the readers that follow it in the tick.
                .observe(EntitySnapshot.class, "keep", EntitySnapshot::keep)
                .build();
    }
}
