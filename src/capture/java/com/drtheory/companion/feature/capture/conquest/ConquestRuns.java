package com.drtheory.companion.feature.capture.conquest;

import com.drtheory.companion.core.domain.DrWorlds;
import com.drtheory.companion.core.domain.worldevent.Conquest;
import com.drtheory.companion.feature.capture.RunTracker;
import com.drtheory.companion.feature.capture.conquest.api.ConquestRunState;
import com.drtheory.companion.platform.session.PlayerState;
import net.minecraft.client.Minecraft;

/**
 * Feeds {@link ConquestRunState} every client tick: entering a conquest's world starts a run named after the conquest, and the run ends when the
 * conquest ends (DR prints "has ended" and the final board; {@link Conquest#finished()}) or the player has been out of its world for good.
 */
public final class ConquestRuns {

    /** After the final board arrived: lets the lines DR prints with it go through before the run is written. */
    static final long SETTLE_MS = 1_000L;

    /** Without a final board: how long after "has ended" the run ends with the last board seen. */
    static final long FINAL_WAIT_MS = 4_000L;

    private ConquestRuns() {}

    /** Called by {@link RunTracker#tick}. */
    public static void tick(ConquestRunState state) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.level == null) return;
        long now = System.currentTimeMillis();
        Conquest live = Conquest.live();
        if (state.linked() && !state.runId().equals(RunTracker.id())) state.ended(null); // its run ended some other way
        if (state.linked()) {
            Conquest.Finished f = live.finished();
            if (f != null && f.seq() > state.linkedSeq() && state.isMine(f.name())) {
                long wait = f.finalBoard() ? SETTLE_MS : FINAL_WAIT_MS;
                if (now - f.endedAt() >= wait) RunTracker.conquestFinished(f);
                return;
            }
        }
        boolean inDim =
                DrWorlds.isConquestDimension(mc.level.dimension().identifier().toString());
        Conquest.State st = inDim && !state.linked() ? live.state(now) : null;
        String name = st == null ? null : st.name();
        switch (state.poll(inDim, name != null && !name.isBlank(), now)) {
            case START ->
                RunTracker.conquestEntered(name == null || name.isBlank() ? ConquestRunState.UNKNOWN_NAME : name);
            case END -> RunTracker.conquestLeft();
            case NONE -> {}
        }
    }

    /** The player's own guild tag, for the board's "mine". */
    public static String myGuild() {
        return PlayerState.guild();
    }
}
