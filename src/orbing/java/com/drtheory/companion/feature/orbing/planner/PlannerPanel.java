package com.drtheory.companion.feature.orbing.planner;

import com.drtheory.companion.api.v0.ui.UiNode;
import com.drtheory.companion.core.domain.ItemTypes;
import com.drtheory.companion.core.domain.StatNames;
import com.drtheory.companion.core.domain.orbing.BonusRules;
import com.drtheory.companion.core.domain.orbing.PlanAction;
import com.drtheory.companion.core.domain.orbing.PlanEndStep;
import com.drtheory.companion.core.domain.orbing.PlanSim;
import com.drtheory.companion.core.domain.orbing.PlanSteps;
import com.drtheory.companion.core.text.Gems;
import com.drtheory.companion.feature.orbing.OrbSidePanel;
import com.drtheory.companion.feature.orbing.OrbingState;
import com.drtheory.companion.feature.orbing.OrbingStateImpl;
import com.drtheory.companion.feature.orbing.PlanItemReader;
import com.drtheory.companion.feature.orbing.RowWrap;
import com.drtheory.companion.feature.orbing.RunKeep;
import com.drtheory.companion.feature.orbing.RunShape;
import com.drtheory.companion.feature.orbing.model.OrbPanelLayout;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.InventoryMenu;

/** The Planner tab of the orbing panel: goal picker, imprint, mode, estimate, next action and the run buttons. */
final class PlannerPanel {

    private static final OrbingState ORBING = OrbingStateImpl.INSTANCE;

    /** One wanted-line button: the type id, its label and whether it is picked. */
    record Pick(String type, String label, boolean picked) {}

    /** What the panel shows; plain values so the model is built without the game. */
    record View(
            boolean running,
            boolean armed,
            String status,
            String itemLine,
            String itemRight,
            boolean markMode,
            boolean marked,
            boolean gear,
            String goalLine,
            List<Pick> picks,
            String message,
            boolean imprintOn,
            boolean affixesOn,
            String priceText,
            boolean priceMissing,
            PlannerSetup.Mode mode,
            PlannerSession.Plan plan,
            boolean planning,
            double affixPrice,
            String held,
            String next,
            List<String> log,
            List<String> modeLines,
            java.util.Map<String, Integer> heldAffixes,
            String priceSources,
            int textWidth,
            java.util.function.ToIntFunction<String> measure) {

        /** The rows of {@code row} wrapped to the panel's text width (the row itself when no width is known). */
        List<String> wrapped(String row) {
            return textWidth <= 0 || measure == null ? List.of(row) : RowWrap.wrap(row, textWidth, measure);
        }
    }

    /** What the Planner tab shows for the survival inventory {@code m}; starts the planning in the background. */
    static View view(InventoryMenu m) {
        OrbSidePanel.View base = RunKeep.keep(OrbSidePanel.view(m), List.of()).view();
        int slot = ORBING.findMarked(m);
        PlanItemReader.Gear g = RunKeep.keepGear(
                base.running(),
                slot > 0 ? PlannerSession.gearCached(m.getSlot(slot).getItem()) : null);
        PlannerSession.sync(g);
        PlannerSession.Plan plan = null;
        int[] held = new int[0];
        double affix = Double.NaN;
        String heldText = "";
        if (g != null) {
            held = PlanItemReader.held(m, g.tier());
            PlannerSession.ensure(PlannerSession.keyOf(g, held));
            plan = PlannerSession.wanted().isEmpty() ? null : PlannerSession.plan();
            affix = PlannerState.prices(
                            com.drtheory.companion.core.domain.orbing.BonusRules.get(), g.tier(), g.rarity())
                    .affix();
            heldText = "Held T" + g.tier() + ": " + held[0] + " Alt · " + held[1] + " Aug · " + held[2] + " Null · "
                    + held[4] + " GNull";
        }
        String goal = g == null
                ? ""
                : PlannerSession.wanted().size() + " of "
                        + com.drtheory.companion.core.domain.orbing.BonusRules.get()
                                .cap(g.rarity());
        double price = g == null ? Double.NaN : PlannerSession.imprintPrice(g);
        return new View(
                base.running(),
                PlannerSession.armed(),
                OrbPanelLayout.status(base.running(), ORBING.stopReason()),
                base.itemLine(),
                base.itemRight(),
                base.markMode(),
                base.marked(),
                g != null,
                goal,
                g == null ? List.of() : picks(g.kind(), PlannerSession.wanted()),
                PlannerSession.message(),
                PlannerSession.imprintOn(),
                PlannerSession.affixesOn(),
                PlannerSession.priceText(),
                Double.isNaN(price),
                PlannerSession.mode(),
                plan,
                PlannerSession.planning(),
                affix,
                heldText,
                PlannerSession.nextText(plan, held),
                List.copyOf(ORBING.log()),
                OrbSidePanel.modeLines(g, PlannerSession.mode().text),
                g == null ? java.util.Map.of() : PlanItemReader.affixes(m, g.tier()),
                g == null
                        ? ""
                        : PlannerState.priceSources(
                                com.drtheory.companion.core.domain.orbing.BonusRules.get(), g.tier()),
                OrbSidePanel.liveWidth(),
                OrbSidePanel.liveMeasure());
    }

