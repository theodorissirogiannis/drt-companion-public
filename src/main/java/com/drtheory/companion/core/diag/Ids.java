package com.drtheory.companion.core.diag;

import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.jspecify.annotations.Nullable;

/**
 * The ids that tie an event to its launch, session and run, and the short op ids. None is derived from the account, the
 * machine or the address.
 */
public final class Ids {

    private final String launch;
    private volatile @Nullable String session;
    private volatile @Nullable String run;

    /** A launch id from {@link UUID#randomUUID()}. */
    public Ids() {
        this(UUID.randomUUID().toString());
    }

    /** A fixed launch id (a test). */
    public Ids(String launch) {
        this.launch = launch;
    }

    /** The id of this game start; it names the file in {@code core/diag/}. */
    public String launch() {
        return launch;
    }

    /** The current world join, or null outside a world. */
    public @Nullable String session() {
        return session;
    }

    /** A world was joined ({@code null} on leaving). */
    public void session(@Nullable String id) {
        this.session = id;
    }

    /** The active farming run, or null. */
    public @Nullable String run() {
        return run;
    }

    /** A run started ({@code null} when it ended). */
    public void run(@Nullable String id) {
        this.run = id;
    }

    /** A new op id: four hex characters. */
    public String newOp() {
        return String.format("%04x", ThreadLocalRandom.current().nextInt(0x10000));
    }
}
