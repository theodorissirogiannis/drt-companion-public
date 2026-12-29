package com.drtheory.companion.feature.orbing.planner;

import com.drtheory.companion.core.config.ModInfo;
import com.drtheory.companion.core.config.OrbSettings;
import com.drtheory.companion.core.config.StateSlot;
import com.drtheory.companion.core.domain.ItemTypes;
import com.drtheory.companion.core.domain.StatNames;
import com.drtheory.companion.core.domain.orbing.BonusRules;
import com.drtheory.companion.core.domain.orbing.PlanAction;
import com.drtheory.companion.core.domain.orbing.PlanEndStep;
import com.drtheory.companion.core.domain.orbing.PlanGoal;
import com.drtheory.companion.core.domain.orbing.PlanModel;
import com.drtheory.companion.core.domain.orbing.PlanPrices;
import com.drtheory.companion.core.domain.orbing.PlanSim;
import com.drtheory.companion.core.domain.orbing.PlanSolver;
import com.drtheory.companion.core.domain.orbing.PlanSteps;
import com.drtheory.companion.core.io.Workers;
import com.drtheory.companion.core.text.Strip;
import com.drtheory.companion.feature.orbing.HelperStore;
import com.drtheory.companion.feature.orbing.OrbLog;
import com.drtheory.companion.feature.orbing.OrbRun;
import com.drtheory.companion.feature.orbing.OrbSample;
import com.drtheory.companion.feature.orbing.OrbToolsHook;
import com.drtheory.companion.feature.orbing.OrbingState;
import com.drtheory.companion.feature.orbing.OrbingStateImpl;
import com.drtheory.companion.feature.orbing.PlanItemReader;
import com.drtheory.companion.platform.item.ItemRefusals;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.SplittableRandom;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.minecraft.client.Minecraft;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

/**
 * The planner panel's state and its run (Minecraft glue; the decisions are in {@link PlanDecision}, the goal rules in
 * {@link PlannerSetup}). The model, the plan and the estimates are computed on one background thread; the run reuses the
 * module's click, wait and return machinery ({@link OrbingState}) and pauses (not running, "armed") while it waits for an
 * orb or the imprint, resuming by itself when the inventory is open and the wait is over.
 */
final class PlannerSession {
    private static final OrbingState ORBING = OrbingStateImpl.INSTANCE;

    private static final Logger LOGGER = ModInfo.LOGGER;
    private static final int ESTIMATE_RUNS = 2000, HELD_RUNS = 1000, SEARCH_RUNS = 300, CHANCE_RUNS = 1000;

    // ------------------------------------------------------------------ setup (what the panel edits)

    private static boolean on;
    private static List<String> wanted = List.of();
    private static String goalKind = "", message = "", priceText = "", priceFor = "";
    private static boolean imprintOn = true;
    /** Off: the run ends once the wanted lines are hit at family level, without removing the imprint or applying affixes. */
    private static boolean affixesOn = true;

    private static PlannerSetup.Mode mode = PlannerSetup.Mode.CHEAPEST;

    /** The run's end when the affix step is off and the item still needs it. */
    static final String SKIPPED = "Goal reached (affix step skipped)";

    /** What the panel says while the plan is still being computed, and while the cursor holds something. */
    static final String WAITING = "Planning, one moment", CURSOR_FULL = "Empty the cursor first";

    private static final StateSlot SLOT = HelperStore.slot("helper.planner");

    /** Takes the remembered setup from the state file when it holds something this session has not read or written. */
    private static void load() {
        JsonElement e = SLOT.changed();
        if (e == null || engaged) return;
        on = false;
        imprintOn = true;
        affixesOn = true;
        mode = PlannerSetup.Mode.CHEAPEST;
        goalKind = "";
        wanted = List.of();
        if (!e.isJsonObject()) return;
        JsonObject o = e.getAsJsonObject();
        try {
            if (o.has("on")) on = o.get("on").getAsBoolean();
            if (o.has("imprint")) imprintOn = o.get("imprint").getAsBoolean();
            if (o.has("affixes")) affixesOn = o.get("affixes").getAsBoolean();
            if (o.has("mode")) mode = PlannerSetup.Mode.valueOf(o.get("mode").getAsString());
            if (o.has("kind")) goalKind = o.get("kind").getAsString();
            wanted = List.copyOf(HelperStore.strings(o.get("wanted")));
        } catch (RuntimeException bad) {
            // members are read in order: the first unreadable one and those after it keep their defaults
        }
    }

    private static void save() {
        JsonObject o = new JsonObject();
        o.addProperty("on", on);
        o.addProperty("imprint", imprintOn);
        o.addProperty("affixes", affixesOn);
        o.addProperty("mode", mode.name());
        o.addProperty("kind", goalKind);
        o.add("wanted", HelperStore.array(wanted));
        SLOT.write(o);
    }

