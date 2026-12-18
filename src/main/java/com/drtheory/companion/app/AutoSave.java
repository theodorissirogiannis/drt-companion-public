package com.drtheory.companion.app;

import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.platform.session.Session;

/** Flushes all writers, rewrites nbt_keys.json and mirrors the live run at least every autosaveSeconds. */
public final class AutoSave {

    private static int tick = 0;

    public static void tick() {
        int period = Math.max(20, Settings.AUTOSAVE_SECONDS.get() * 20);
        if ((++tick % period) == 0) Session.flushAll();
    }

    private AutoSave() {}
}
