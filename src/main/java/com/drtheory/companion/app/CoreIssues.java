package com.drtheory.companion.app;

import com.drtheory.companion.api.v0.Issue;
import com.drtheory.companion.api.v0.Issue.Severity;
import com.drtheory.companion.app.host.ModuleHost;
import com.drtheory.companion.core.id.Id;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/** The issues the core raises itself (owner: the core): a contribution the guard stopped, a fail-closed one that keeps failing, a full disk. Pure. */
final class CoreIssues {

    static final Id GUARD = Id.of("core", "guard");
    static final Id CLOSED = Id.of("core", "closed");
    static final Id DISK_FULL = Id.of("core", "disk", "full");

    static final Id SAFE = Id.of("core", "safe");
    static final Id SAFE_OFFER = Id.of("core", "safe", "offer");
    static final Id BISECT = Id.of("core", "bisect");

    private CoreIssues() {}

    /** The id of the issue about the guard id {@code guardId} ({@code tick:dps}) under {@code kind}. */
    static Id of(Id kind, String guardId) {
        String part = guardId.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]", "_");
        return new Id(kind.namespace(), kind.path() + "/" + part);
    }

    /** A contribution was switched off after repeated errors: a note (the player is told by a toast of the guard); it is back after a rejoin. */
    static Issue stopped(String guardId) {
        return new Issue(
                of(GUARD, guardId),
                ModuleHost.CORE,
                Severity.INFO,
                "drtcompanion.health.guard.title",
                List.of(GuardNotice.name(guardId)),
                "drtcompanion.health.guard.detail",
                List.of(),
                List.of());
    }

    /**
     * A fail-closed contribution (the item lock) keeps failing and cancels the action: an error with a button that turns the module that
     * registered it off, when {@code owner} knows it. Manual only: nothing turns a protection off by itself.
     */
    static Issue closed(String guardId, @Nullable Id owner, Function<Id, String> name, Runnable turnOff) {
        Id id = of(CLOSED, guardId);
        Issue.Fix[] fix = owner == null || ModuleHost.CORE.equals(owner)
                ? new Issue.Fix[0]
                : new Issue.Fix[] {
                    new Issue.Fix("drtcompanion.health.fix.turn_off", List.of(name.apply(owner)), turnOff)
                };
        return new Issue(
                id,
                ModuleHost.CORE,
                Severity.ERROR,
                "drtcompanion.health.closed.title",
                List.of(GuardNotice.name(guardId)),
                "drtcompanion.health.closed.detail",
                List.of(),
                List.of(fix));
    }

    /** The disk is full: capture is paused until it is resumed. */
    static Issue diskFull(Path file, Runnable resume) {
        return new Issue(
                DISK_FULL,
                ModuleHost.CORE,
                Severity.ERROR,
                "drtcompanion.health.disk_full.title",
                List.of(),
                "drtcompanion.health.disk_full.detail",
                List.of(String.valueOf(file.getFileName())),
                List.of(new Issue.Fix("drtcompanion.health.fix.resume_capture", resume)));
    }

    /** Safe mode is on for this launch: the banner (item protection is off with the rest). {@code leave} clears the one-launch flag. */
    static Issue safeMode(boolean byProperty, Runnable leave) {
        return new Issue(
                SAFE,
                ModuleHost.CORE,
                Severity.WARN,
                "drtcompanion.health.safe.title",
                List.of(),
                byProperty ? "drtcompanion.health.safe.detail_property" : "drtcompanion.health.safe.detail",
                List.of(),
                List.of(new Issue.Fix("drtcompanion.health.fix.leave_safe", leave)));
    }

    /** Two launches in a row ended in a crash with the mod loaded: safe mode is offered, never started by itself. */
    static Issue safeOffer(Runnable restart, Runnable dismiss) {
        return new Issue(
                SAFE_OFFER,
                ModuleHost.CORE,
                Severity.WARN,
                "drtcompanion.health.safe_offer.title",
                List.of(),
                "drtcompanion.health.safe_offer.detail",
                List.of(),
                List.of(
                        new Issue.Fix("drtcompanion.health.fix.restart_safe", restart),
                        new Issue.Fix("drtcompanion.health.fix.dismiss", dismiss)));
    }

    /** A bisect step: the modules in {@code off} are held off; is the problem still there? */
    static Issue bisectAsk(int step, int left, int off, Runnable yes, Runnable no, Runnable stop) {
        return new Issue(
                BISECT,
                ModuleHost.CORE,
                Severity.WARN,
                "drtcompanion.health.bisect.title",
                List.of(String.valueOf(step)),
                "drtcompanion.health.bisect.detail",
                List.of(String.valueOf(off), String.valueOf(left)),
                List.of(
                        new Issue.Fix("drtcompanion.health.fix.bisect_yes", yes),
                        new Issue.Fix("drtcompanion.health.fix.bisect_no", no),
                        new Issue.Fix("drtcompanion.health.fix.bisect_stop", stop)));
    }

    /** The bisect found {@code name}; the fixes turn it off or close the search. */
    static Issue bisectFound(String name, Runnable turnOff, Runnable dismiss) {
        return new Issue(
                BISECT,
                ModuleHost.CORE,
                Severity.WARN,
                "drtcompanion.health.bisect_found.title",
                List.of(name),
                "drtcompanion.health.bisect_found.detail",
                List.of(),
                List.of(
                        new Issue.Fix("drtcompanion.health.fix.turn_off", List.of(name), turnOff),
                        new Issue.Fix("drtcompanion.health.fix.dismiss", dismiss)));
    }
}