    /** Reset: no wanted lines, the default mode, the imprint and the affix step on; the page stays open. */
    static void resetSetup() {
        if (engaged) return;
        load();
        wanted = List.of();
        goalKind = "";
        imprintOn = true;
        affixesOn = true;
        mode = PlannerSetup.Mode.CHEAPEST;
        message = "";
        save();
    }

    static boolean active() {
        load();
        return on;
    }

    static void setActive(boolean v) {
        load();
        on = v;
        message = "";
        save();
    }

    static List<String> wanted() {
        load();
        return wanted;
    }

    static boolean imprintOn() {
        load();
        return imprintOn;
    }

    static boolean affixesOn() {
        load();
        return affixesOn;
    }

    static PlannerSetup.Mode mode() {
        load();
        return mode;
    }

    static String message() {
        return message;
    }

    static String priceText() {
        return priceText;
    }

    /** The gems typed in the price field for the item's tier and rarity (kept in the orbing state). */
    static void setPriceText(String text, PlanItemReader.Gear g) {
        priceText = text.length() > 9 ? text.substring(0, 9) : text;
        if (g != null) PlannerState.setImprintPrice(g.tier(), g.rarity(), PlannerSetup.parsePrice(priceText));
    }

    private static PlanItemReader.Gear lastGear;
    private static ItemStack gearFor;
    private static long gearAt;

    /** The item's gear facts, re-read at most every 500 ms per stack object. */
    static PlanItemReader.Gear gearCached(ItemStack st) {
        long now = System.currentTimeMillis();
        if (st != gearFor || now - gearAt > 500) {
            lastGear = PlanItemReader.read(st);
            gearFor = st;
            gearAt = now;
        }
        return lastGear;
    }

    static PlanItemReader.Gear gear(InventoryMenu m) {
        int slot = ORBING.findMarked(m);
        return slot < 0 ? null : PlanItemReader.read(m.getSlot(slot).getItem());
    }

    /** The price field changed. */
    static void onPriceTyped(String t) {
        setPriceText(t.replaceAll("[^0-9]", ""), lastGear);
    }

    /** Keeps the goal and the price field in step with the marked item (a new kind clears the wanted lines). */
    static void sync(PlanItemReader.Gear g) {
        if (g == null) return;
        load();
        if (!g.kind().equals(goalKind)) {
            goalKind = g.kind();
            wanted = List.of();
            message = "";
            save();
        }
        double p = PlannerState.imprintPrice(g.tier(), g.rarity());
        String f = g.tier() + "|" + g.rarity() + "|" + p;
        if (!f.equals(priceFor)) { // a new tier or rarity, or a price captured from the Enchanter
            priceFor = f;
            priceText = Double.isNaN(p) ? "" : String.valueOf((long) p);
        }
    }

    static void toggleWanted(PlanItemReader.Gear g, String type) {
        if (g == null || engaged()) return;
        PlannerSetup.Toggle t = PlannerSetup.toggle(BonusRules.get(), g.kind(), g.rarity(), wanted, type);
        load();
        wanted = t.wanted();
        message = t.message();
        save();
    }

    static void toggleImprint() {
        load();
        if (!engaged()) {
            imprintOn = !imprintOn;
            save();
        }
    }

    /** Also while a run is engaged: a run paused for the end step then ends at its next check. */
    static void toggleAffixes() {
        load();
        affixesOn = !affixesOn;
        save();
    }

    static void setMode(int i) {
        load();
        if (!engaged()) {
            mode = PlannerSetup.Mode.values()[i];
            save();
        }
    }

    /** The price of an imprint click for the item; NaN until given. */
    static double imprintPrice(PlanItemReader.Gear g) {
        double typed = PlannerSetup.parsePrice(priceText);
        if (typed > 0) return typed;
        double saved = g == null ? Double.NaN : PlannerState.imprintPrice(g.tier(), g.rarity());
        return saved > 0 ? saved : Double.NaN;
    }

    // ------------------------------------------------------------------ background planning

    /** What the structure of the plan depends on. */
    record Setup(String kind, String rarity, int tier, List<String> wanted, boolean imprint, double price) {}

    /** The setup plus the item and the held orbs the estimate starts from. */
    record Key(Setup setup, List<String> lines, String imprinted, List<Integer> held) {}

    /** The end step of an item whose wanted lines are all hit: the expected affix uses. */
    record End(double[] uses) {}

    /** A finished plan; {@code chance} and its estimate stay null until the (slower) search is done. */
    record Plan(
            Key key,
            String problem,
            PlanModel model,
            double[] gems,
            PlanSolver.Policy cheap,
            PlanSim.Estimate cheapEst,
            PlanSim.Estimate cheapHeld,
            PlanSim.Choice chance,
            End end,
            PlanSteps.Steps steps,
            PlanSteps.Steps chanceSteps,
            boolean complete) {}

