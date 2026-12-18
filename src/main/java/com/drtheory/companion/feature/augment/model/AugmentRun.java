package com.drtheory.companion.feature.augment.model;

import com.drtheory.companion.feature.augment.StatNames;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The Augment run (pure): the click / answer / settle cycle of a run of augments, what it spent, the stop reasons and the
 * panel's log. The screen reads the item through a {@link Probe} and does the clicking; this decides when.
 */
public final class AugmentRun {

    public static final String PROTECTED = "§cProtected — unprotect it first";

    private static final Pattern SPENT = Pattern.compile("^-([\\d,]+) ?G$");
    private static final int LOG_MAX = 6;

    /** Where the cycle is: nothing sent, a click sent and DR's answer pending, or the answer in and the item settling. */
    public enum State {
        IDLE,
        CLICKED,
        SETTLING
    }

    /** What the screen has to do after a step. */
    public enum Step {
        NONE,
        /** A roll finished: log it. */
        ROLLED,
        /** Click the anvil now. */
        CLICK
    }

    /** What a run reads from the smith (evaluated only when the run needs it). */
    public interface Probe {
        /** The smith has no item. */
        boolean empty();

        /** The item is protected, or the item lock is on. */
        boolean refused();

        /** The status line for {@link #refused}. */
        default String refusalText() {
            return PROTECTED;
        }

        /** The first rule set the item satisfies, or -1. */
        int metSet();

        /** The item's current augments as a string (changes when a roll lands). */
        String augmentsKey();

        /** The item's name. */
        String itemName();

        /** The gem limit in force, 0 = none. */
        long limit();

        /** What one augment costs, from the settings (used before DR's first "-NG"). */
        long configRollCost();
    }

    /** What a finished run of at least one roll reports to the Augments tab's log. */
    public record Summary(
            String item,
            Map<String, Integer> targets,
            List<String> must,
            int rolls,
            long spent,
            String why,
            String sets) {}

    private final AugmentRules rules;
    private final Consumer<Summary> sink;
    private final Deque<String> log = new ArrayDeque<>();
    private State state = State.IDLE;
    private boolean running;
    private boolean onceMode;
    private long clickAt = -100000L, settleAt, nextAt;
    private String beforeRoll = "";
    private String stopReason = "";
    private long spent, lastCost, rollCost;
    private int rolls, runStartRolls, lastMetSet = -1;
    private String targetItemName = "";

    /** {@code sink} gets the summary of every run that rolled at least once, when it stops. */
    public AugmentRun(AugmentRules rules, Consumer<Summary> sink) {
        this.rules = rules;
        this.sink = sink;
    }

    public State state() {
        return state;
    }

    public boolean running() {
        return running;
    }

    /** Why the last run (or start) stopped; empty when nothing did. */
    public String stopReason() {
        return stopReason;
    }

    /** Gems spent since the last Start. */
    public long spent() {
        return spent;
    }

    /** What the rolls since the last log line cost: the panel's cost for the next log entry. */
    public long rollCost() {
        return rollCost;
    }

    public int rolls() {
        return rolls;
    }

    /** Rolls of the current run. */
    public int runRolls() {
        return rolls - runStartRolls;
    }

    public boolean onceMode() {
        return onceMode;
    }

    /** The log, newest first. */
    public Deque<String> log() {
        return log;
    }

    /** Adds a log line, keeping the newest {@value #LOG_MAX}. */
    public void addLog(String line) {
        log.addFirst(line);
        while (log.size() > LOG_MAX) log.removeLast();
    }

    /** Empties the log unless a run is going. */
    public void clearLogIfIdle() {
        if (!running) log.clear();
    }

    /** Takes the cost of the rolls since the last log line and starts counting again. */
    public long takeRollCost() {
        long c = rollCost;
        rollCost = 0;
        return c;
    }

    /** A log line: "#28 ELEMENTAL RESISTANCE | DEX", each attribute in the colour of the rarity it rolled. */
    public static String logLine(int roll, Map<String, Integer> rolled) {
        StringBuilder b = new StringBuilder("§7#" + roll + " ");
        if (rolled.isEmpty()) return b.append("§7no augment").toString();
        boolean first = true;
        for (Map.Entry<String, Integer> e : rolled.entrySet()) {
            if (!first) b.append(" §7| ");
            first = false;
            b.append(AugmentRarity.code(AugmentRarity.clamp(e.getValue()))).append(StatNames.label(e.getKey()));
        }
        return b.toString();
    }

    /** The line for the roll that just landed, with {@code rolled} the item's augments. */
    public String rollLine(Map<String, Integer> rolled) {
        return logLine(rolls, rolled);
    }

