package com.drtheory.companion.app;

import com.drtheory.companion.feature.debug.DebugLogger;
import com.drtheory.companion.feature.hud.ChatFeed;
import com.drtheory.companion.feature.map.obs.PondObserver;
import com.drtheory.companion.feature.map.obs.RegionLog;
import com.drtheory.companion.feature.map.obs.SpawnObserver;
import com.drtheory.companion.feature.run.RunTracker;
import com.drtheory.companion.platform.item.KeyCensus;
import com.drtheory.companion.platform.session.Session;
import net.minecraft.world.item.ItemStack;

/** What the session needs from the features: the active run, the DRT chat section, resuming a pending run. */
public final class SessionHost implements Session.Host {

    private static final SessionHost INSTANCE = new SessionHost();

    /** Hands the session its host (startup and the replay tests). */
    public static void install() {
        Session.host(INSTANCE);
    }

    @Override
    public String runId() {
        return RunTracker.id();
    }

    @Override
    public void sessionStarted() {
        NewerConfigNotice.show();
        MapPackNotice.show();
        RunTracker.resumePending();
    }

    @Override
    public void flushFeatures() {
        RegionLog.flush();
        PondObserver.flush();
        SpawnObserver.flush();
        DebugLogger.flush();
        RunTracker.saveCurrent();
        KeyCensus.saveIfDirty(Session.keyCensusFile());
    }

    @Override
    public void count(String category, String key, long n) {
        RunTracker.count(category, key, n);
    }

    @Override
    public boolean drtChatEnabled() {
        return ChatFeed.enabled(ChatFeed.Channel.DRT);
    }

    @Override
    public void drtChat(String msg, ItemStack hover, String dropKey) {
        ChatFeed.add(ChatFeed.Channel.DRT, msg, hover, dropKey);
    }

    private SessionHost() {}
}
