package com.drtheory.companion.core.event;

/**
 * One kind of input: an id and the record class it carries. Made only by {@link Dispatcher#topic}, so there is one
 * instance per id and the dispatcher finds its listeners by identity.
 *
 * @param <T> the input record
 */
public final class Topic<T> {
    private final com.drtheory.companion.core.id.Id id;
    private final Class<T> type;
    private final boolean anyThread;

    Topic(com.drtheory.companion.core.id.Id id, Class<T> type, boolean anyThread) {
        this.id = id;
        this.type = type;
        this.anyThread = anyThread;
    }

    public com.drtheory.companion.core.id.Id id() {
        return id;
    }

    public Class<T> type() {
        return type;
    }

    /** True for an input that is dispatched on a network thread by design; its listeners must be thread-safe. */
    public boolean anyThread() {
        return anyThread;
    }

    @Override
    public String toString() {
        return "Topic[" + id + "]";
    }
}
