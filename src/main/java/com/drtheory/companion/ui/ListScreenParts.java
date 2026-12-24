package com.drtheory.companion.ui;

import com.drtheory.companion.api.v0.ui.UiNode;
import com.drtheory.companion.core.io.Lang;
import com.drtheory.companion.core.wipe.StatsScope;
import com.drtheory.companion.core.wipe.WipeJobs;
import java.util.List;
import java.util.function.LongSupplier;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * The parts the list screens built as nodes share: the "Current wipe / All wipes" scope button, an archived wipe's group row,
 * the busy line while an archive or restore runs, the two-click confirmation and the watch on the wipe jobs. They build
 * nodes and hold small state; they never draw.
 */
public final class ListScreenParts {

    /** The key of the scope button. */
    public static final String SCOPE_KEY = "scope";

    /** The key of the busy row. */
    public static final String BUSY_KEY = "busy";

    /** How long a first click on a delete or reset button stays armed, in milliseconds. */
    public static final long ARM_MS = 4000L;

    private ListScreenParts() {}

    private static UiNode line(String text, com.drtheory.companion.api.v0.ColourToken token) {
        Component c = Component.literal(text);
        return new UiNode.Line(() -> c, Component::empty, token, null);
    }

    /** The scope button of the statistics: "Stats: Current wipe" or "Stats: All wipes". */
    public static UiNode.Button scopeButton() {
        return new UiNode.Button(
                SCOPE_KEY, Component.literal(Lang.get("drtcompanion.listScreen.stats") + StatsScope.label()));
    }

    /** A list row of an archived wipe's group: a folded or opened marker, its name and what it holds. */
    public static UiNode.ListView.Row groupRow(String key, String title, String sub, boolean open) {
        return new UiNode.ListView.Row(
                key,
                new UiNode.Grid(
                        1, List.of(line((open ? "▾ " : "▸ ") + title, CoreTokens.VALUE), line(sub, CoreTokens.MUTED))));
    }

    /** The busy row ("Archiving or restoring a wipe...") while a wipe job runs, else null. */
    public static UiNode.ListView.@Nullable Row busyRow() {
        if (!WipeJobs.busy()) return null;
        return new UiNode.ListView.Row(
                BUSY_KEY, line(Lang.get("drtcompanion.listScreen.archivingOrRestoringA"), CoreTokens.ACCENT));
    }

    /** Tells a screen the wipe jobs changed the data since it last looked. */
    public static final class WipeWatch {
        private int seen = WipeJobs.generation();

        /** True once after {@link WipeJobs#generation()} changed: the lists must be loaded again. */
        public boolean changed() {
            int now = WipeJobs.generation();
            if (now == seen) return false;
            seen = now;
            return true;
        }
    }

    /** The two-click confirmation: the first click arms {@code what} for four seconds, the second within that time confirms. */
    public static final class TwoClick {
        private final LongSupplier clock;
        private @Nullable String armed;
        private long armedAt;

        public TwoClick(LongSupplier clock) {
            this.clock = clock;
        }

        /** Whether {@code what} is armed and its four seconds have not run out. */
        public boolean armedFor(String what) {
            return armed != null && armed.equals(what) && clock.getAsLong() - armedAt < ARM_MS;
        }

        /** True when {@code what} was armed (the action goes ahead); else arms it and returns false. */
        public boolean confirm(String what) {
            if (armedFor(what)) {
                armed = null;
                return true;
            }
            armed = what;
            armedAt = clock.getAsLong();
            return false;
        }

        /** Disarms. */
        public void clear() {
            armed = null;
        }
    }
}