    /** The panel for {@code v} (header, goal, imprint, mode, estimate, end step, buttons, log). */
    static UiNode panel(View v) {
        boolean live = v.running() || v.armed();
        RunShape.begin(live);
        List<UiNode> c = new ArrayList<>();
        c.add(new UiNode.Button("collapse", Component.literal("§7« collapse")));
        c.add(UiNode.Line.of("§7status", v.status()));
        c.add(UiNode.Line.of(v.itemLine(), v.itemRight()));
        c.add(new UiNode.Grid(
                2,
                List.of(
                        new UiNode.Button("mark", Component.literal(v.markMode() ? "§eCancel" : "Mark item")),
                        new UiNode.Button("unmark", Component.literal(v.marked() ? "Unmark" : "§8Unmark")))));
        OrbSidePanel.queueRows(c, v.running());
        c.add(OrbSidePanel.tabs(null));
        if (!v.gear()) {
            c.add(UiNode.Line.of("§8Mark a weapon or armour piece", ""));
            return new UiNode.Panel(Component.literal("§lORBING"), c);
        }
        c.add(UiNode.Title.of("§lGOAL"));
        c.add(UiNode.Line.of("§7Wanted lines", v.goalLine()));
        List<UiNode> grid = new ArrayList<>();
        for (Pick p : v.picks())
            grid.add(new UiNode.Button("g:" + p.type(), Component.literal((p.picked() ? "§a✔ " : "§7") + p.label())));
        c.add(new UiNode.Grid(2, grid));
        if (!v.message().isEmpty()) c.add(UiNode.Line.of("§c" + v.message(), ""));
        c.add(UiNode.Line.of("§8" + HINT, ""));
        c.add(new UiNode.Grid(
                2,
                List.of(
                        new UiNode.Button("imp", Component.literal("Imprint: " + (v.imprintOn() ? "§aon" : "§7off"))),
                        new UiNode.Field("price", priceState()).withHint(Component.literal("price per click")))));
        if (v.imprintOn() && v.priceMissing()) c.add(UiNode.Line.of("§eEnter the imprint price", ""));
        c.add(new UiNode.Button("afx", Component.literal("Affix step: " + (v.affixesOn() ? "§aon" : "§7skip"))));
        c.add(UiNode.Title.of("§lMODE"));
        List<UiNode> modes = new ArrayList<>();
        for (PlannerSetup.Mode m : PlannerSetup.Mode.values())
            modes.add(new UiNode.Button(
                    "mode:" + m.ordinal(), Component.literal((m == v.mode() ? "§f" : "§7") + m.label)));
        c.add(new UiNode.Grid(1, modes));
        for (String l : v.modeLines()) c.add(UiNode.Line.of("§8" + l, ""));
        c.add(UiNode.Title.of("§lESTIMATE"));
        int estAt = c.size();
        for (String[] r : estimate(v)) c.add(UiNode.Line.of(r[0], r[1] == null ? "" : r[1]));
        if (!v.next().isEmpty()) c.add(UiNode.Line.of("§e" + v.next(), ""));
        RunShape.fill(c, "estimate", estAt, live);
        List<String[]> stepRows = steps(v);
        int stepAt = c.size();
        if (!stepRows.isEmpty()) {
            c.add(UiNode.Title.of("§lSTEPS"));
            for (String[] r : stepRows) for (String l : v.wrapped(r[0])) c.add(UiNode.Line.of(l, ""));
        }
        RunShape.fill(c, "steps", stepAt, live);
        List<String[]> end = endStep(v);
        int endAt = c.size();
        if (!end.isEmpty()) {
            c.add(UiNode.Title.of("§lEND STEP"));
            for (String[] r : end) c.add(UiNode.Line.of(r[0], r[1] == null ? "" : r[1]));
        }
        RunShape.fill(c, "end", endAt, live);
        if (!v.held().isEmpty()) c.add(UiNode.Line.of("§7" + v.held(), ""));
        c.add(OrbSidePanel.resetButton(v.running() || v.armed()));
        c.add(new UiNode.Button(
                "run",
                Component.literal(v.running() || v.armed() ? "§cStop" : "§aStart"))); // armed: Stop ends the pause
        int logAt = c.size();
        for (String l : v.log()) c.add(UiNode.Line.of(l, ""));
        RunShape.fill(c, "log", logAt, live, OrbingState.LOG_ROWS);
        return new UiNode.Panel(Component.literal("§lORBING"), c);
    }