    /** Starts a run if the smith holds an unprotected item with targets that are not met yet; sets the reason if not. */
    public void start(Probe p) {
        if (p.empty()) {
            stopReason = "Put an item in the smith";
            return;
        }
        if (p.refused()) {
            stopReason = p.refusalText();
            return;
        }
        if (!rules.anyTargets()) {
            stopReason = "Pick at least one target";
            return;
        }
        if (p.metSet() >= 0) {
            stopReason = "§aTargets already met";
            return;
        }
        running = true;
        runStartRolls = rolls;
        targetItemName = p.itemName();
        stopReason = "";
        state = State.IDLE;
        nextAt = 0;
    }

    /** The panel's Start / Stop button: stops a run, else restarts the counts and starts. */
    public void toggle(Probe p) {
        if (running) stop("Stopped");
        else {
            spent = 0;
            rolls = 0;
            start(p);
        }
    }

    /**
     * The "Augment x1" button: true when the screen should click the anvil once (it then turns {@link #onceMode} on);
     * false when a run is going, a click is pending or the item is missing or protected.
     */
    public boolean once(Probe p) {
        if (running || state != State.IDLE) return false;
        if (p.empty()) stopReason = "Put an item in the smith";
        else if (p.refused()) stopReason = p.refusalText();
        else return true;
        return false;
    }

    public void onceMode(boolean on) {
        onceMode = on;
    }

    /** Stops the run (a summary goes to the sink when it rolled) and keeps {@code why} as the panel's status. */
    public void stop(String why) {
        if (running && runRolls() > 0)
            sink.accept(new Summary(
                    targetItemName,
                    rules.allTargets(),
                    rules.effectiveMust(),
                    runRolls(),
                    spent,
                    why + (why.startsWith("§aTargets") && lastMetSet >= 0 ? " (Set " + (lastMetSet + 1) + ")" : ""),
                    rules.describe()));
        running = false;
        state = State.IDLE;
        stopReason = why;
    }

    /** The anvil is about to be clicked: remembers the item's augments to tell when the roll landed. */
    public void beforeClick(String augmentsKey) {
        beforeRoll = augmentsKey;
    }

    /** The anvil was clicked at {@code now}: waits for DR's answer. */
    public void clicked(long now) {
        state = State.CLICKED;
        clickAt = now;
    }

    /** One tick of a running loop (the smith is open and has an item slot); says what to do. */
    public Step step(long now, Probe p) {
        switch (state) {
            case CLICKED:
                if (now - clickAt > 5000L) stop("No answer from DR");
                return Step.NONE;
            case SETTLING:
                if (!p.augmentsKey().equals(beforeRoll) || now - settleAt > 2000L) {
                    state = State.IDLE;
                    nextAt = now + 250 + (long) (Math.random() * 100); // ~300 ms between rolls (user)
                    return Step.ROLLED;
                }
                return Step.NONE;
            default:
                if (now < nextAt) return Step.NONE;
                if (p.empty()) {
                    stop("No item in the smith");
                    return Step.NONE;
                }
                if (p.refused()) {
                    stop(p.refusalText());
                    return Step.NONE;
                } // protected after the run started
                if ((lastMetSet = p.metSet()) >= 0) {
                    stop("§aTargets reached");
                    return Step.NONE;
                }
                if (p.limit() > 0 && spent + (lastCost > 0 ? lastCost : p.configRollCost()) > p.limit()) {
                    stop("Gem limit reached");
                    return Step.NONE;
                }
                return Step.CLICK;
        }
    }

    /** One tick of a single "Augment x1" (no run): finishes its settling; ROLLED when the roll landed. */
    public Step stepOnce(long now, boolean smithOpen, Probe p) {
        if (!onceMode || running) return Step.NONE;
        if (!smithOpen) {
            onceMode = false;
            state = State.IDLE;
            return Step.NONE;
        }
        if (state == State.CLICKED && now - clickAt > 5000L) {
            onceMode = false;
            state = State.IDLE;
            stopReason = "No answer from DR";
        }
        if (state == State.SETTLING && (!p.augmentsKey().equals(beforeRoll) || now - settleAt > 2000L)) {
            state = State.IDLE;
            onceMode = false;
            return Step.ROLLED;
        }
        return Step.NONE;
    }

    /** A chat line (clean): "-150G", "Transaction successful.", or a refusal. */
    public void onChat(String clean, long now) {
        String s = clean.trim();
        Matcher m = SPENT.matcher(s);
        if (m.matches() && now - clickAt < 4000L) {
            long n = Long.parseLong(m.group(1).replace(",", ""));
            spent += n;
            lastCost = n;
            rollCost += n;
            return;
        }
        if (state == State.CLICKED && s.equals("Transaction successful.")) {
            state = State.SETTLING;
            settleAt = now;
            rolls++;
            return;
        }
        String l = s.toLowerCase(Locale.ROOT);
        if (state == State.CLICKED
                && (l.contains("not enough")
                        || l.contains("cannot afford")
                        || l.contains("insufficient")
                        || l.contains("don't have enough")
                        || l.contains("do not have enough"))) stop("Out of gems");
        else if (state == State.CLICKED && (l.contains("only accepts") || l.contains("cancelled"))) stop(s);
    }
}
