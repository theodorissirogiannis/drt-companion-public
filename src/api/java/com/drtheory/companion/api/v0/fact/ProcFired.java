package com.drtheory.companion.api.v0.fact;

import com.drtheory.companion.core.id.Id;

/**
 * A step of an Item Find proc: {@link Step#EXPECT} when the proc line arrives (a title is due), {@link Step#DROP} when its
 * drop announcement arrives ({@code colour} is the drop's RGB). {@code t} is the epoch ms of the step; {@code colour} is 0 on
 * {@code EXPECT}.
 */
public record ProcFired(Step step, long t, int colour) implements Fact {
    public static final Id ID = Id.of("capture", "proc_fired");
    public static final int VERSION = 1;

    /** Which step of the proc. */
    public enum Step {
        EXPECT,
        DROP
    }

    @Override
    public Id id() {
        return ID;
    }

    @Override
    public int version() {
        return VERSION;
    }
}
