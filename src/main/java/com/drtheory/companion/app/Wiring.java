package com.drtheory.companion.app;

import com.drtheory.companion.app.menu.MenuShell;
import com.drtheory.companion.core.domain.world.WorldCatalog;
import com.drtheory.companion.hud.chat.ChatFeed;
import com.drtheory.companion.hud.chat.ChatFrame;
import com.drtheory.companion.platform.GameHooks;
import com.drtheory.companion.platform.debug.DebugStreams;
import com.drtheory.companion.platform.session.Session;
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
            new Step("session-host", SessionHost::install),
            new Step("world-data-dir", () -> WorldCatalog.dataDir(Session::baseDir)),
            new Step("menu-shell", MenuShell::install),
            new Step("chat-tooltip", () -> GameHooks.chatTooltip(ChatFeed::tooltip)),
            new Step("chat-frame", () -> GameHooks.chatFrame(ChatFrame.INSTANCE)),
            new Step("debug-channels", DebugStreams::install));

    private static boolean done;

    private Wiring() {}

    /** Runs {@link #STEPS} once; calling it again does nothing (the hooks keep lists, a second run would double them). */
    public static synchronized void installPure() {
        if (done) return;
        done = true;
        for (Step s : STEPS) s.install().run();
    }
}
