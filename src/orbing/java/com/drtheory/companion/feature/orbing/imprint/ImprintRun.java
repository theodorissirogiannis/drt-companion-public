package com.drtheory.companion.feature.orbing.imprint;

import java.util.function.LongSupplier;
import org.jspecify.annotations.Nullable;

/**
 * The auto-imprint run as a pure state machine (no Minecraft): each Imprint click makes DR imprint a random bonus line
 * and send a new dialog, so the run clicks, waits for a dialog with a higher sequence number, then looks at the
 * imprinted line. {@link #step} says what to do now; the caller performs a {@link Act#CLICK} and reports it with
 * {@link #clicked}.
 */
final class ImprintRun {

    /** What the caller does now. */
    enum Act {
        NONE,
        CLICK
    }

    /** The Enchanter dialog as the run sees it ({@code refusal} null when protection allows the click). */
    record Look(
            boolean open,
            boolean hasButton,
            long seq,
            String item,
            @Nullable String imprinted,
            long cost,
            @Nullable String refusal) {}

    /** DR's answer must come within this. */
    static final long ANSWER_MS = 5000;

    /** The least wait after DR's answer before the next click. */
    static final long PACE_MS = 250;

    private final LongSupplier jitter;
    private boolean running;
    private boolean waiting;
    private String target = "";
    private String item = "";
    private long cap;
    private long spent;
    private long lastCost;
    private int clicks;
    private long sentSeq;
    private long clickedAt;
    private long nextAt;
    private String status = "";

    ImprintRun(LongSupplier jitter) {
        this.jitter = jitter;
    }

    boolean running() {
        return running;
    }

    String status() {
        return status;
    }

    int clicks() {
        return clicks;
    }

    long spent() {
        return spent;
    }

    String target() {
        return target;
    }

    /** Starts a run for {@code target} on {@code item}; {@code cap} 0 = no gem cap. */
    void start(String target, String item, long cap, long now, @Nullable String imprinted) {
        this.target = target;
        this.item = item;
        this.cap = Math.max(0, cap);
        spent = 0;
        clicks = 0;
        waiting = false;
        nextAt = now;
        lastCost = 0;
        running = true;
        status = "";
        if (target.equals(imprinted)) stop("Already imprinted");
    }

    void stop(String why) {
        running = false;
        waiting = false;
        status = why;
    }

    /** What to do now, given what the dialog shows. */
    Act step(long now, Look look) {
        if (!running) return Act.NONE;
        if (!look.open()) {
            stop("Enchanter closed");
            return Act.NONE;
        }
        if (waiting) return answer(now, look);
        if (!item.equals(look.item())) {
            stop("Another item");
            return Act.NONE;
        }
        if (now < nextAt) return Act.NONE;
        if (!look.hasButton()) {
            stop("No Imprint button");
            return Act.NONE;
        }
        if (look.refusal() != null) {
            stop(look.refusal());
            return Act.NONE;
        }
        long cost = look.cost() > 0 ? look.cost() : lastCost;
        if (cap > 0 && cost <= 0) {
            stop("Price unknown");
            return Act.NONE;
        }
        if (cap > 0 && spent + cost > cap) {
            stop("Gem cap reached");
            return Act.NONE;
        }
        lastCost = cost;
        return Act.CLICK;
    }

    private Act answer(long now, Look look) {
        if (look.seq() <= sentSeq) {
            if (now - clickedAt > ANSWER_MS) stop("No answer from DR");
            return Act.NONE;
        }
        waiting = false;
        if (!item.equals(look.item())) {
            stop("Another item");
        } else if (target.equals(look.imprinted())) {
            stop("Imprinted " + target);
        } else {
            nextAt = now + PACE_MS + jitter.getAsLong();
        }
        return Act.NONE;
    }

    /** The caller sent the click while the dialog with sequence {@code seq} was shown. */
    void clicked(long now, long seq) {
        waiting = true;
        sentSeq = seq;
        clickedAt = now;
        clicks++;
        spent += lastCost;
    }
}
