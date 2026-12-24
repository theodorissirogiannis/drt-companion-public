package com.drtheory.companion.app;

import com.drtheory.companion.api.v0.Issue;
import com.drtheory.companion.api.v0.fact.NoticePosted;
import com.drtheory.companion.api.v0.fact.NoticePosted.Tone;
import com.drtheory.companion.app.host.Health;
import com.drtheory.companion.app.host.ModuleHost;
import com.drtheory.companion.app.host.ModuleNames;
import com.drtheory.companion.core.config.ModuleSwitches;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.core.io.Guard;
import com.drtheory.companion.core.io.Lang;
import com.drtheory.companion.core.io.PlayerNotices;
import com.drtheory.companion.core.io.PlayerNotices.Level;
import com.drtheory.companion.platform.input.Inputs;
import net.minecraft.client.Minecraft;

/** The player notices: their toast, and what {@link Guard} says through them (a contribution stopped, the item lock keeps failing). */
final class GuardNotice {

    private GuardNotice() {}

    /**
     * Hooks the toast into {@link PlayerNotices}, the health toast (a new warning or error issue, once) and the guard's two notices
     * into the issues (once, at startup). A contribution that was stopped keeps its own toast; a fail-closed one raises its issue
     * and repeats a reminder at most once a minute while it keeps cancelling actions.
     */
    static void install(ModuleHost host) {
        Health health = host.health();
        PlayerNotices.sink((level, text) -> post(text, tone(level)));
        PlayerNotices notices = PlayerNotices.shared();
        Guard.onTrip(id -> {
            notices.show("guard:" + id, Level.WARN, "DRT: " + name(id) + " stopped after an error");
            health.raise(CoreIssues.stopped(id));
        });
        Guard.onClosedTrip(id -> {
            Id owner = host.contributions().inputs().ownerOf(name(id));
            Id issue = CoreIssues.of(CoreIssues.CLOSED, id);
            health.raise(CoreIssues.closed(id, owner, ModuleNames::of, () -> {
                ModuleSwitches.set(owner.toString(), false);
                host.switchesChanged();
                health.clear(issue);
            }));
            // Every cancelled action keeps a reminder (at most once a minute), so a click is never refused silently.
            notices.show(
                    "guard-closed:" + id,
                    Level.WARN,
                    "DRT: " + name(id) + " hit an error and cancels the action. See Settings > Diagnostics",
                    Guard.WINDOW_MS);
        });
    }

    /** Before the host starts: a crashed module's issue is announced too. */
    static void announce(Health health) {
        health.toasts(GuardNotice::toast);
    }

    /** A new warning or error issue, as a toast on the game thread (never chat). */
    private static void toast(Issue issue) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) return;
        String text = Lang.get(issue.titleKey(), issue.titleArgs().toArray());
        mc.execute(() -> post(text, issue.severity() == Issue.Severity.ERROR ? Tone.ERROR : Tone.WARN));
    }

    /** The disconnect forgot the guard's counts: its issues go with them. */
    static void forget(Health health) {
        health.clearUnder(CoreIssues.GUARD);
        health.clearUnder(CoreIssues.CLOSED);
    }

    static Tone tone(Level level) {
        return switch (level) {
            case ERROR -> Tone.ERROR;
            case WARN -> Tone.WARN;
            case INFO -> Tone.INFO;
        };
    }

    /** Posts a notice for the notifications module (a toast; nothing when that module is off or absent). */
    static void post(String text, Tone tone) {
        Inputs.dispatcher().publish(new NoticePosted(text, tone));
    }

    /** The part of {@code tick:dps} / {@code hud:dps} / {@code hook:dps} after the colon. */
    static String name(String id) {
        return id.substring(id.indexOf(':') + 1);
    }
}
