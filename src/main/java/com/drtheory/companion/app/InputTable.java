package com.drtheory.companion.app;

import com.drtheory.companion.api.v0.fact.CombatLine;
import com.drtheory.companion.app.host.ModuleStates;
import com.drtheory.companion.core.domain.Shard;
import com.drtheory.companion.core.domain.worldevent.Conquest;
import com.drtheory.companion.core.event.Phase;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.core.io.Guard;
import com.drtheory.companion.core.text.LineKinds;
import com.drtheory.companion.platform.dialog.DialogState;
import com.drtheory.companion.platform.hudtext.DrHudText;
import com.drtheory.companion.platform.input.ChatIntake;
import com.drtheory.companion.platform.input.ChatLine;
import com.drtheory.companion.platform.input.Dialog;
import com.drtheory.companion.platform.input.EntitySnapshot;
import com.drtheory.companion.platform.input.Inputs;
import com.drtheory.companion.platform.input.PlayerAction;
import com.drtheory.companion.platform.input.SessionLeft;
import com.drtheory.companion.platform.input.TabHeader;
import com.drtheory.companion.platform.session.KillWatch;
import com.drtheory.companion.platform.session.PlayerState;
import com.drtheory.companion.platform.session.SharedAbilities;
import com.drtheory.companion.platform.sound.ProcFeedback;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * Which handlers see each input record, in which order: the one place that lists them (like {@code Features.INIT} for
 * the tick). Every mixin and Fabric callback builds a {@code platform.input} record and calls {@link Inputs#dispatch};
 * the order per type is the order the same calls had before the records existed. A handler that returns true consumes
 * the input (a guard cancelling a send).
 *
 * <p>Phases (see {@code core.event.Phase}): the protection module's cancelling handlers are GUARD (it adds them through {@code ModuleContext.inputs()}, and {@code InputRows} puts them in this table: its phase runs first, whatever the order they are added in); the one consumer that is not a
 * guard (ability timers on the action bar) is DEFAULT; everything that only looks is MONITOR. Two exceptions keep today's
 * order, where an observer must run before a consumer or change what later ones read: {@code chat-context} on the action
 * bar is MODIFY (it parses the line before the timers take their part out of it), and the tooltip handlers are MODIFY
 * (they note or change the lines in order, and the upgrade preview reads them before the others change them).
 */
public final class InputTable {

    private static final Id APP = Id.of("app");
    private static final Id CHAT = Id.of("chat");
    private static final Id DIALOG = Id.of("dialog");
    private static final Id HUD = Id.of("hud");

    private InputTable() {}

    /** The dispatcher with every handler registered. */
    public static Inputs build() {
        return Inputs.builder()
                .ownersRun(ModuleStates::runs)
                // Chat and system lines (a gem / tax / XP action-bar line arrives as a SYSTEM line, see
                // ChatLine#entering). The live HUD looks in every state; the map module's observers and the run
                // module's capture chain (dungeon, world, rules) follow it.
                .on(ChatLine.class, Phase.MODIFY, CHAT, "live-hud", guarded("liveHud", InputTable::liveHud))
                // A dialog the server showed or cleared: the smiths read DialogState (the debug module logs it).
                .observe(Dialog.class, Phase.MONITOR, DIALOG, "dialog-state", d -> {
                    if (d.isCleared()) DialogState.cleared();
                    else DialogState.shown(d.shown());
                })
                // The polled HUD sources, dispatched on change by HudPoller (a tick entry).
                // The player's guild tag, from the tab header's guild block (the run tracker and the party names read
                // it).
                .observe(TabHeader.class, Phase.MONITOR, APP, "guild", InputTable::guild)
                // The shard the header names (test shards have their own characters).
                .observe(TabHeader.class, Phase.MONITOR, APP, "shard", InputTable::shard)
                // The player's own attacks: the kill watch remembers the mob you hit (the run module's chest and altar
                // rows follow).
                .observe(PlayerAction.class, Phase.MONITOR, APP, "kill-watch", a -> {
                    if (a.kind() == PlayerAction.Kind.ATTACK_ENTITY) KillWatch.onAttack(a.player(), a.entity());
                })
                // The client tick's entity list, kept for the readers that follow it in the tick.
                .observe(EntitySnapshot.class, Phase.MONITOR, APP, "keep", EntitySnapshot::keep)
                // Leaving the world: the core's own (the map module's saves are its rows), then everything forgets.
                .observe(SessionLeft.class, Phase.MONITOR, APP, "diag", l -> DiagWiring.onDisconnect())
                .observe(SessionLeft.class, Phase.MONITOR, APP, "reset", l -> {
                    Features.resetAll();
                    SharedAbilities.get().clear();
                })
                .build();
    }

    /** A chat listener under the one {@link Guard}: a throw is logged and counted as {@code chat:<name>} (never printed to chat), the line goes on to the next listener, and after repeated failures it is off until the next disconnect. */
    static Inputs.Handler<ChatLine> guarded(String name, Inputs.Handler<ChatLine> handler) {
        String id = "chat:" + name;
        return line -> Guard.shared()
                .call(id, id, Guard.Kind.CHAT, Guard.FailMode.PASS, () -> handler.handle(line), () -> false);
    }

    /** Live HUD: fish buff, hearthstone and teleport cast, gems, DPS... (not for the action bar itself). */
    private static boolean liveHud(ChatLine line) {
        if (!line.actionBar()) {
            String s = line.clean().trim();
            ModuleStates.line(s); // the modules' every-line listeners (augment: "-150G", "Transaction successful.")
            if ("SYSTEM".equals(line.type())) {
                ModuleStates.systemLine(
                        s); // the modules' chat listeners (the channel typed messages go to; the shop trades)
                ProcFeedback.onChat(s); // proc sounds, the Item Find title, DR's proc line in the DRT section
            }
            // The one writer of the running class abilities (before the lines are published to the readers).
            SharedAbilities.get().chatLine(s, playerName(), System.currentTimeMillis());
            // The core publishes the combat lines (the combat module reads them, whichever modules run).
            if (LineKinds.isCombatLine(s)) Inputs.dispatcher().publish(new CombatLine(s));
            ChatIntake.liveHud(
                    s); // ability, alignment, buff and cast lines: the run module reads them, also with capture off
        }
        return false;
    }

    private static @Nullable String playerName() {
        Minecraft mc = Minecraft.getInstance();
        return mc == null || mc.player == null ? null : mc.player.getName().getString();
    }

    /** Remembers the shard the tab header names (kept when the header names none, e.g. while it reloads). */
    private static void shard(TabHeader t) {
        Component header = t.headerText();
        Shard s = header == null ? null : Shard.fromHeader(DrHudText.parse(header).texts);
        if (s != null) PlayerState.setShard(s);
    }

    /** Remembers the guild tag the tab header shows (null while the guild block is not there). */
    private static void guild(TabHeader t) {
        Component header = t.headerText();
        String g = header == null ? null : Conquest.guildFromHeader(DrHudText.parse(header).texts);
        if (g != null) PlayerState.setGuild(g);
    }
}
