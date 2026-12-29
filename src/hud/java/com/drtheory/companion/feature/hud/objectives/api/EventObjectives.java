package com.drtheory.companion.feature.hud.objectives.api;

import com.drtheory.companion.core.domain.worldevent.Conquest;
import com.drtheory.companion.core.domain.worldevent.EventText;
import com.drtheory.companion.platform.hudtext.parse.DrPanels;

/**
 * The hot zone and the conquest as entries of the objectives HUD. DR's own objectives panel carries the hot zone ("Hot Zone", "23m 10s",
 * "Frozen North") but no conquest; when the tab header / chat reported one, {@link ObjectiveBars} builds the entry from here. Pure.
 */
public final class EventObjectives {

    /** An entry "label, time left, place": a timer row counting down from {@code seconds} (as of {@code now}) and the place. */
    public static DrPanels.Objective timed(String label, long seconds, String place, long now) {
        DrPanels.Objective o = new DrPanels.Objective();
        o.title = label;
        o.rows.add(new Object[] {"timer", EventText.format(seconds), seconds, now});
        if (place != null && !place.isBlank()) o.rows.add(new Object[] {"text", place});
        return o;
    }

    /** A "Conquest" entry that is only its timer: one row with the time left and, on the same line, the conquest's name (fitted to the room left). */
    public static DrPanels.Objective conquestTimer(String name, long seconds, long now) {
        DrPanels.Objective o = new DrPanels.Objective();
        o.title = "Conquest";
        o.rows.add(new Object[] {"timer", "", seconds, now, name == null || name.isBlank() ? "Time left" : name});
        return o;
    }

    /**
     * The Conquest bar for the world (outside) state, or null when no conquest is on and the next one's time is unknown. Rows, in order: the running conquest's name with its time
     * left, or "Name begins in" with the time to the start, or just "Name is on" when it runs but its end was never read; then "Next conquest in"
     * when the chat told the time of the next one ({@code nextAt}, ms, 0 = unknown). Pure.
     */
    public static DrPanels.Objective conquestBar(Conquest.State s, long nextAt, long now) {
        if (s == null && nextAt <= now) return null;
        DrPanels.Objective o = new DrPanels.Objective();
        o.title = "Conquest";
        if (s == null) { // DR tells the next time only when none is on: the bar is just that countdown
            o.rows.add(new Object[] {"timer", "", (nextAt - now + 999L) / 1000L, now, "Next conquest in"});
            return o;
        }
        String name = s.name() == null || s.name().isBlank() ? "Conquest" : s.name();
        if (s.upcoming())
            o.rows.add(new Object[] {
                "timer", "", Math.max(0, (s.startsAt() - now + 999L) / 1000L), now, name + " begins in"
            });
        else if (s.endsAt() > 0 && !s.estimated())
            o.rows.add(new Object[] {"timer", "", Math.max(0, (s.endsAt() - now + 999L) / 1000L), now, name});
        else o.rows.add(new Object[] {"text", name + " is on"});
        if (nextAt > now)
            o.rows.add(new Object[] {"timer", "", (nextAt - now + 999L) / 1000L, now, "Next conquest in"});
        return o;
    }

    private EventObjectives() {}
}
