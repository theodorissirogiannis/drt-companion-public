package com.drtheory.companion.platform.hudtext.parse;

import com.drtheory.companion.platform.hudtext.DrHudText;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * DR's party frames and objectives panel (2026-11), sent together in one boss-bar title (anchors 1 and 2) and read from
 * {@link DrHudText.Parsed#seq}:
 *   PARTY 2/15 +6% loot
 *   @HEAD #golden_axe Player26 #effect_speed #top_bar_green_track_… #top_bar_green_health_… 22190
 *   @HEAD #golden_sword #crown Player1 #swords 105 #top_bar_… 25240
 *   OBJECTIVES  #diamond Headhunter  Resources 0/750  Resources 0/125  Elites 0/3  Dungeons 0/1
 * Per member: the class weapon icon, #crown = party leader, #swords = in combat, a number before the bar = level, the
 * number after it = HP; HP % = Σ health / Σ track of its bar segments. A member who is far away shows "115m" (blocks) after the bar
 * instead of the HP number (debug captures 2026-11-28: the number alternates between HP and 103m..156m as the member moves); since the
 * 2026-12 rework the bar is white and a direction arrow glyph ({@code arrow_0}..{@code arrow_7}) sits between it and the distance.
 */
public final class DrPanels {

    public static final class Member {
        public String name = "", weapon;
        public boolean leader, combat;
        public int level, hp = -1, track, health;
        /** Blocks to the member as DR prints it ("115m", in the place of the HP number while the member is far away), -1 when DR shows none. */
        public int distance = -1;
        /** DR's direction arrow glyph ({@code arrow_N}, N = 0..7) that comes with the distance, -1 when DR draws none. */
        public int arrow = -1;
        /** "In Bandit Lives Matter": what DR prints in the place of the distance for a member inside a dungeon or other instance, "" when none. */
        public String instance = "";

        public final List<String> effects = new ArrayList<>();

        public float fraction() {
            return track > 0 ? Math.min(1F, health / (float) track) : -1F;
        }

        /** DR's distance text, "115m", or "" when DR printed none. */
        public String distanceLabel() {
            return distance >= 0 ? distance + "m" : "";
        }
    }

    /**
     * One objective: icon + title, then rows — {"frac", label, cur, max} ("Resources 0/750", "Wave 1/5", a named
     * elite's "Spawn 0/100"), {"timer", text, seconds, seenAt[, label]} ("14m 39s", counting down between DR's updates) or
     * {"text", line} ("Minions Left: 5", "Total score: 0", the gateway's description).
     */
    public static final class Objective {
        public String title = "", icon;
        /** Set by the parser or the code that builds the entry; when null {@link #kind()} works it out from the texts. */
        public Kind kind;

        /** The texts in order (title, then each row's text / time / label): what an event entry is read from. */
        public List<String> texts() {
            List<String> t = new ArrayList<>();
            t.add(title);
            for (Object[] r : rows) t.add(String.valueOf(r[1]));
            return t;
        }

        /** What this entry is (see {@link Kind}). */
        public Kind kind() {
            return kind != null ? kind : classify(this);
        }

        /** Whether its timer counts up (a dungeon's elapsed time) instead of down. */
        public boolean countsUp() {
            return kind() == Kind.DUNGEON;
        }

        public final List<Object[]> rows = new ArrayList<>();
        /** Swatch widths by colour drawn after its title (its card / bar): colour → px. */
        public final Map<Integer, Integer> swatches = new LinkedHashMap<>();

        /**
         * Fill of the bar DR draws in this objective, or -1: the colour with the most width is the track, the others the
         * fill (the Infernal Gateway's shrinking bar under "Slay demons before the boss emerges", 2026-11).
         */
        public float barFraction() {
            if (swatches.size() < 2) return -1F;
            int track = 0, total = 0;
            for (int w : swatches.values()) {
                track = Math.max(track, w);
                total += w;
            }
            return track > 0 ? Math.min(1F, (total - track) / (float) track) : -1F;
        }
    }

    /** The kinds of objective DR sends. */
    public enum Kind {
        HEADHUNTER,
        HOT_ZONE,
        DUNGEON,
        NAMED_ELITE,
        RIFT_TEAR,
        GATEWAY,
        CONQUEST,
        TIERLOCK,
        QUEST,
        /** A parchment (clue scroll) of the inventory, one bar each (built by the HUD, never parsed). */
        PARCHMENT,
        REFINERY,
        OTHER
    }

    /** The kind of an objective, from its title and rows (DR's icon names are not in the logs, so the icon is only a hint). */
    public static Kind classify(Objective o) {
        String t = o.title.trim();
        if (t.equalsIgnoreCase("Headhunter")) return Kind.HEADHUNTER;
        if (t.equalsIgnoreCase("Hot Zone")) return Kind.HOT_ZONE;
        if (t.equalsIgnoreCase("Conquest")) return Kind.CONQUEST;
        if (t.startsWith("Rift Tear")) return Kind.RIFT_TEAR;
        if (t.contains("Infernal Gateway")) return Kind.GATEWAY;
        for (Object[] r : o.rows) {
            if ("frac".equals(r[0]) && ((String) r[1]).startsWith("Killed")) return Kind.DUNGEON;
            if ("text".equals(r[0]) && ((String) r[1]).startsWith("Extra lives")) return Kind.DUNGEON;
        }
        if ("skull".equals(o.icon) || t.startsWith("Active ")) return Kind.NAMED_ELITE;
        if (!o.rows.isEmpty() && "frac".equals(o.rows.get(0)[0]) && (Long) o.rows.get(0)[3] == 100L) {
            String label = (String) o.rows.get(0)[1];
            if (label.isEmpty() || label.equals("Spawn")) return Kind.NAMED_ELITE;
        }
        return Kind.OTHER;
    }

    public static final class Panel {
        public boolean party, objectives;
        public int size = -1, max = -1;
        public String bonus;
        public final List<Member> members = new ArrayList<>();
        public final List<Objective> goals = new ArrayList<>();
    }

    /** Whether this bar is DR's party / objectives panel. */
    public static boolean isPanel(DrHudText.Parsed p) {
        for (String t : p.texts) if (t.startsWith("PARTY") || t.startsWith("OBJECTIVES")) return true;
        return false;
    }

    /** The party and objectives of a boss bar (see {@link PanelRules}). */
    public static Panel parse(DrHudText.Parsed p) {
        return PanelRules.parse(p);
    }

    /** The seconds a timer row shows at {@code now}: DR's reading plus (count-up) or minus (countdown, never below 0) the time since it was read. */
    public static long shownSeconds(Object[] timerRow, boolean up, long now) {
        long read = (Long) timerRow[2];
        long delta = Math.max(0, (now - (Long) timerRow[3]) / 1000L);
        return up ? read + delta : Math.max(0, read - delta);
    }

    private DrPanels() {}
}
