package com.drtheory.companion.feature.hud.objectives.api;

import com.drtheory.companion.core.domain.worldevent.Conquest;
import com.drtheory.companion.platform.hudtext.parse.DrPanels;
import java.util.ArrayList;
import java.util.List;

/**
 * Which objective bars the HUD shows, and in what order. Pure: everything it needs comes in as a parameter.
 * <pre>
 *   top slot   world            Headhunter, Hot Zone
 *              inside dungeon   the Dungeon bar (no Headhunter, Hot Zone, Conquest)
 *              inside conquest  the inside-conquest bar (phase O4, see {@code PanelsHud#insideConquest})
 *   below      Conquest (outside), Named elites, Rift Tear, Infernal Gateway, Tierlock (the mod's own entry)
 *   quests     the quest (name + steps, one bar), then objectives of an unknown kind, in DR's order
 * </pre>
 * A bar missing its data is left out, nothing is made up. Inside a conquest the bar is the only one. Inside a dungeon the Headhunter, Hot Zone and Conquest bars and DR's other panels (the Bakery's)
 * are dropped, even when a tracker or the panel still has one; the refinery block is dropped by {@code PanelsHud}.
 */
public final class ObjectiveBars {

    /** One bar: a kind and the entry (title + rows) it draws. */
    public record Bar(DrPanels.Kind kind, DrPanels.Objective goal) {
        /** The block's title. */
        public String heading() {
            switch (kind) {
                case HEADHUNTER:
                    return "Headhunter";
                case HOT_ZONE:
                    return "Hot Zone";
                case DUNGEON:
                    return "Dungeon";
                case NAMED_ELITE:
                    return "Named elite";
                case RIFT_TEAR:
                    return "Rift";
                case GATEWAY:
                    return "Infernal Gateway";
                case CONQUEST:
                    return "Conquest";
                case TIERLOCK:
                    return "Tierlock";
                default:
                    return goal.title;
            }
        }

        /** A second line under the heading (the dungeon's or the elite's name), or null. */
        public String subtitle() {
            return kind == DrPanels.Kind.DUNGEON || kind == DrPanels.Kind.NAMED_ELITE ? goal.title : null;
        }
    }

    /**
     * What the layout reads.
     * @param dr            DR's objectives panel of this frame, or null
     * @param dungeonDim    the player's dimension is a dungeon instance ({@link #isDungeonDimension})
     * @param conquestInside the bar for being inside a conquest, or null (phase O4: no data yet, see PanelsHud#insideConquest)
     * @param hotRegion     the hot zone the tab header reported (null = none), with {@code hotSeconds} left
     * @param conquest      the conquest tracker's state outside one, or null; {@code nextConquestAt} the next one's start (ms, 0 = unknown)
     * @param tierlock      the mod's own Tierlock entry ({@code TierLock.bar}), or null when it is hidden
     */
    public record Input(
            DrPanels.Panel dr,
            boolean dungeonDim,
            DrPanels.Objective conquestInside,
            String hotRegion,
            long hotSeconds,
            Conquest.State conquest,
            long nextConquestAt,
            DrPanels.Objective tierlock) {

        /** An input without the tierlock entry. */
        public Input(
                DrPanels.Panel dr,
                boolean dungeonDim,
                DrPanels.Objective conquestInside,
                String hotRegion,
                long hotSeconds,
                Conquest.State conquest,
                long nextConquestAt) {
            this(dr, dungeonDim, conquestInside, hotRegion, hotSeconds, conquest, nextConquestAt, null);
        }
    }

    /** The bars to draw, top to bottom (empty when there is nothing to show). */
    public static List<Bar> layout(Input in, long now) {
        List<DrPanels.Objective> goals = in.dr() != null && in.dr().objectives ? in.dr().goals : List.of();
        DrPanels.Objective dungeon = first(goals, DrPanels.Kind.DUNGEON);
        boolean inDungeon = in.dungeonDim() || dungeon != null;
        boolean inConquest = !inDungeon && in.conquestInside() != null;
        List<Bar> out = new ArrayList<>();
        // Inside a conquest only its own bar shows: nothing else of the column (named elites, Rift, Gateway, Tierlock,
        // quests, DR's others).
        if (inConquest) return List.of(new Bar(DrPanels.Kind.CONQUEST, in.conquestInside()));
        if (inDungeon) {
            if (dungeon != null) out.add(new Bar(DrPanels.Kind.DUNGEON, dungeon));
        } else {
            DrPanels.Objective head = first(goals, DrPanels.Kind.HEADHUNTER);
            if (head != null) out.add(new Bar(DrPanels.Kind.HEADHUNTER, head));
            DrPanels.Objective hot = first(goals, DrPanels.Kind.HOT_ZONE);
            if (hot == null && in.hotRegion() != null && in.hotSeconds() > 0)
                hot = EventObjectives.timed("Hot Zone", in.hotSeconds(), in.hotRegion(), now);
            if (hot != null) out.add(new Bar(DrPanels.Kind.HOT_ZONE, hot));
            DrPanels.Objective con = first(goals, DrPanels.Kind.CONQUEST);
            if (con == null) con = EventObjectives.conquestBar(in.conquest(), in.nextConquestAt(), now);
            if (con != null) out.add(new Bar(DrPanels.Kind.CONQUEST, con));
        }
        for (DrPanels.Objective o : goals)
            if (o.kind() == DrPanels.Kind.NAMED_ELITE) out.add(new Bar(DrPanels.Kind.NAMED_ELITE, o));
        DrPanels.Objective rift = first(goals, DrPanels.Kind.RIFT_TEAR);
        if (rift != null) out.add(new Bar(DrPanels.Kind.RIFT_TEAR, rift));
        DrPanels.Objective gate = first(goals, DrPanels.Kind.GATEWAY);
        if (gate != null) out.add(new Bar(DrPanels.Kind.GATEWAY, gate));
        if (in.tierlock() != null) out.add(new Bar(DrPanels.Kind.TIERLOCK, in.tierlock()));
        for (DrPanels.Objective o : goals)
            if (o.kind() == DrPanels.Kind.QUEST) out.add(new Bar(DrPanels.Kind.QUEST, o));
        for (DrPanels.Objective o : goals)
            if (o.kind() == DrPanels.Kind.OTHER && !inDungeon) out.add(new Bar(DrPanels.Kind.OTHER, o));
        return out;
    }

