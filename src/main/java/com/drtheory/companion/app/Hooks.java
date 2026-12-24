package com.drtheory.companion.app;

import com.drtheory.companion.app.host.ModuleStates;
import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.core.text.EquipLines;
import com.drtheory.companion.core.text.Strip;
import com.drtheory.companion.hud.chat.ChatFeed;
import com.drtheory.companion.platform.HudSeams;
import com.drtheory.companion.platform.QolPolicy;
import com.drtheory.companion.platform.input.ChatIntake;
import com.drtheory.companion.platform.input.ChunkLoaded;
import com.drtheory.companion.platform.input.Inputs;
import com.drtheory.companion.platform.input.LineClassifier;
import com.drtheory.companion.platform.input.LineKind;
import com.drtheory.companion.platform.input.PlayerAction;
import com.drtheory.companion.platform.input.SessionLeft;
import com.drtheory.companion.platform.input.Tooltip;
import com.drtheory.companion.platform.sound.ProcFeedback;
import com.drtheory.companion.platform.text.Legacy;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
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
 * chat listeners of {@code InputTable} through {@link ChatIntake}), screens, tooltips and the player's clicks. Registered in the
 * order they were before the composition root existed.
 */
public final class Hooks {

    /** The equip block the incoming lines are in (see {@link EquipLines}). */
    private static final EquipLines EQUIP = new EquipLines();

    /** The last game message classified and its kinds (see {@link #kindsOf}). */
    private static Component lastMessage;

    private static int lastKinds;

    private Hooks() {}

    public static void register() {
        Inputs table = InputTable.build();
        ModuleStates.attachInputs(table);
        Inputs.install(table);
        chat();
        screensAndTooltips();
        interactions();
        world();
    }

    private static void chat() {
        // overlay == true is the action bar (combat timers / cooldowns) — ignored like GAME_INFO in 1.12.
        ClientReceiveMessageEvents.GAME.register((message, overlay) ->
                ChatIntake.message(message, overlay ? "GAME_INFO" : "SYSTEM", kindsOf(message, overlay)));
        // EXP chat section: EXP lines leave the main chat but are still parsed (GAME_CANCELED) and shown in the
        // section.
        ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> {
            boolean shown = mainChatShows(message, overlay);
            if (shown && !overlay) ChatHistoryLive.recordMain(Legacy.of(message));
            return shown;
        });
        ClientReceiveMessageEvents.GAME_CANCELED.register((message, overlay) -> {
            int kinds = kindsOf(message, overlay);
            ChatIntake.message(message, overlay ? "GAME_INFO" : "SYSTEM", kinds);
            if (overlay) return;
            String rawC = Legacy.of(message);
            if ((kinds & LineKind.EXP.bit()) != 0) ChatFeed.add(ChatFeed.Channel.EXP, rawC);
            else if (Settings.CHAT_SECTION_GUILD.get() && (kinds & LineKind.GUILD.bit()) != 0) {
                ItemStack item = ChatIntake.hoverStack(message);
                ChatFeed.add(ChatFeed.Channel.GUILD, rawC, item, null);
                ChatHistoryLive.recordGuild(rawC, item);
            } else if (Settings.CHAT_SECTION_PARTY.get() && (kinds & LineKind.PARTY.bit()) != 0) {
                ItemStack item = ChatIntake.hoverStack(message);
                ChatFeed.add(ChatFeed.Channel.PARTY, rawC, item, null);
                ChatHistoryLive.recordParty(rawC, item);
            } else if (Settings.CHAT_SECTION_MESSAGES.get() && (kinds & LineKind.MESSAGE.bit()) != 0) {
                ItemStack item = ChatIntake.hoverStack(message);
                ChatFeed.add(ChatFeed.Channel.MESSAGES, rawC, item, null);
                ChatHistoryLive.recordMessages(rawC, item);
            }
        });
        ClientReceiveMessageEvents.CHAT.register((message, signed, sender, params, ts) -> {
            ChatIntake.message(message, "CHAT");
            ChatHistoryLive.recordMain(Legacy.of(message));
        });
        ChatHistoryLive.init();
    }

    /**
     * The {@link LineKind} mask of an incoming game message, classified once: ALLOW_GAME computes it and keeps it for
     * the same message object, which GAME or GAME_CANCELED (and {@link ChatIntake#message}) then reuse. All three run
     * on the client thread, one message after the other.
     */
    private static int kindsOf(Component message, boolean overlay) {
        Component last = lastMessage;
        if (last == message) return lastKinds;
        String type = overlay ? "GAME_INFO" : "SYSTEM";
        int kinds = LineClassifier.classify(type, Strip.strip(message.getString()), Legacy.of(message));
        lastKinds = kinds;
        lastMessage = message;
        return kinds;
    }

    /** Whether the main chat shows an incoming system line: false for what the mod moves to a section, a bar or nowhere. */
    static boolean mainChatShows(Component message, boolean overlay) {
        String clean = Strip.strip(message.getString());
        // Action bar: "Dash [6s]" / "PvM Combat: [1s]" become bars (AbilityTimers); hide the text when that's all
        // it says.
        if (overlay) {
            kindsOf(message, true);
            return !Strip.strip(HudSeams.actionBarText(Legacy.of(message))).isBlank();
        }
        int kinds = kindsOf(message, false);
        // Gear change: "old -> new" and its stat lines leave the main chat (still parsed, shown nowhere).
        boolean inEquip = EQUIP.hides(Legacy.of(message), clean, System.currentTimeMillis());
        if (QolPolicy.hideEquipLines() && inEquip) return false;
        if (Settings.CHAT_SECTION_EXP.get() && (kinds & LineKind.EXP.bit()) != 0) return false;
        // Damage dealt / taken and combat notices → the DMG section (DpsMeter adds them there; still parsed).
        if (Settings.CHAT_SECTION_DMG.get() && (kinds & LineKind.COMBAT.bit()) != 0) return false;
        // Guild chat → its own window above the classic chat.
        if (Settings.CHAT_SECTION_GUILD.get() && (kinds & LineKind.GUILD.bit()) != 0) return false;
        // Party chat and private messages → their own windows above the guild one.
        if (Settings.CHAT_SECTION_PARTY.get() && (kinds & LineKind.PARTY.bit()) != 0) return false;
        if (Settings.CHAT_SECTION_MESSAGES.get() && (kinds & LineKind.MESSAGE.bit()) != 0) return false;
        // "Fish Buff: … (20s)" → the buff bar in the frame (the line is still parsed).
        if (HudSeams.hidesKinds(kinds & LineKind.FISH_BUFF.bit())) return false;
        // Teleport countdown spam → the cast bar under the crosshair.
        if (HudSeams.hidesKinds(kinds & LineKind.TELEPORT_COUNTDOWN.bit())) return false;
        // DR's proc lines stay, move to the DRT section or go, by the player's choice per kind.
        if (!ProcFeedback.mainChatShows(clean)) return false;
        // Drop announcements move to the DRT section (item on hover there).
        return !(ChatIntake.hidesDropLines() && (kinds & LineKind.DROP.bit()) != 0);
    }

    private static void world() {
        // The one DISCONNECT callback of the mod: its listeners (save, forget) are listed in InputTable.
        ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> Inputs.dispatch(new SessionLeft()));
        ClientChunkEvents.CHUNK_LOAD.register((level, chunk) -> Inputs.dispatch(
                new ChunkLoaded(level, chunk.getPos().x(), chunk.getPos().z())));
    }

    private static void screensAndTooltips() {
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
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
