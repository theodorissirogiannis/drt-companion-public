package com.drtheory.companion.app;

import com.drtheory.companion.api.v0.Issue;
import com.drtheory.companion.app.host.Health;
import com.drtheory.companion.app.host.ModuleHost;
import com.drtheory.companion.core.config.CompanionConfig;
import com.drtheory.companion.core.id.Id;

/**
 * The settings file was written by a newer DRT Companion, so it is read-only for the session ({@code AtomicFiles.freeze}): a
 * warning issue in Settings, Diagnostics (announced once as a toast) for as long as the file read last is one.
 */
final class NewerConfigNotice {

    static final Id ID = Id.of("core", "config", "newer");

    /** Startup: the issue follows the config file. */
    static void install(Health health) {
        health.condition(ModuleHost.CORE, ID, CompanionConfig::newerFile, NewerConfigNotice::issue);
    }

    static Issue issue() {
        return Issue.of(
                ID,
                ModuleHost.CORE,
                Issue.Severity.WARN,
                "drtcompanion.health.config_newer.title",
                "drtcompanion.health.config_newer.detail");
    }

    private NewerConfigNotice() {}
}
