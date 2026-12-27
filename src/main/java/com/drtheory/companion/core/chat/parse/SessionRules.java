package com.drtheory.companion.core.chat.parse;

import com.drtheory.companion.core.chat.DrLine;
import com.drtheory.companion.core.domain.event.SessionEvent.AlignmentChange;
import com.drtheory.companion.core.domain.event.SessionEvent.DeathPenalty;
import com.drtheory.companion.core.domain.event.SessionEvent.DungeonLeftLine;
import com.drtheory.companion.core.domain.event.SessionEvent.EliteArea;
import com.drtheory.companion.core.domain.event.SessionEvent.HotZone;
import com.drtheory.companion.core.domain.event.SessionEvent.PvpSlain;
import com.drtheory.companion.core.domain.event.SessionEvent.RegionLine;
import com.drtheory.companion.core.domain.event.SessionEvent.ShardLine;
import com.drtheory.companion.core.domain.event.SessionEvent.ZoneBanner;
import com.drtheory.companion.core.text.Strip;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/** Chat rules for where the player is and what happened to them: zones, regions, shard, alignment, deaths, PvP. */
public final class SessionRules {

    private SessionRules() {}

    /** "*** SAFE ZONE (COMBAT OFF) ***" / "*** WILDERNESS ZONE (LAWFUL+) ***" / "*** CHAOTIC ZONE (NEUTRAL+) ***". */
    static final Rule<DrLine> ZONE = ChatRule.trimmed(
            "session.zone",
            Pattern.compile("^\\*{3} ?([A-Z][A-Z ]*?) ZONE(?: \\((.+)\\))? ?\\*{3}$"),
            m -> new ZoneBanner(m.group(1).trim(), m.group(2)));

    /**
     * Any region-change line ("You are met with...", "You enter...", "You approach...", "...venture into X."). Town
     * lines come together with a SAFE banner in the same ms, so a region line NOT followed by SAFE within 1.5 s =
     * left safety.
     */
    static final Rule<DrLine> REGION = ChatRule.trimmedLine(
                    "session.region",
                    Pattern.compile(
                            "^(?:You (?:are met with|enter|approach|feel|find) .+|.*venture into (?:the )?.+)\\.$"),
                    (m, l) -> Optional.of(new RegionLine(m.group(0), isSafeRegion(l.clean(), l.safeRegionKeywords()))))
            .when(l -> !l.clean().contains("realm"));

    /**
     * "[HI] S+ Player30 was slain by [BOB] Player1 with &lt;weapon&gt;." (guild tag and rank are optional). In a conquest DR says "eliminated"
     * instead of "slain": "[HI] S++ Player30 was eliminated by [BOB] S++ Player1 with [+6] &lt;weapon&gt;.".
     */
    static final Rule<DrLine> PVP_SLAIN = ChatRule.trimmedLine(
                    "session.pvp-slain",
                    Pattern.compile(
                            "^(?:.*?\\s)?(\\w{3,16}) was (?:slain|eliminated) by (?:.*?\\s)?(\\w{3,16})(?: with (.+?))?\\.?$"),
                    (m, l) -> Optional.of(new PvpSlain(m.group(1), m.group(2), m.group(3), l.raw(), weaponLore(l))))
            .when(l -> !l.clean().contains("adventurer"));

    /** The lore of the weapon in a kill line's hover, without colour codes; empty when the line shows none. */
    private static List<String> weaponLore(DrLine l) {
        return l.hoverLore().stream().map(Strip::strip).toList();
    }

    static final Rule<DrLine> DEATH_PENALTY = ChatRule.trimmed(
            "session.death-penalty",
            Pattern.compile("^You have received the (\\w+) death penalty for dying\\.$"),
            m -> new DeathPenalty(m.group(1)));

    /** "* YOU ARE NOW NEUTRAL *" / "PvP Alignment: Neutral". */
    static final Rule<DrLine> ALIGNMENT = ChatRule.trimmed(
            "session.alignment",
            Pattern.compile("^(?:PvP Alignment: (\\w+)|\\* YOU ARE NOW (\\w+) \\*)$"),
            m -> new AlignmentChange((m.group(1) != null ? m.group(1) : m.group(2)).toUpperCase(Locale.ROOT)));

    /** "[Dungeon] Player1 has left the dungeon." */
    static final Rule<DrLine> DUNGEON_LEFT = ChatRule.trimmed(
            "session.dungeon-left",
            Pattern.compile("^\\[Dungeon\\] (\\S+) has left the dungeon\\.$"),
            m -> new DungeonLeftLine(m.group(1)));

    static final Rule<DrLine> SHARD = ChatRule.clean(
            "session.shard", Pattern.compile("^You are on the (.+) shard\\.$"), m -> new ShardLine(m.group(1)));

    static final Rule<DrLine> HOT_ZONE = ChatRule.clean(
            "session.hot-zone",
            Pattern.compile("^(.+) is an active Hot Zone for (.+)\\.$"),
            m -> new HotZone(m.group(1), m.group(2)));

    static final Rule<DrLine> STONEHENGE = ChatRule.clean(
            "session.stonehenge",
            Pattern.compile("^You approach the stonehenge of (.+)\\.$"),
            m -> new EliteArea(m.group(1)));

    /** Whether the line names one of the comma-separated safe-region keywords. */
    public static boolean isSafeRegion(String text, String keywords) {
        String t = text.toLowerCase(Locale.ROOT);
        for (String k : keywords.split(",")) {
            if (!k.trim().isEmpty() && t.contains(k.trim().toLowerCase(Locale.ROOT))) return true;
        }
        return false;
    }
}
