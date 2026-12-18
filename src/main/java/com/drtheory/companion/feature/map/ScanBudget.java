package com.drtheory.companion.feature.map;

/**
 * Keeps the map's scanning to an average time per tick. One tick may overrun (a chunk is scanned whole: all layers, ore, chests),
 * but the overrun is a debt: the following ticks skip scanning until it is paid, so the average stays at the budget however
 * long a single chunk takes. Pure (no Minecraft types).
 */
public final class ScanBudget {

    private long budgetNanos;
    private long debt;

    public ScanBudget(long budgetNanos) {
        this.budgetNanos = budgetNanos;
    }

    public void setBudget(long budgetNanos) {
        this.budgetNanos = budgetNanos;
    }

    public long budget() {
        return budgetNanos;
    }

    public long debt() {
        return debt;
    }

    /**
     * Called at the start of a tick: whether scanning may run now. A tick in debt pays one budget of it and does not run;
     * the debt of one very long chunk is capped at {@value #MAX_DEBT_TICKS} budgets so a capture never stalls for seconds.
     */
    public boolean mayRun() {
        if (debt >= budgetNanos) {
            debt -= budgetNanos;
            return false;
        }
        return true;
    }

    public static final int MAX_DEBT_TICKS = 10;

    /** Called after a tick that ran: what it used beyond the budget becomes debt (what it left unused pays old debt). */
    public void spent(long usedNanos) {
        debt = Math.max(0, Math.min(budgetNanos * MAX_DEBT_TICKS, debt + usedNanos - budgetNanos));
    }

    /** The time a part of the tick may use when {@code usedNanos} of it are gone, never below a third of the budget (progress). */
    public long remaining(long usedNanos) {
        return Math.max(budgetNanos / 3, budgetNanos - usedNanos);
    }
}
