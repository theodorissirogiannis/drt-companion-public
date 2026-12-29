package com.drtheory.companion.feature.droprates;

import com.drtheory.companion.core.text.Strip;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.jspecify.annotations.Nullable;

/**
 * The drop-rate run as a tick-driven state machine over plain data: one click in flight at a time, a wait until the page's items
 * change (every item with a new dupe id, or else the whole page unchanged for two ticks), then the {@link Redraw} rule decides
 * whether the redraw is counted. The click interval runs from the click, so a fast server reply makes a short cycle. It knows nothing of
 * Minecraft: the game side hands it a {@link Snapshot} every tick and carries out the {@link Env#click clicks} it asks for.
 */
final class Sampler {

    /** Ticks to wait for a redraw before the click is repeated once, then the run stops. */
    static final int TIMEOUT_TICKS = 40;
    /** Ticks the settled page must stay unchanged. */
    static final int STABLE_TICKS = 2;
    /** Clicks after which a run stops whatever else happens. */
    static final int SAFETY_CLICKS = 50_000;
    /** The shortest click interval. */
    static final int MIN_INTERVAL = 1;

    /** What the sampler needs from the game. */
    interface Env {
        /** Clicks a slot of the open container with a mouse button (0 left, 1 right). */
        void click(int slot, int button);

        /** The time in epoch milliseconds. */
        long now();
    }

    /** Where the results go. */
    interface Sink {
        /** A counted redraw: the rarities and the dupe ids ("" for an item without one) in slot order. */
        void counted(long t, Page page, String method, List<String> rarities, List<String> dupes);

        /** A skipped redraw; {@code page} is the page as last read. */
        void skipped(long t, String reason, @Nullable Page page);

        /** The run is over. */
        void finished(Stats stats, String reason);
    }

    /** A run's settings, read when it starts. */
    record Config(int legendaryCap, int intervalTicks, Reroll.Method method) {
        Config {
            legendaryCap = Math.max(1, legendaryCap);
            intervalTicks = Math.max(MIN_INTERVAL, intervalTicks);
        }
    }

    /** The run's numbers. */
    record Stats(
            String page,
            int tier,
            Map<String, Integer> counts,
            int items,
            int counted,
            int skipped,
            int intermediate,
            int legendaries,
            int clicks,
            String method,
            String lastSkip,
            long first,
            long last,
            List<String> notes) {}

    private enum Phase {
        COOL,
        WAIT
    }

    private enum Kind {
        LEVEL,
        RARITY_OUT,
        RARITY_BACK
    }

    private final Env env;
    private final Sink sink;
    private final Reroll reroll = new Reroll();
    private final Map<String, Integer> counts = new TreeMap<>();
    private final List<String> notes = new ArrayList<>();

    private boolean running;
    private String stopReason = "";
    private Config cfg = new Config(100, 10, Reroll.Method.AUTO);
    private Redraw.Start start = new Redraw.Start("", 1, 0);
    private String pageName = "";
    private Reroll.Method active = Reroll.Method.LEVEL;
    private boolean auto;
    private boolean rarityOutstanding;
    private int items;
    private int counted;
    private int skipped;
    private int intermediate;
    private int legendaries;
    private int clicks;
    private String lastSkip = "";
    private long first;
    private long last;
    private @Nullable Page lastPage;

    private Phase phase = Phase.COOL;
    private Kind kind = Kind.LEVEL;
    private Reroll.Click lastClick = new Reroll.Click(0, 0);
    private int sinceClick;
    private int idle;
    private int waited;
    private boolean changed;
    private boolean retried;
    private int stable;
    private int levelBefore;
    private @Nullable String beforeItems;
    private @Nullable String lastFull;
    private Set<String> beforeDupes = Set.of();
    private Set<String> lastCounted = Set.of();

    Sampler(Env env, Sink sink) {
        this.env = env;
        this.sink = sink;
    }

    boolean running() {
        return running;
    }

    /** Why the last run ended ("" while none has). */
    String stopReason() {
        return stopReason;
    }

    /**
     * Starts a run on the page {@code s} shows. Returns null when it started, else the reason it did not (a line for the panel).
     */
    @Nullable
    String start(@Nullable Snapshot s, Config config) {
        if (running) return "already running";
        Page p = Page.detect(s);
        if (p == null || s == null) return "open a Beta Vendor category page";
        if (!p.random()) return "set Rarity to RANDOM";
        if (!s.cursorEmpty()) return "put the item on the cursor down first";
        int n = Redraw.itemCount(s);
        if (n == 0) return "the page has no items";
        cfg = config;
        start = new Redraw.Start(Strip.strip(s.title()).trim(), p.tier(), n);
        pageName = p.name();
        auto = config.method() == Reroll.Method.AUTO;
        active = config.method() == Reroll.Method.RARITY ? Reroll.Method.RARITY : Reroll.Method.LEVEL;
        counts.clear();
        notes.clear();
        items = counted = skipped = intermediate = legendaries = clicks = 0;
        lastSkip = "";
        first = last = 0;
        lastPage = p;
        lastCounted = Set.of();
        rarityOutstanding = false;
        stopReason = "";
        phase = Phase.COOL;
        sinceClick = config.intervalTicks();
        idle = 0;
        running = true;
        return null;
    }

    /** Ends the run at the player's word. */
    void stop() {
        if (running) finish("stopped");
    }

    /** One client tick; {@code s} is the open container, or null when none is open. */
    void tick(@Nullable Snapshot s) {
        if (!running) return;
        if (s == null) {
            finish("screen closed");
            return;
        }
        if (!Strip.strip(s.title()).trim().equals(start.title())) {
            finish("page changed");
            return;
        }
        Page p = Page.detect(s);
        if (p != null) lastPage = p;
        if (clicks >= SAFETY_CLICKS) {
            finish("safety cap of " + SAFETY_CLICKS + " clicks");
            return;
        }
        sinceClick++;
        if (phase == Phase.COOL) cool(s, p);
        else wait(s, p);
    }

