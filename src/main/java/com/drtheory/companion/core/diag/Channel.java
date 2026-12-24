package com.drtheory.companion.core.diag;

import com.drtheory.companion.core.id.Id;
import java.util.function.BooleanSupplier;

/**
 * One capture channel: a stream of diagnostic rows that a feature produces and the Debug module writes to a file. The
 * producer asks {@link #on()} before it builds a row and hands the row to {@link #write}; it never names the Debug module.
 * The gate (the module and stream switches, a world is loaded) and the sink are installed by the Debug module; until
 * then the channel is off and a write is dropped.
 */
public final class Channel {

    private final Id id;
    private final String file;
    private volatile BooleanSupplier enabled = () -> false;
    private volatile BooleanSupplier live = () -> false;

    Channel(Id id, String file) {
        this.id = id;
        this.file = file;
    }

    public Id id() {
        return id;
    }

    /** The file of the session folder the channel's rows go to (several channels may share one). */
    public String file() {
        return file;
    }

    /** Installs the switches ({@code enabled}) and the "a world is loaded" check ({@code live}). */
    public void gate(BooleanSupplier enabled, BooleanSupplier live) {
        this.enabled = enabled;
        this.live = live;
    }

    /** The channel's switches are on (the world is not looked at). */
    public boolean enabled() {
        return enabled.getAsBoolean();
    }

    /** The channel writes: its switches are on and a world is loaded. */
    public boolean on() {
        return enabled.getAsBoolean() && live.getAsBoolean();
    }

    /** Hands the row to the installed sink; nothing happens when the channel is off or no sink is installed. */
    public void write(ChannelRow row) {
        if (!on()) return;
        Channels.sink().accept(row);
    }

    @Override
    public String toString() {
        return id.toString();
    }
}
