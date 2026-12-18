package com.drtheory.companion.app;

import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.core.text.Strip;
import com.drtheory.companion.feature.debug.DebugStreams;
import com.drtheory.companion.feature.debug.DebugStreams.Stream;
import com.drtheory.companion.feature.debug.DialogCapture;
import com.drtheory.companion.feature.hud.AbilityTimers;
import com.drtheory.companion.feature.hud.ChatFeed;
import com.drtheory.companion.feature.hud.CombatLive;
import com.drtheory.companion.feature.hud.DpsMeter;
import com.drtheory.companion.feature.run.ChatContext;
import com.drtheory.companion.feature.run.ChatEvents;
import com.drtheory.companion.feature.run.ProcFeedback;
import com.drtheory.companion.feature.run.parse.EquipLines;
import com.drtheory.companion.feature.run.parse.LineKinds;
import com.drtheory.companion.platform.input.ChunkLoaded;
import com.drtheory.companion.platform.input.Inputs;
import com.drtheory.companion.platform.input.PlayerAction;
import com.drtheory.companion.platform.input.Tooltip;
import com.drtheory.companion.platform.text.Legacy;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;

/**
 * The Fabric callbacks that are not a tick and not a HUD element: incoming chat (which feeds the
 * {@code ChatPipeline} through {@link ChatContext}), screens, tooltips and the player's clicks. Registered in the
 * order they were before the composition root existed.
 */
public final class Hooks {

    /** The equip block the incoming lines are in (see {@link EquipLines}). */
    private static final EquipLines EQUIP = new EquipLines();

    private Hooks() {}

    public static void register() {
        Inputs.install(InputTable.build());
        chat();
        screensAndTooltips();
        interactions();
        world();
    }

    private static void chat() {
        // overlay == true is the action bar (combat timers / cooldowns) — ignored like GAME_INFO in 1.12.
        ClientReceiveMessageEvents.GAME.register(
                (message, overlay) -> ChatContext.onMessage(message, overlay ? "GAME_INFO" : "SYSTEM"));
        // EXP chat section: EXP lines leave the main chat but are still parsed (GAME_CANCELED) and shown in the
        // section.
        ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> {
            boolean shown = mainChatShows(message, overlay);
            if (shown && !overlay) ChatHistoryLive.recordMain(Legacy.of(message));
            return shown;
        });
        ClientReceiveMessageEvents.GAME_CANCELED.register((message, overlay) -> {
            ChatContext.onMessage(message, overlay ? "GAME_INFO" : "SYSTEM");
            if (overlay) return;
            String cleanC = Strip.strip(message.getString()), rawC = Legacy.of(message);
            if (LineKinds.isExpLine(cleanC)) ChatFeed.add(ChatFeed.Channel.EXP, rawC);
            else if (Settings.CHAT_SECTION_GUILD.get() && LineKinds.isGuildLine(rawC, cleanC.trim())) {
                ItemStack item = ChatContext.hoverStack(message);
                ChatFeed.add(ChatFeed.Channel.GUILD, rawC, item, null);
                ChatHistoryLive.recordGuild(rawC, item);
            }
        });
        ClientReceiveMessageEvents.CHAT.register((message, signed, sender, params, ts) -> {
            ChatContext.onMessage(message, "CHAT");
            ChatHistoryLive.recordMain(Legacy.of(message));
        });
        ChatHistoryLive.init();
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.JOIN.register(
                (handler, sender, mc) -> CombatLive.prune());
    }

    /** Whether the main chat shows an incoming system line: false for what the mod moves to a section, a bar or nowhere. */
    private static boolean mainChatShows(Component message, boolean overlay) {
        String clean = Strip.strip(message.getString());
        // Action bar: "Dash [6s]" / "PvM Combat: [1s]" become bars (AbilityTimers); hide the text when that's all
        // it says.
        if (overlay)
            return !Strip.strip(AbilityTimers.onActionBar(Legacy.of(message))).isBlank();
        // Gear change: "old -> new" and its stat lines leave the main chat (still parsed, shown nowhere).
        boolean inEquip = EQUIP.hides(Legacy.of(message), clean, System.currentTimeMillis());
        if (Settings.HIDE_EQUIP_LINES.get() && inEquip) return false;
        if (Settings.CHAT_SECTION_EXP.get() && LineKinds.isExpLine(clean)) return false;
        // Damage dealt / taken and combat notices → the DMG section (DpsMeter adds them there; still parsed).
        if (Settings.CHAT_SECTION_DMG.get() && DpsMeter.isCombatLine(clean)) return false;
        // Guild chat → its own window above the classic chat.
        if (Settings.CHAT_SECTION_GUILD.get() && LineKinds.isGuildLine(Legacy.of(message), clean.trim())) return false;
        // "Fish Buff: … (20s)" → the buff bar in the frame (the line is still parsed).
        if (Settings.ABILITY_BARS.get() && LineKinds.isFishBuff(clean)) return false;
        // Teleport countdown spam → the cast bar under the crosshair.
        if (Settings.ABILITY_BARS.get() && LineKinds.isTeleportCountdown(clean)) return false;
        // DR's proc lines stay, move to the DRT section or go, by the player's choice per kind.
        if (!ProcFeedback.mainChatShows(clean)) return false;
        // Drop announcements move to the DRT section (item on hover there).
        return !(ChatEvents.hidesDropLines() && LineKinds.isDropLine(clean));
    }

    private static void world() {
        ClientChunkEvents.CHUNK_LOAD.register((level, chunk) -> Inputs.dispatch(
                new ChunkLoaded(level, chunk.getPos().x(), chunk.getPos().z())));
    }

    private static void screensAndTooltips() {
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (DebugStreams.on(Stream.DIALOGS)) DialogCapture.screen(screen); // debug: dialogs' layout
            if (screen instanceof ChatScreen) {
                ScreenMouseEvents.allowMouseScroll(screen)
                        .register((s, mx, my, sx, sy) -> ChatFeed.onScroll(mx, my, sy));
            }
        });
        ItemTooltipCallback.EVENT.register((stack, ctx, flag, lines) -> Inputs.dispatch(new Tooltip(stack, lines)));
    }

    private static void interactions() {
        AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (level.isClientSide())
                Inputs.dispatch(new PlayerAction(PlayerAction.Kind.ATTACK_ENTITY, player, entity, null, null));
            return InteractionResult.PASS;
        });
        AttackBlockCallback.EVENT.register((player, level, hand, pos, dir) -> {
            if (level.isClientSide())
                Inputs.dispatch(new PlayerAction(PlayerAction.Kind.ATTACK_BLOCK, player, null, pos, null));
            return InteractionResult.PASS;
        });
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (level.isClientSide())
                Inputs.dispatch(new PlayerAction(
                        PlayerAction.Kind.USE_BLOCK,
                        player,
                        null,
                        hit.getBlockPos(),
                        level.getBlockState(hit.getBlockPos())));
            return InteractionResult.PASS;
        });
    }
}