    private static final ExecutorService POOL =
            Workers.register("drt-planner", "orbing", Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "drt-planner");
                t.setDaemon(true);
                return t;
            }));

    private static volatile Plan plan;
    private static volatile Key computing;
    private static volatile int generation;

    static Plan plan() {
        return plan;
    }

    static boolean planning() {
        return computing != null;
    }

    static Key keyOf(PlanItemReader.Gear g, int[] held) {
        double price = imprintPrice(g);
        boolean imp = PlannerSetup.imprintInPlan(imprintOn, price);
        List<Integer> h = new ArrayList<>();
        for (int x : held) h.add(x);
        return new Key(
                new Setup(g.kind(), g.rarity(), g.tier(), wanted, imp, imp ? price : Double.NaN),
                g.lines(),
                g.imprinted(),
                h);
    }

    /** Starts computing the plan for {@code key} unless it is the one shown or already being computed; never while running. */
    static void ensure(Key key) {
        if (engaged() || wanted.isEmpty()) return;
        Plan p = plan;
        if ((p != null && p.key().equals(key)) || key.equals(computing)) return;
        computing = key;
        int gen = ++generation;
        BonusRules rules = BonusRules.get();
        var weights = PlannerState.weights(rules, key.setup().kind());
        PlanPrices base =
                PlannerState.prices(rules, key.setup().tier(), key.setup().rarity());
        POOL.execute(() -> {
            try {
                compute(gen, key, rules, weights, base);
            } catch (RuntimeException e) {
                LOGGER.warn("[orbing] planner failed", e);
                publish(
                        gen,
                        key,
                        new Plan(
                                key,
                                "Planning failed: " + e.getMessage(),
                                null,
                                null,
                                null,
                                null,
                                null,
                                null,
                                null,
                                PlanSteps.Steps.NONE,
                                PlanSteps.Steps.NONE,
                                true));
            }
        });
    }

    private static void publish(int gen, Key key, Plan p) {
        if (gen != generation) return;
        plan = p;
        if (p.complete() && key.equals(computing)) computing = null;
    }

    private static Plan lastCore;

    private static void compute(
            int gen, Key key, BonusRules rules, java.util.Map<String, Double> weights, PlanPrices base) {
        Setup s = key.setup();
        PlanGoal goal = new PlanGoal(s.kind(), s.rarity(), s.tier(), s.wanted(), java.util.Set.of(), s.imprint());
        String problem = PlanModel.problem(rules, goal);
        if (problem != null) {
            publish(
                    gen,
                    key,
                    new Plan(
                            key,
                            problem,
                            null,
                            null,
                            null,
                            null,
                            null,
                            null,
                            null,
                            PlanSteps.Steps.NONE,
                            PlanSteps.Steps.NONE,
                            true));
            return;
        }
        PlanPrices prices = new PlanPrices(
                base.alteration(),
                base.augmentation(),
                base.nullification(),
                s.imprint() ? s.price() : Double.NaN,
                base.affix(),
                base.greaterNull());
        double[] gems = prices.costs();
        PlanModel model;
        PlanSolver.Policy cheap;
        Plan core = lastCore;
        if (core != null && core.key().setup().equals(s) && core.model() != null) {
            model = core.model();
            cheap = core.cheap();
        } else {
            model = PlanModel.build(rules, goal, weights, PlanModel.DEFAULT_SAMPLES, PlanModel.SEED);
            cheap = PlanSolver.solve(model, gems);
            lastCore = new Plan(
                    key,
                    null,
                    model,
                    gems,
                    cheap,
                    null,
                    null,
                    null,
                    null,
                    PlanSteps.Steps.NONE,
                    PlanSteps.Steps.NONE,
                    true);
        }
        PlanModel.Item start = model.item(key.lines(), key.imprinted());
        int[] held = key.held().stream().mapToInt(Integer::intValue).toArray();
        if (model.done(start)) {
            publish(
                    gen,
                    key,
                    new Plan(
                            key,
                            null,
                            model,
                            gems,
                            cheap,
                            null,
                            null,
                            null,
                            endOf(model, start),
                            PlanSteps.Steps.NONE,
                            PlanSteps.Steps.NONE,
                            true));
            return;
        }
        PlanSteps.Steps steps = PlanSteps.of(cheap, start);
        PlanSim.Estimate est = PlanSim.run(cheap, gems, start, null, false, ESTIMATE_RUNS, PlanSim.SEED);
        PlanSim.Estimate withHeld = PlanSim.run(cheap, gems, start, held, false, HELD_RUNS, PlanSim.SEED);
        publish(
                gen,
                key,
                new Plan(key, null, model, gems, cheap, est, withHeld, null, null, steps, PlanSteps.Steps.NONE, false));
        PlanSim.Choice chance = PlanSim.bestChance(model, gems, start, held, SEARCH_RUNS, CHANCE_RUNS, PlanSim.SEED);
        PlanSteps.Steps chanceSteps = chance == null ? PlanSteps.Steps.NONE : PlanSteps.of(chance.policy(), start);
        publish(
                gen,
                key,
                new Plan(key, null, model, gems, cheap, est, withHeld, chance, null, steps, chanceSteps, true));
    }

    private static End endOf(PlanModel model, PlanModel.Item start) {
        return new End(PlanEndStep.uses(model, start));
    }

    // ------------------------------------------------------------------ the run

    /** What the run waits for while paused. */
    private enum Wait {
        NONE,
        IMPRINT,
        ORB,
        /** The end step needs the imprint removed (free at the Enchanter). */
        UNIMPRINT,
        /** The end step needs an affix that is not in the inventory. */
        AFFIX
    }

    private static boolean engaged, pausing;
    /** An Alteration sample run (the maintainer tool, see {@link OrbSample}): no plan, no goal, no history row. */
    private static boolean sampling;

    private static List<OrbToolsHook.Entry> sampleBefore = List.of();
    private static Wait waiting = Wait.NONE;
    private static Plan runPlan;
    private static boolean chanceRun;
    private static int used, runLimit, pickups, tier;
    private static final int[] COUNT = new int[PlanAction.values().length];
    private static double spent;
    private static String kind = "", beforeSig = "", imprintBefore, next = "", endText = "";
    private static PlanAction lastAction;
    private static String lastAffix, stepKey = "";
    private static PlanDecision.Step stepVal;
    private static boolean lastHadImprint;
    private static long clickAt, checkAt;

    /** A run is going or paused (the goal is locked). */
    static boolean engaged() {
        return engaged;
    }

    /** What the paused run waits for at the Enchanter: "imprint", "remove" (the end step's imprint) or null. */
    static @Nullable String enchanterWait() {
        if (!engaged || runPlan == null) return null;
        return waiting == Wait.IMPRINT ? "imprint" : waiting == Wait.UNIMPRINT ? "remove" : null;
    }

    /** The line the plan imprints next on {@code g} (the paused run's, else the shown plan's for this item); null for none. */
    static @Nullable String planImprintLine(PlanItemReader.Gear g) {
        Plan p = engaged ? runPlan : plan;
        if (p == null || p.problem() != null || !p.key().lines().equals(g.lines())) return null;
        PlanSolver.Policy pol = engaged ? policy() : p.cheap();
        return pol == null ? null : PlanDecision.imprintTarget(pol, p.model().item(g.lines(), g.imprinted()));
    }

    static boolean armed() {
        return engaged && waiting != Wait.NONE;
    }

    private static Plan nextFor;
    private static PlannerSetup.Mode nextMode;
    private static String nextIdle = "";

    /** The "Next:" line: the run's, or for a plan on screen the best action on the item as it is now (cached per plan). */
    static String nextText(Plan p, int[] held) {
        if (engaged) return next;
        if (p == null || p.model() == null || p.problem() != null) return "";
        if (p != nextFor || nextMode != mode) {
            nextFor = p;
            nextMode = mode;
            PlanSolver.Policy pol =
                    chanceMode() && p.chance() != null ? p.chance().policy() : p.cheap();
            PlanModel.Item it = p.model().item(p.key().lines(), p.key().imprinted());
            nextIdle = PlanDecision.decide(
                            pol,
                            it,
                            held,
                            p.key().setup().tier(),
                            chanceMode(),
                            new SplittableRandom(
                                    PlanDecision.seed(p.key().lines(), p.key().imprinted())))
                    .text();
        }
        return nextIdle;
    }

    static int used() {
        return used;
    }

    /** The cursor relative to the planner's orbs (see {@link OrbRun.Cursor}). */
    static OrbRun.Cursor cursor(InventoryMenu m) {
        ItemStack c = m.getCarried();
        if (c.isEmpty()) return OrbRun.Cursor.EMPTY;
        boolean ours = PlanItemReader.actionOf(c, tier) != null || PlanItemReader.endAffixOf(c, tier) != null;
        return ours ? OrbRun.Cursor.ORB : OrbRun.Cursor.OTHER;
    }

    /** The end-step affixes of the item's tier in the inventory and on the cursor, by {@code dr:affix_type}. */
    private static java.util.Map<String, Integer> heldAffixes(InventoryMenu m) {
        java.util.Map<String, Integer> out = PlanItemReader.affixes(m, tier);
        String c = PlanItemReader.endAffixOf(m.getCarried(), tier);
        if (c != null) out.merge(c, m.getCarried().getCount(), Integer::sum);
        return out;
    }

    private static PlanDecision.EndStep endDecision(InventoryMenu m, PlanItemReader.Gear g) {
        PlanGoal goal = runPlan.model().goal();
        return PlanDecision.endStep(
                BonusRules.get(), goal.wanted(), goal.exact(), g.lines(), g.imprinted(), heldAffixes(m), tier);
    }

    /** The decision for an item that is not done yet, made once per item state and stock (see {@link PlanDecision#seed}). */
    private static PlanDecision.Step stepFor(
            PlanItemReader.Gear g, PlanModel.Item item, int[] held, PlanAction onCursor) {
        StringBuilder k = new StringBuilder(sig(g))
                .append('|')
                .append(chanceRun)
                .append('|')
                .append(onCursor);
        for (int h : held) k.append(h > 0 ? '1' : '0');
        String key = k.toString();
        if (stepVal == null || !key.equals(stepKey)) {
            SplittableRandom rng = new SplittableRandom(PlanDecision.seed(g.lines(), g.imprinted()));
            stepVal = PlanDecision.decide(policy(), item, held, tier, chanceRun, rng, onCursor);
            stepKey = key;
        }
        return stepVal;
    }

    private static int[] heldWithCursor(InventoryMenu m) {
        int[] h = PlanItemReader.held(m, tier);
        ItemStack c = m.getCarried();
        PlanAction a = PlanItemReader.actionOf(c, tier);
        if (a != null) h[a.ordinal()] += c.getCount();
        return h;
    }

    private static String sig(PlanItemReader.Gear g) {
        return String.join(",", g.lines()) + "|" + g.imprinted();
    }

    /** Start button: begins a planner run on the marked item with the plan on screen. */
    static void start(InventoryMenu m, int slot) {
        PlanItemReader.Gear g = PlanItemReader.read(m.getSlot(slot).getItem());
        Plan p = plan;
        if (g == null) {
            ORBING.setStopReason("§cThat item is not planner gear");
            return;
        }
        if (wanted.isEmpty()) {
            ORBING.setStopReason("Pick at least one wanted modifier");
            return;
        }
        if (p == null || p.problem() != null || p.model() == null || planning()) {
            ORBING.setStopReason(p != null && p.problem() != null ? p.problem() : WAITING);
            return;
        }
        if (!p.key().equals(keyOf(g, PlanItemReader.held(m, g.tier())))) {
            ORBING.setStopReason(WAITING);
            return;
        }
        boolean atFamily = p.model().done(p.model().item(g.lines(), g.imprinted()));
        if (!atFamily && chanceMode() && p.chance() == null) {
            ORBING.setStopReason(WAITING);
            return;
        }
        if (!m.getCarried().isEmpty()) {
            ORBING.setStopReason(CURSOR_FULL);
            return;
        }
        if (ItemRefusals.refuses(m.getSlot(slot).getItem())) {
            ORBING.setStopReason(ItemRefusals.reason());
            return;
        }
        engaged = true;
        waiting = Wait.NONE;
        runPlan = p;
        chanceRun = chanceMode();
        tier = g.tier();
        kind = g.kind();
        used = 0;
        spent = 0;
        Arrays.fill(COUNT, 0);
        pickups = 0;
        lastAction = null;
        lastAffix = null;
        stepKey = "";
        stepVal = null;
        runLimit = OrbSettings.noCap() ? 0 : ORBING.shownLimit();
        next = "";
        endText = "";
        ORBING.log().clear();
        ORBING.clearRunLines();
        ORBING.beginRun(runLimit);
    }

    /** True while an Alteration sample run owns the session. */
    static boolean sampling() {
        return sampling;
    }

    /**
     * Starts the Alteration sample ({@link OrbSample}): {@code count} Alterations on the marked item, nothing else. It rides on the
     * planner's click, wait and return machinery with no plan: {@link #tick} acts with an Alteration whatever the item shows.
     */
    static void startSample(InventoryMenu m, int slot, int count) {
        ItemStack st = m.getSlot(slot).getItem();
        PlanItemReader.Gear g = PlanItemReader.read(st);
        if (g == null) {
            ORBING.setStopReason("§cThat item is not planner gear");
            return;
        }
        if (g.imprinted() != null) {
            ORBING.setStopReason("§cThe item has an imprint");
            return;
        }
        if (!m.getCarried().isEmpty()) {
            ORBING.setStopReason(CURSOR_FULL);
            return;
        }
        if (ItemRefusals.refuses(st)) {
            ORBING.setStopReason(ItemRefusals.reason());
            return;
        }
        engaged = true;
        sampling = true;
        waiting = Wait.NONE;
        runPlan = null;
        tier = g.tier();
        kind = g.kind();
        used = 0;
        pickups = 0;
        lastAction = null;
        lastAffix = null;
        runLimit = count;
        sampleBefore = List.of();
        ORBING.log().clear();
        ORBING.clearRunLines();
        ORBING.beginRun(count);
    }

    private static boolean chanceMode() {
        return mode == PlannerSetup.Mode.CHANCE;
    }

    /** Stop pressed while paused: ends the planner session (and writes its history row). */
    static void cancelWait() {
        if (armed()) writeRow("Stopped");
        disengage();
    }

    private static void disengage() {
        engaged = false;
        sampling = false;
        waiting = Wait.NONE;
        pausing = false;
        runPlan = null;
    }

    /** The module stopped the run ({@code why}); a pause keeps the session, anything else writes the row. */
    static void onStopped(String why) {
        if (pausing) {
            pausing = false;
            return;
        }
        writeRow(why);
        disengage();
    }

    /** The screen closed: a run that was going ends; a paused one stays armed. */
    static void onClosed(boolean wasRunning) {
        if (engaged && wasRunning) {
            writeRow("Inventory closed");
            disengage();
        }
    }

    /** Unmark or a switch of tab ends the paused session too. */
    static void reset() {
        if (engaged && waiting != Wait.NONE) {
            writeRow("Stopped");
            disengage();
        }
    }

    private static void pause(String text, Wait w, String imprint) {
        pausing = true;
        waiting = w;
        imprintBefore = imprint;
        next = text;
        LOGGER.info("[orbing] planner paused: {}", text);
        ORBING.logLine("§e" + text);
        ORBING.finishRun(text);
    }

    private static void writeRow(String why) {
        if (runPlan == null) return;
        OrbLog.Run r = new OrbLog.Run();
        r.t = System.currentTimeMillis();
        r.item = ORBING.markedName();
        r.planner = true;
        StringBuilder w = new StringBuilder("Planner: ");
        List<String> ws = runPlan.key().setup().wanted();
        for (int i = 0; i < ws.size(); i++) w.append(i > 0 ? " + " : "").append(StatNames.label("dr:" + ws.get(i)));
        if (runPlan.key().setup().imprint()) w.append(" (imprint)");
        r.sets = w.toString();
        r.used = used;
        applyEstimate(r, runPlan, chanceRun);
        boolean ok = why.startsWith("§aGoal");
        r.result = ok ? "Targets reached (planner)" : why;
        r.metSet = ok ? 1 : 0;
        r.rolls = ORBING.runLines();
        r.snbt = ORBING.markedSnbt();
        if (used > 0 || ok) OrbLog.run(r);
        LOGGER.info("[orbing] planner run over: {} ({} orbs, {} gems)", Strip.strip(why), used, Math.round(spent));
    }

    /**
     * Fills the plan mode, {@code chance} and {@code expected} of a history row from the plan that ran: CHEAPEST logs the
     * cheap policy's estimate and its success share with the orbs held; CHANCE logs the chance search's estimate (falling
     * back to the cheap one while the search is not done) and its share with the orbs held. {@code expected} is the mean
     * Alteration + Augmentation + Nullification orbs of a run; -1 without an estimate.
     */
    static void applyEstimate(OrbLog.Run r, Plan p, boolean chanceRun) {
        boolean chance = chanceRun && p.chance() != null;
        r.plan = chance ? PlannerSetup.Mode.CHANCE.name() : PlannerSetup.Mode.CHEAPEST.name();
        PlanSim.Estimate e = chance ? p.chance().estimate() : p.cheapEst();
        PlanSim.Estimate held = chance ? p.chance().estimate() : p.cheapHeld() != null ? p.cheapHeld() : e;
        if (e == null) {
            r.expected = -1;
            return;
        }
        r.chance = held.success();
        r.expected =
                e.count(PlanAction.ALTERATION) + e.count(PlanAction.AUGMENTATION) + e.count(PlanAction.NULLIFICATION);
    }

    /** Every client tick while the screen is open and the run is paused: resumes it once the wait is over. */
    static void tickArmed(Minecraft mc, InventoryMenu m, long now) {
        if (now < checkAt) return;
        checkAt = now + 500;
        int slot = ORBING.findMarked(m);
        if (slot < 0) return;
        PlanItemReader.Gear g = PlanItemReader.read(m.getSlot(slot).getItem());
        if (g == null) return;
        PlanModel model = runPlan.model();
        PlanModel.Item item = model.item(g.lines(), g.imprinted());
        PlanSolver.Policy pol = policy();
        if (model.done(item)) {
            PlanDecision.EndStep e = endDecision(m, g);
            next = e.text();
            // With the affix step off the run resumes only to end itself (see endTick).
            if (affixesOn && e.kind() != PlanDecision.EndKind.APPLY && e.kind() != PlanDecision.EndKind.DONE) return;
        } else if (waiting == Wait.IMPRINT) {
            boolean imprinted = g.imprinted() != null && !Objects.equals(g.imprinted(), imprintBefore);
            if (!imprinted) {
                next = "Imprint at the Enchanter: aim for "
                        + (PlanDecision.imprintTarget(pol, item) == null
                                ? "any line"
                                : StatNames.label("dr:" + PlanDecision.imprintTarget(pol, item)));
                return;
            }
        } else {
            stepKey = "";
            PlanDecision.Step s = stepFor(g, item, heldWithCursor(m), PlanItemReader.actionOf(m.getCarried(), tier));
            next = s.text();
            if (s.kind() == PlanDecision.Kind.SHORT || s.kind() == PlanDecision.Kind.IMPRINT) return;
        }
        waiting = Wait.NONE;
        stepKey = "";
        ORBING.logLine("§aResuming");
        ORBING.beginRun(runLimit);
    }

    private static PlanSolver.Policy policy() {
        return chanceRun && runPlan.chance() != null ? runPlan.chance().policy() : runPlan.cheap();
    }

    /** One step of a running planner run (the module calls it from its tick). */
    static void tick(Minecraft mc, InventoryMenu m, long now) {
        if (ORBING.returning()) return; // the orb stack is going back
        int slot = ORBING.findMarked(m);
        if (ORBING.inFlight()) {
            PlanItemReader.Gear g =
                    slot >= 0 ? PlanItemReader.read(m.getSlot(slot).getItem()) : null;
            boolean changed = g != null && !sig(g).equals(beforeSig);
            boolean back = cursor(m) != OrbRun.Cursor.OTHER;
            // An affix always changes a line: an unchanged item means DR refused it, so it is never counted as used.
            boolean done = lastAffix != null ? changed && back : PlanDecision.settled(changed, back, now - clickAt);
            if (g != null && done && sampling) sampleSettle(m.getSlot(slot).getItem(), g, now);
            else if (g != null && done) settle(g, now);
            else if (now - clickAt > 5000L) {
                ORBING.endFlight(now);
                ORBING.finishRun(
                        lastAffix != null ? "No answer from DR (the affix may not apply)" : "No answer from DR");
            }
            return;
        }
        if (now < ORBING.nextAt()) return;
        if (slot < 0) {
            ORBING.stopRun("Marked item is gone");
            return;
        }
        ItemStack st = m.getSlot(slot).getItem();
        PlanItemReader.Gear g = PlanItemReader.read(st);
        if (g == null) {
            ORBING.stopRun("The marked item is not planner gear");
            return;
        }
        if (ItemRefusals.refuses(st)) {
            ORBING.stopRun(ItemRefusals.reason());
            return;
        }
        if (sampling) {
            act(mc, m, slot, g, PlanAction.ALTERATION, now);
            return;
        }
        PlanModel model = runPlan.model();
        PlanModel.Item item = model.item(g.lines(), g.imprinted());
        if (model.done(item)) {
            endTick(mc, m, slot, g, now);
            return;
        }
        PlanAction onCursor = PlanItemReader.actionOf(m.getCarried(), tier);
        PlanDecision.Step step = stepFor(g, item, heldWithCursor(m), onCursor);
        next = step.text();
        switch (step.kind()) {
            case DONE -> finishDone();
            case STUCK -> ORBING.stopRun(step.text());
            case IMPRINT -> pause(step.text(), Wait.IMPRINT, g.imprinted());
            case SHORT -> pause(step.text(), Wait.ORB, g.imprinted());
            case ACT -> act(mc, m, slot, g, step.action(), now);
        }
    }

    private static void act(Minecraft mc, InventoryMenu m, int slot, PlanItemReader.Gear g, PlanAction a, long now) {
        ItemStack c = m.getCarried();
        PlanAction onCursor = PlanItemReader.actionOf(c, tier);
        if (!c.isEmpty() && onCursor == null && !PlanItemReader.isPlannerOrb(c)) {
            ORBING.stopRun("The cursor holds something else");
            return;
        }
        if (!c.isEmpty() && onCursor != a) {
            ORBING.beginReturn(); // another orb is needed: the stack goes back first
            return;
        }
        if (c.isEmpty()) {
            int from = PlanItemReader.slotOf(m, a, tier);
            if (from < 0 || ++pickups > 2) {
                ORBING.stopRun(from < 0 ? "No " + a.label + " left" : "Could not pick the orbs up");
                return;
            }
            if (!ORBING.clickSlot(mc, m, from, "planner-pickup")) {
                ORBING.stopRun("Unsafe click blocked");
                return;
            }
            ORBING.setOrigin(from);
            ORBING.delay(now + 150);
            return;
        }
        pickups = 0; // the wanted orb is on the cursor: only consecutive failed pickups count
        beforeSig = sig(g);
        if (sampling) sampleBefore = OrbSample.bonusEntries(m.getSlot(slot).getItem(), g);
        lastAction = a;
        lastAffix = null;
        lastHadImprint = g.imprinted() != null;
        if (!ORBING.clickSlot(mc, m, slot, "planner-" + a)) {
            ORBING.stopRun("Unsafe click blocked");
            return;
        }
        ORBING.flight();
        clickAt = now;
    }

    /** An Alteration of a sample run landed: hands the result to the tools and goes on until the count is reached. */
    private static void sampleSettle(ItemStack st, PlanItemReader.Gear after, long now) {
        used++;
        OrbSample.record(OrbSample.Orb.ALTERATION.name(), st, used, sampleBefore, OrbSample.bonusEntries(st, after));
        String deferred = ORBING.endFlight(now);
        if (deferred != null) ORBING.finishRun(deferred);
        else if (OrbRun.limitReached(runLimit, used)) {
            ORBING.stopRun(OrbSample.DONE);
            OrbSample.itemDone();
        }
    }

    private static void settle(PlanItemReader.Gear after, long now) {
        used++;
        double c;
        if (lastAffix != null) c = affixPrice();
        else {
            COUNT[lastAction.ordinal()]++;
            c = runPlan.gems()[lastAction.ordinal()];
        }
        if (!Double.isNaN(c)) spent += c;
        if (lastAction == PlanAction.ALTERATION && !lastHadImprint) PlannerState.recordRoll(kind, after.lines());
        StringBuilder names = new StringBuilder();
        for (String l : after.lines()) {
            if (names.length() > 0) names.append(", ");
            names.append(l.equals(after.imprinted()) ? "§b" : "§f").append(StatNames.label("dr:" + l));
        }
        String what = lastAffix != null ? affixName(lastAffix) : shortName(lastAction);
        ORBING.logLine("#" + used + " §7" + what + " §8> " + names);
        LOGGER.info(
                "[orbing] planner #{} {} -> [{}] imprint={}",
                used,
                lastAffix != null ? lastAffix : lastAction,
                String.join(",", after.lines()),
                after.imprinted());
        String deferred = ORBING.endFlight(now);
        if (deferred != null) ORBING.finishRun(deferred);
        else if (OrbRun.limitReached(runLimit, used)) ORBING.stopRun("Orb limit reached");
    }

    private static String shortName(PlanAction a) {
        return switch (a) {
            case ALTERATION -> "Alteration";
            case AUGMENTATION -> "Augmentation";
            case NULLIFICATION -> "Nullification";
            case IMPRINT -> "Imprint";
            case GREATER_NULLIFICATION -> "Greater Null.";
        };
    }

    private static String affixName(String affixType) {
        return ItemTypes.affixName(affixType).replace(" Alteration", "");
    }

    private static double affixPrice() {
        return PlannerState.prices(BonusRules.get(), tier, runPlan.key().setup().rarity())
                .affix();
    }

    private static void finishDone() {
        finish("Goal reached");
    }

    private static void finish(String text) {
        next = text;
        ORBING.finishRun("§a" + text);
        ORBING.itemDone();
    }

    /** One step of the end step: remove the imprint, then apply the affixes that turn the family members into the wanted lines. */
    private static void endTick(Minecraft mc, InventoryMenu m, int slot, PlanItemReader.Gear g, long now) {
        PlanDecision.EndStep e = endDecision(m, g);
        if (!affixesOn && e.kind() != PlanDecision.EndKind.DONE) {
            finish(SKIPPED);
            return;
        }
        next = e.text();
        switch (e.kind()) {
            case DONE -> finishDone();
            case STUCK -> ORBING.stopRun(e.text());
            case IMPRINT -> pause(e.text(), Wait.UNIMPRINT, g.imprinted());
            case SHORT -> pause(e.text(), Wait.AFFIX, g.imprinted());
            case APPLY -> actAffix(mc, m, slot, g, e.affix(), now);
        }
    }

    private static void actAffix(
            Minecraft mc, InventoryMenu m, int slot, PlanItemReader.Gear g, String affix, long now) {
        ItemStack c = m.getCarried();
        String onCursor = PlanItemReader.endAffixOf(c, tier);
        if (!c.isEmpty() && onCursor == null && !PlanItemReader.isPlannerOrb(c)) {
            ORBING.stopRun("The cursor holds something else");
            return;
        }
        if (!c.isEmpty() && !affix.equals(onCursor)) {
            ORBING.beginReturn(); // another orb or affix is on the cursor: it goes back first
            return;
        }
        if (c.isEmpty()) {
            int from = PlanItemReader.affixSlot(m, affix, tier);
            if (from < 0 || ++pickups > 2) {
                ORBING.stopRun(from < 0 ? "No " + affixName(affix) + " left" : "Could not pick the affix up");
                return;
            }
            if (!ORBING.clickSlot(mc, m, from, "planner-pickup")) {
                ORBING.stopRun("Unsafe click blocked");
                return;
            }
            ORBING.setOrigin(from);
            ORBING.delay(now + 150);
            return;
        }
        pickups = 0;
        beforeSig = sig(g);
        lastAction = null;
        lastAffix = affix;
        lastHadImprint = g.imprinted() != null;
        if (!ORBING.clickSlot(mc, m, slot, "planner-" + affix)) {
            ORBING.stopRun("Unsafe click blocked");
            return;
        }
        ORBING.flight();
        clickAt = now;
    }

    static int[] counts() {
        return COUNT.clone();
    }

    static double spent() {
        return spent;
    }

    private PlannerSession() {}
}
