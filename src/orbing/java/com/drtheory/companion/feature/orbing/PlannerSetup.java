package com.drtheory.companion.feature.orbing;

import com.drtheory.companion.core.domain.orbing.BonusRules;
import com.drtheory.companion.core.domain.orbing.PlanGoal;
import com.drtheory.companion.core.domain.orbing.PlanModel;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The planner panel's own choices, free of Minecraft types: the goal picker's rules, the two modes and the imprint price. */
final class PlannerSetup {

    /** What the plan minimises; {@code text} is shown under the mode in the estimate box (owner, Q5). */
    enum Mode {
        CHEAPEST(
                "Cheapest (gems)",
                "Lowest expected gems to reach the goal. Pauses when the next orb is missing; may need orbs you don't have."),
        CHANCE(
                "Best chance with my orbs",
                "Highest chance to reach the goal with the orbs in your inventory, never buying more. It can cost more gems"
                        + " than Cheapest, because it saves scarce orbs for the moments they matter most.");
        final String label, text;

        Mode(String label, String text) {
            this.label = label;
            this.text = text;
        }
    }

    /** The goal after a click on a type; {@code message} is empty when the click was accepted. */
    record Toggle(List<String> wanted, String message) {}

    /** Adds {@code type} to the wanted lines, or removes it; a type past the rarity's cap or a second one of a family is refused. */
    static Toggle toggle(BonusRules rules, String kind, String rarity, List<String> wanted, String type) {
        List<String> out = new ArrayList<>(wanted);
        if (out.remove(type)) return new Toggle(List.copyOf(out), "");
        out.add(type);
        String why = PlanModel.problem(rules, new PlanGoal(kind, rarity, 1, out, false));
        return why == null ? new Toggle(List.copyOf(out), "") : new Toggle(List.copyOf(wanted), why);
    }

    /** Whether imprint steps are part of the plan: switched on and priced (the price is asked, never assumed). */
    static boolean imprintInPlan(boolean on, double price) {
        return on && !Double.isNaN(price) && price > 0;
    }

    /** The gems typed in the imprint price field; 0 for empty or anything that is not a positive number. */
    static int parsePrice(String text) {
        if (text == null) return 0;
        String t = text.replace(",", "").replace(" ", "");
        if (t.isEmpty() || t.length() > 9 || !t.chars().allMatch(Character::isDigit)) return 0;
        return Integer.parseInt(t);
    }

    /** "Prismatic Alteration" style rarity text: "LEGENDARY" -> "Legendary". */
    static String rarityText(String rarity) {
        return rarity == null || rarity.isEmpty()
                ? "?"
                : rarity.charAt(0) + rarity.substring(1).toLowerCase(Locale.ROOT);
    }

    private PlannerSetup() {}
}
