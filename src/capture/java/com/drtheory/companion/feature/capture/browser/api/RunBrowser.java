package com.drtheory.companion.feature.capture.browser.api;

import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.feature.capture.browser.RunBrowserScreen;

/** The run browser as the rest of capture sees it: its registration and the id of its screen. */
public final class RunBrowser {

    /** The id of the run browser screen. */
    public static final Id ID = RunBrowserScreen.ID;

    private RunBrowser() {}

    /** Registers the screen's contribution. */
    public static void register(ModuleContext ctx) {
        RunBrowserScreen.register(ctx);
    }
}
