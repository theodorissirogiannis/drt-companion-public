package com.drtheory.companion.app;

import com.drtheory.companion.hud.chat.ChatFeed;
import com.drtheory.companion.platform.debug.DebugStore;
import com.drtheory.companion.platform.item.KeyCensus;
import com.drtheory.companion.platform.session.RunRecorder;
import com.drtheory.companion.platform.session.Session;
import com.drtheory.companion.platform.session.SessionHooks;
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
        return RunRecorder.id();
    }

    @Override
    public void sessionStarted() {
        SessionHooks.started(); // what the modules start on a joined world
        RunRecorder.resumePending();
    }

    @Override
    public void flushFeatures() {
        SessionHooks.flush(); // the modules' records (the map's region log, ponds and spawn areas)
        DebugStore.flush();
        RunRecorder.saveCurrent();
        KeyCensus.saveIfDirty(Session.keyCensusFile());
    }

    @Override
    public void count(String category, String key, long n) {
        RunRecorder.count(category, key, n);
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