    private static UiNode.FieldState priceState() {
        return new UiNode.FieldState() {
            @Override
            public String text() {
                return PlannerSession.priceText(); // live: a focused field keeps this state while the panel rebuilds
            }

            @Override
            public void set(String t) {
                PlannerSession.onPriceTyped(t);
            }
        };
    }

    /** The estimate box rows ({left, right}; right null for a heading or text row). */
    static List<String[]> estimate(View v) {
        List<String[]> out = new ArrayList<>();
        PlannerSession.Plan p = v.plan();
        if (v.planning() && (p == null || !p.complete())) out.add(new String[] {"§7Planning…", ""});
        if (p == null) {
            if (!v.planning()) out.add(new String[] {"§8Pick the wanted lines", ""});
            return out;
        }
        if (p.problem() != null) {
            out.add(new String[] {"§c" + p.problem(), ""});
            return out;
        }
        PlanSim.Estimate cheap = p.cheapEst();
        PlanSim.Choice chance = p.chance();
        if (cheap == null) return out; // already at the goal: the end step shows
        out.add(new String[] {"§7Cheapest", gems(cheap.meanGems()) + " §7· " + pct(heldChance(p)) + " held"});
        out.add(new String[] {
            "§7Best chance",
            chance == null
                    ? "§7computing…"
                    : chance.estimate().success() <= 0
                            ? "§cnot reachable"
                            : gems(chance.estimate().meanGems()) + " §7· "
                                    + pct(chance.estimate().success()) + " held"
        });
        PlanSim.Estimate e = v.mode() == PlannerSetup.Mode.CHANCE && chance != null ? chance.estimate() : cheap;
        if (chance != null && e == chance.estimate() && e.success() <= 0) {
            out.add(new String[] {"§cNot reachable with the held orbs", ""});
            return out;
        }
        out.add(new String[] {"§7Alterations", num(e.count(PlanAction.ALTERATION))});
        out.add(new String[] {"§7Augmentations", num(e.count(PlanAction.AUGMENTATION))});
        out.add(new String[] {"§7Nullifications", num(e.count(PlanAction.NULLIFICATION))});
        if (p.key().setup().imprint()) {
            out.add(new String[] {"§7Imprint clicks", num(e.count(PlanAction.IMPRINT))});
            out.add(new String[] {"§7Greater Nullifications", num(e.count(PlanAction.GREATER_NULLIFICATION))});
        }
        out.add(new String[] {"§7Gems orbing", gems(e.meanGems())});
        double uses = 0;
        for (PlanEndStep.Affix a : PlanEndStep.Affix.values()) uses += e.affixUses(a);
        out.add(new String[] {
            "§7End-step affixes",
            !v.affixesOn()
                    ? "§7skipped"
                    : num(uses) + " §7≈ "
                            + (Double.isNaN(v.affixPrice()) ? "price unknown" : gems(uses * v.affixPrice()))
        });
        if (!v.priceSources().isEmpty()) out.add(new String[] {"§7Prices from", v.priceSources()});
        out.add(new String[] {"§750% / 90% chance", gems(e.gemsFor(0.5)) + " §7/ " + gems(e.gemsFor(0.9))});
        out.add(new String[] {
            "§7Chance with held orbs",
            pct(
                    v.mode() == PlannerSetup.Mode.CHANCE && chance != null
                            ? chance.estimate().success()
                            : heldChance(p))
        });
        return out;
    }

    /**
     * The steps rows: the plan's outline numbered, why its first action wins, and the end-step line when affixes are on.
     * Empty with no plan or an item already at the goal. In Best chance mode the outline follows that search's policy.
     */
    static List<String[]> steps(View v) {
        List<String[]> out = new ArrayList<>();
        PlannerSession.Plan p = v.plan();
        if (p == null || p.problem() != null) return out;
        boolean chance = v.mode() == PlannerSetup.Mode.CHANCE && p.chance() != null;
        PlanSteps.Steps st = chance ? p.chanceSteps() : p.steps();
        if (st == null || st.isEmpty()) return out;
        int n = 1;
        for (String l : st.lines()) out.add(new String[] {"§f" + n++ + ". §7" + l});
        if (st.endLine() != null && v.affixesOn()) out.add(new String[] {"§f" + n + ". §7" + st.endLine()});
        if (!st.why().isEmpty()) out.add(new String[] {"§8" + st.why()});
        return out;
    }

