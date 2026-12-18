package com.drtheory.companion.app;

import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.feature.augment.AugmentModule;
import com.drtheory.companion.feature.channel.ChatChannels;
import com.drtheory.companion.feature.death.DeathWatch;
import com.drtheory.companion.feature.hud.EventWatch;
import com.drtheory.companion.feature.map.EventWaypoints;
import com.drtheory.companion.feature.map.Waypoints;
import com.drtheory.companion.feature.map.obs.PondObserver;
import com.drtheory.companion.feature.map.obs.VaultKeyObserver;
import com.drtheory.companion.feature.refinery.Refinery;
import com.drtheory.companion.feature.run.ChatEvents;
import com.drtheory.companion.feature.run.ChatHandler;
import com.drtheory.companion.feature.run.DungeonTracker;
import com.drtheory.companion.feature.run.ProcFeedback;
import com.drtheory.companion.feature.run.WorldEvents;
import com.drtheory.companion.feature.run.parse.ChatLine;
import com.drtheory.companion.feature.run.parse.LineKinds;
import com.drtheory.companion.feature.shopping.ShopTrades;
import com.drtheory.companion.platform.session.Session;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Every line goes through {@link #HANDLERS} in this order: the map observers, the live HUD (works with capture off),
 * then the capture chain, which stops at the first handler that consumes the line. A plain list: the order is the
 * behaviour (the dungeon and world parsers keep state and must see a line before the generic rules do).
 */
public final class ChatPipeline {

    /** How many handlers at the head of the list are observers (only a chat or system message reaches them). */
    private static final int OBSERVERS = 2;

    static final List<ChatHandler> HANDLERS = List.of(
            observer(PondObserver::onChat),
            observer(VaultKeyObserver::onChat),
            // Live HUD: fish buff, hearthstone and teleport cast, gems, DPS... (not for the action bar).
            line -> {
                if (!line.actionBar()) {
                    String s = line.clean().trim();
                    AugmentModule.onChat(s); // "-150G", "Transaction successful."
                    if ("SYSTEM".equals(line.type())) {
                        ShopTrades.onChat(s); // "SOLD 1x ...", "You bought 1x..."
                        DeathWatch.onChat(s); // a failed enchant scroll ends the line-80 streak
                        Refinery.onChat(s); // the guild village refinery
                        ChatChannels.onChat(s); // the channel typed messages go to
                        ProcFeedback.onChat(s); // proc sounds, the Item Find title, DR's proc line in the DRT section
                    }
                    ChatEvents.liveHud(s);
                }
                return false;
            },
            // Conquest lines: tracked and logged even with capture off.
            line -> {
                if (!line.actionBar()) {
                    EventWatch.onChat(line.clean(), new ArrayList<>(line.hovers()));
                    EventWaypoints.onChat(
                            line.clean(),
                            line.hovers(),
                            Settings.RIFT_WAYPOINTS.get(),
                            Settings.GATEWAY_WAYPOINTS.get(),
                            Waypoints.eventWorld(),
                            System.currentTimeMillis());
                }
                return false;
            },
            line -> !Session.capturing(),
            // Action bar: only gem / tax / XP lines are of interest (combat timers and cooldowns are noise).
            line -> {
                if (!line.actionBar()) return false;
                if (LineKinds.actionBarOfInterest(line.clean())) run(line.asSystem(), OBSERVERS);
                return true;
            },
            line -> DungeonTracker.onLine(line.clean(), line.hoverItem()),
            WorldEvents::onLine,
            ChatEvents::rules);

    private ChatPipeline() {}

    private static ChatHandler observer(Consumer<String> observe) {
        return line -> {
            if ("CHAT".equals(line.type()) || "SYSTEM".equals(line.type())) observe.accept(line.clean());
            return false;
        };
    }

    /** Runs the line through every handler, from the first. */
    public static void dispatch(ChatLine line) {
        run(line, 0);
    }

    private static void run(ChatLine line, int from) {
        for (int i = from; i < HANDLERS.size(); i++) if (HANDLERS.get(i).handle(line)) return;
    }
}
