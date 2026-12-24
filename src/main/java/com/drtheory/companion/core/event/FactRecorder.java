package com.drtheory.companion.core.event;

import com.drtheory.companion.core.id.Id;
import java.util.ArrayList;
import java.util.List;

/** Test and dev subscriber: records the facts a {@link Dispatcher} delivers, in delivery order. */
public final class FactRecorder {
    private final List<Object> facts = new ArrayList<>();
    private final List<ListenerHandle> handles = new ArrayList<>();

    /** Records every fact of {@code type} (exact class) that {@code dispatcher} delivers. */
    public <F> FactRecorder record(Dispatcher dispatcher, Class<F> type) {
        handles.add(dispatcher.subscribe(type, Id.of("event", "recorder"), "recorder", facts::add));
        return this;
    }

    /** The facts recorded so far, oldest first. */
    public List<Object> facts() {
        return List.copyOf(facts);
    }

    /** Stops recording. */
    public void close() {
        handles.forEach(ListenerHandle::remove);
        handles.clear();
    }
}