    private static double heldChance(PlannerSession.Plan p) {
        return p.cheapHeld() == null ? 0 : p.cheapHeld().success();
    }

    /** The end-step rows: remove the imprint, then the affix uses and the element choice. */
    static List<String[]> endStep(View v) {
        List<String[]> out = new ArrayList<>();
        PlannerSession.Plan p = v.plan();
        if (p == null || p.end() == null) return out;
        if (!v.affixesOn()) {
            out.add(new String[] {"§7Skipped: the run stops once every wanted line's family is on the item", ""});
            return out;
        }
        if (p.key().imprinted() != null) out.add(new String[] {"§e" + PlanDecision.endStep(true), ""});
        PlannerSession.End e = p.end();
        boolean any = false;
        for (PlanEndStep.Affix a : PlanEndStep.Affix.values()) {
            double n = e.uses()[a.ordinal()];
            if (n <= 0 || Double.isNaN(n)) continue;
            any = true;
            out.add(new String[] {
                conversion(p, a), "≈ " + num(n) + " uses (held " + held(v, a) + ") " + price(n, v.affixPrice())
            });
        }
        if (!any && p.key().imprinted() == null) out.add(new String[] {"§aNo affixes needed", ""});
        return out;
    }

    /** The grey explanation under the goal. */
    static final String HINT =
            "Elements, vs., defence and find lines count as hit by any member; affixes turn them at the end.";

    /** "vs. Players → vs. Monsters: Polaric": the lines an affix turns, from the item and the wanted lines. */
    private static String conversion(PlannerSession.Plan p, PlanEndStep.Affix a) {
        BonusRules rules = BonusRules.get();
        if (a.family == null) return "§f" + a.label;
        String from = null, to = null;
        for (String l : p.key().lines()) if (a.family.equals(rules.family(l))) from = l;
        for (String w : p.key().setup().wanted()) if (a.family.equals(rules.family(w))) to = w;
        String name = a.label.replace(" Alteration", "");
        if (from == null || to == null || from.equals(to)) return "§f" + name;
        return "§f" + StatNames.label("dr:" + from) + " → " + StatNames.label("dr:" + to) + ": " + name;
    }

    /** The affixes of the item's tier in the inventory that count for {@code a} (the class affixes for Proficient). */
    private static int held(View v, PlanEndStep.Affix a) {
        if (a != PlanEndStep.Affix.PROFICIENT) return v.heldAffixes().getOrDefault(ItemTypes.familyAffix(a.family), 0);
        int n = 0;
        for (String t : ItemTypes.CLASS_AFFIXES) n += v.heldAffixes().getOrDefault(t, 0);
        return n;
    }

    private static String price(double uses, double affix) {
        return Double.isNaN(affix) ? "§7price unknown" : "≈ " + gems(uses * affix);
    }

    static String gems(double g) {
        return Double.isNaN(g) || Double.isInfinite(g) ? "n/a" : Gems.grouped(Math.round(g)) + " g";
    }

    static String num(double n) {
        return Double.isNaN(n) ? "n/a" : String.format(Locale.ROOT, "%.1f", n);
    }

    static String pct(double q) {
        return String.format(Locale.ROOT, "%d%%", Math.round(q * 100));
    }

    /** The goal picker's buttons for a kind: its types, labelled, in label order. */
    static List<Pick> picks(String kind, List<String> wanted) {
        List<Pick> out = new ArrayList<>();
        for (String t : BonusRules.get().types(kind).keySet())
            out.add(new Pick(t, StatNames.label("dr:" + t), wanted.contains(t)));
        out.sort(Comparator.comparing(Pick::label));
        return out;
    }

    /** A planner panel button; false for a key that is not the planner's. */
    static boolean press(String k, InventoryMenu m) {
        if (k.startsWith("g:")) PlannerSession.toggleWanted(PlannerSession.gear(m), k.substring(2));
        else if (k.equals("imp")) PlannerSession.toggleImprint();
        else if (k.equals("afx")) PlannerSession.toggleAffixes();
        else if (k.startsWith("mode:")) PlannerSession.setMode(Integer.parseInt(k.substring(5)));
        else return false;
        return true;
    }

    private PlannerPanel() {}
}
