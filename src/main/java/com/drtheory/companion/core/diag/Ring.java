package com.drtheory.companion.core.diag;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReferenceArray;
import org.jspecify.annotations.Nullable;

/**
 * A fixed-size ring of immutable items: a writer claims a slot with one atomic increment and stores; the oldest item is
 * overwritten. A reader copies a snapshot and tolerates a slot being replaced while it reads.
 */
public final class Ring<T> {

    private final AtomicReferenceArray<T> slots;
    private final int mask;
    private final AtomicLong seq = new AtomicLong();

    /** {@code capacity} is rounded up to a power of two. */
    public Ring(int capacity) {
        int size = Integer.highestOneBit(Math.max(2, capacity) - 1) << 1;
        this.slots = new AtomicReferenceArray<>(size);
        this.mask = size - 1;
    }

    /** Stores one item, overwriting the oldest when full. Never blocks. */
    public void add(T item) {
        slots.set((int) (seq.getAndIncrement() & mask), item);
    }

    /** How many items were ever added. */
    public long added() {
        return seq.get();
    }

    /** The slot count. */
    public int capacity() {
        return mask + 1;
    }

    /** The kept items, oldest first. */
    public List<T> snapshot() {
        long end = seq.get();
        long start = Math.max(0, end - capacity());
        List<T> out = new ArrayList<>((int) (end - start));
        for (long i = start; i < end; i++) {
            @Nullable T item = slots.get((int) (i & mask));
            if (item != null) out.add(item);
        }
        return out;
    }
}