    // ------------------------------------------------------------------ waiting to click

    private void cool(Snapshot s, @Nullable Page p) {
        if (sinceClick < cfg.intervalTicks()) return;
        if (p == null || !s.cursorEmpty()) {
            if (++idle > TIMEOUT_TICKS) finish("page not readable");
            return;
        }
        idle = 0;
        Reroll.Click c;
        if (active == Reroll.Method.LEVEL) {
            if (!p.random()) {
                finish(Redraw.NOT_RANDOM);
                return;
            }
            kind = Kind.LEVEL;
            c = reroll.levelClick(p.level(), start.tier());
        } else if (p.random()) {
            kind = Kind.RARITY_OUT;
            c = reroll.rarityOut();
        } else if (rarityOutstanding) {
            kind = Kind.RARITY_BACK;
            c = reroll.rarityBack();
        } else {
            finish(Redraw.NOT_RANDOM);
            return;
        }
        beforeItems = s.itemsSignature();
        beforeDupes = new HashSet<>(s.dupes());
        lastFull = null;
        changed = false;
        retried = false;
        stable = 0;
        waited = 0;
        levelBefore = p.level();
        click(c);
        phase = Phase.WAIT;
    }

    private void click(Reroll.Click c) {
        lastClick = c;
        clicks++;
        sinceClick = 0;
        env.click(c.slot(), c.button());
    }

    // ------------------------------------------------------------------ waiting for the redraw

    private void wait(Snapshot s, @Nullable Page p) {
        waited++;
        if (!changed && !s.itemsSignature().equals(beforeItems)) changed = true;
        if (changed && p != null && s.cursorEmpty() && complete(s, p)) {
            settled(s, p);
            return;
        }
        if (changed) {
            String full = s.fullSignature();
            if (p != null && s.cursorEmpty() && full.equals(lastFull)) stable++;
            else stable = 0;
            lastFull = full;
            if (stable >= STABLE_TICKS && p != null) {
                settled(s, p);
                return;
            }
        }
        if (waited >= TIMEOUT_TICKS) timedOut(p);
    }

    /** Whether the redraw is whole already: every item is new by its dupe id and the page reads as the click expects. */
    private boolean complete(Snapshot s, Page p) {
        if (!Redraw.allNew(s, beforeDupes)) return false;
        if (kind == Kind.RARITY_OUT) return !p.random();
        return Redraw.check(start, s).counted();
    }

    private void timedOut(@Nullable Page p) {
        if (kind == Kind.LEVEL && auto && !changed && p != null && p.level() != levelBefore) {
            // the level moved and the items did not: this page does not make them again on a level change
            String note = reroll.levelLanded(p.level());
            if (note != null) notes.add(note);
            notes.add("level clicks do not redraw the items: using the Rarity clicks");
            active = Reroll.Method.RARITY;
            auto = false;
            toCool();
            return;
        }
        if (!retried) {
            retried = true;
            waited = 0;
            click(lastClick);
            return;
        }
        finish(changed ? "redraw did not settle" : "no redraw");
    }

    private void toCool() {
        phase = Phase.COOL;
        idle = 0;
    }

    private void settled(Snapshot s, Page p) {
        long now = env.now();
        if (kind == Kind.LEVEL) {
            String note = reroll.levelLanded(p.level());
            if (note != null) notes.add(note);
        } else if (kind == Kind.RARITY_OUT) {
            String note = reroll.rarityLanded(p.rarity());
            if (note != null) notes.add(note);
            rarityOutstanding = !p.random();
            intermediate++;
            toCool();
            return;
        } else {
            rarityOutstanding = !p.random();
        }
        Redraw.Result r = Redraw.check(start, s);
        if (!r.counted()) {
            skipped++;
            lastSkip = r.skip();
            sink.skipped(now, r.skip(), p);
            if (Redraw.PAGE_CHANGED.equals(r.skip()) || Redraw.NOT_RANDOM.equals(r.skip())) {
                finish(r.skip());
                return;
            }
            toCool();
            return;
        }
        for (String id : r.dupes()) {
            if (!id.isEmpty() && lastCounted.contains(id)) {
                skipped++;
                lastSkip = Redraw.REPEATED;
                sink.skipped(now, Redraw.REPEATED, p);
                toCool();
                return;
            }
        }
        lastCounted = new HashSet<>(r.dupes());
        counted++;
        items += r.rarities().size();
        for (String id : r.rarities()) {
            counts.merge(id, 1, Integer::sum);
            if (id.equals("LEGENDARY")) legendaries++;
        }
        if (first == 0) first = now;
        last = now;
        sink.counted(now, p, active.id(), r.rarities(), r.dupes());
        if (legendaries >= cfg.legendaryCap()) {
            finish("legendary cap reached");
            return;
        }
        toCool();
    }

    private void finish(String reason) {
        running = false;
        stopReason = reason;
        sink.finished(stats(), reason);
    }

    /** The run's numbers so far (or of the last run). */
    Stats stats() {
        return new Stats(
                pageName,
                start.tier(),
                Map.copyOf(counts),
                items,
                counted,
                skipped,
                intermediate,
                legendaries,
                clicks,
                active.id(),
                lastSkip,
                first,
                last,
                List.copyOf(notes));
    }

    /** The page as last read (null before the first run). */
    @Nullable
    Page lastPage() {
        return lastPage;
    }

    /** The legendary cap of the run. */
    int cap() {
        return cfg.legendaryCap();
    }
}