    /**
     * The Headhunter bar split into DR's two kinds of objective (3.1.2 H7): in DR's panel the first of its four rows is the guild's
     * objective and the three below are the player's own, so the rows get a "Guild" and a "Personal" heading (a card with fewer than four rows has
     * no guild objective and is left as DR sends it). With {@code coins} a last row says how many coins the player and the guild have.
     * Rows added: {@code {"section", title}} and {@code {"coins", yours, guild}}. The other bars are returned as they are.
     */
    public static List<Bar> withHeadhunter(List<Bar> bars, Headhunter.Coins coins) {
        List<Bar> out = new ArrayList<>(bars.size());
        for (Bar b : bars)
            out.add(b.kind() == DrPanels.Kind.HEADHUNTER ? new Bar(b.kind(), split(b.goal(), coins)) : b);
        return out;
    }

    private static DrPanels.Objective split(DrPanels.Objective o, Headhunter.Coins coins) {
        DrPanels.Objective n = new DrPanels.Objective();
        n.title = o.title;
        n.icon = o.icon;
        n.kind = o.kind;
        n.swatches.putAll(o.swatches);
        boolean guild = o.rows.size() >= 4;
        for (int i = 0; i < o.rows.size(); i++) {
            if (guild && i == 0) n.rows.add(new Object[] {"section", "Guild"});
            if (guild && i == 1) n.rows.add(new Object[] {"section", "Personal"});
            n.rows.add(o.rows.get(i));
        }
        if (coins != null) n.rows.add(new Object[] {"coins", coins.yours(), coins.guild()});
        return n;
    }

    /** Whether a dimension id ({@code minecraft:dungeon_1796207580760_788}) is a dungeon instance. The rift titan's {@code rift_*} is not. */
    public static boolean isDungeonDimension(String id) {
        if (id == null) return false;
        return id.substring(id.indexOf(':') + 1).startsWith("dungeon_");
    }

    private static DrPanels.Objective first(List<DrPanels.Objective> goals, DrPanels.Kind k) {
        for (DrPanels.Objective o : goals) if (o.kind() == k) return o;
        return null;
    }

    /**
     * The parchment bars placed under the first slot: after the Headhunter bar or the dungeon bar when that leads the stack, else first
     * (no Headhunter, or the inside-conquest bar, which has no parchment slot above it). The rest keeps its order.
     */
    public static List<Bar> withParchments(List<Bar> bars, List<Bar> parchments) {
        if (parchments.isEmpty()) return bars;
        boolean lead = !bars.isEmpty()
                && (bars.get(0).kind() == DrPanels.Kind.HEADHUNTER
                        || bars.get(0).kind() == DrPanels.Kind.DUNGEON);
        List<Bar> out = new ArrayList<>(bars.size() + parchments.size());
        if (lead) out.add(bars.get(0));
        out.addAll(parchments);
        out.addAll(bars.subList(lead ? 1 : 0, bars.size()));
        return out;
    }

    /** The bars whose part is not switched off, in order. */
    public static List<Bar> filter(List<Bar> bars, ObjectiveToggles.Switches s) {
        List<Bar> out = new ArrayList<>(bars.size());
        for (Bar b : bars) {
            ObjectiveToggles.Part p = ObjectiveToggles.partOf(b.kind());
            if (p == null || s.on(p)) out.add(b);
        }
        return out;
    }

    /** The bars to draw with the settings as they are now. */
    public static List<Bar> filter(List<Bar> bars) {
        return filter(bars, ObjectiveToggles.Switches.current());
    }

    private ObjectiveBars() {}
}
