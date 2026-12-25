package com.drtheory.companion.platform.hudtext.parse;

import com.drtheory.companion.platform.hudtext.DrHudText;
import com.drtheory.companion.platform.hudtext.parse.DrPanels.Member;
import com.drtheory.companion.platform.hudtext.parse.DrPanels.Panel;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads DR's party frames and objectives panel from the tokens of one boss-bar title ({@link DrHudText.Parsed#seq}),
 * as ordered tables of {@link TokenRule}s (first match wins):
 *
 * <pre>
 *   PARTY 2/15 +6% loot
 *   &#64;HEAD #golden_axe Player26 #effect_speed #top_bar_green_track_… #top_bar_green_health_… 22190
 *   &#64;HEAD #golden_sword #crown Player1 #swords 105 #top_bar_… 25240
 *   OBJECTIVES  #diamond Headhunter  Resources 0/750  Resources 0/125  Elites 0/3  Dungeons 0/1
 * </pre>
 *
 * Per member: the class weapon icon, #crown = party leader, #swords = in combat, a number before the bar = level, the
 * number after it = HP; HP % = Σ health / Σ track of its bar segments. A far member's bar is white and is followed by a
 * direction arrow ({@code #arrow_0}..) and "126m" in the place of the HP. {@link ObjectiveRules} and {@link QuestRules}
 * read the objectives.
 */
public final class PanelRules {

    private PanelRules() {}

    /** Where the reader is in the tokens and what it has built. */
    static final class Reader {
        final DrHudText.Parsed p;
        final List<String> seq;
        final Panel out = new Panel();
        int i;

        Reader(DrHudText.Parsed p) {
            this.p = p;
            this.seq = p.seq;
        }

        boolean more() {
            return i < seq.size();
        }

        /** The next token starts another section of the panel. */
        boolean atSection() {
            return seq.get(i).equals("@HEAD") || seq.get(i).startsWith("OBJECTIVES");
        }
    }

    private static final Pattern NUM = Pattern.compile("^\\d[\\d,]*$");
    /** "115m": the distance DR prints after a far member's bar and its direction arrow, in blocks. */
    private static final Pattern DISTANCE = Pattern.compile("^(\\d[\\d,]*)m$");

    /** "In Bandit Lives Matter": the line DR prints after a bar instead of the distance for a member inside an instance. */
    private static final Pattern INSTANCE = Pattern.compile("^In (\\S.*)$");

    /** "#arrow_3": DR's direction arrow glyph for a far member (0..7). */
    private static final Pattern ARROW = Pattern.compile("^#arrow_(\\d+)$");

    private static final Pattern SEG = Pattern.compile("^#top_bar_.*?_(track|health)_(\\d+)$");
    /**
     * "%64:4:1": a bar piece of the compact party frame DR draws from 6 members up (width, colour index, kind 1 = a bar swatch; the kind 3
     * swatches are backgrounds). The track is colour 2 and the health another colour (4 green, 5 yellow; 14 is the white bar of a far member).
     */
    private static final Pattern SWATCH = Pattern.compile("^%(\\d+):(\\d+):1$");

    static final int TRACK_COLOUR = 2, FAR_COLOUR = 14;

    private static final Pattern HEADER = Pattern.compile("(\\d+)\\s*/\\s*(\\d+)");
    private static final Pattern BONUS = Pattern.compile("([+-]?\\d+%\\s*\\w*)");
    private static final Pattern SIGNED_NUMBER_LINE = Pattern.compile("^[+-]\\d.*");

    /** The sections of the panel, by the token that opens each. */
    static final List<TokenRule<Reader>> SECTIONS = List.of(
            TokenRule.when("panel.party", (r, t, m) -> t.startsWith("PARTY"), (r, t, m) -> readParty(r, t)),
            TokenRule.when(
                    "panel.member",
                    (r, t, m) -> t.equals("@HEAD") && r.out.party && !r.out.objectives,
                    (r, t, m) -> readMember(r)),
            TokenRule.when(
                    "panel.objectives", (r, t, m) -> t.startsWith("OBJECTIVES"), (r, t, m) -> ObjectiveRules.read(r)),
            // inside a dungeon DR leaves out the "OBJECTIVES" header: the entry's icon (a skull) follows the last
            // member
            TokenRule.when(
                    "panel.entry",
                    (r, t, m) -> t.startsWith("#") && !t.startsWith("#top_bar") && r.out.party && !r.out.objectives,
                    (r, t, m) -> ObjectiveRules.readEntries(r)),
            TokenRule.when("panel.skip", (r, t, m) -> true, (r, t, m) -> r.i++));

    /** The party and objectives of a boss bar's title. */
    public static Panel parse(DrHudText.Parsed p) {
        Reader r = new Reader(p);
        while (r.more()) TokenRule.first(SECTIONS, r, r.seq.get(r.i));
        return r.out;
    }

    /** "PARTY 2/15 +6% loot": the size, the maximum and the bonus; the header's other texts follow it. */
    private static void readParty(Reader r, String first) {
        r.out.party = true;
        StringBuilder header = new StringBuilder(first);
        r.i++;
        while (r.more() && !r.atSection()) {
            String s = r.seq.get(r.i++);
            if (!s.startsWith("#") && !s.startsWith("%")) header.append(' ').append(s);
        }
        Matcher m = HEADER.matcher(header);
        int after = 0;
        if (m.find()) {
            r.out.size = Integer.parseInt(m.group(1));
            r.out.max = Integer.parseInt(m.group(2));
            after = m.end();
        }
        Matcher b = BONUS.matcher(header.substring(after));
        if (b.find()) r.out.bonus = b.group(1).trim();
    }

    /** A member under construction and whether its bar has been seen (numbers before it are the level, after it HP). */
    static final class MemberState {
        final Member mb = new Member();
        boolean afterBar;
        /** The compact frame's bar pieces in order: {width, colour}. */
        final List<int[]> pieces = new ArrayList<>();
    }

    /** The tokens of one member, in the order the old chain tried them. */
    static final List<TokenRule<MemberState>> MEMBER = List.of(
            TokenRule.matching("member.swatch", SWATCH, (ms, s, m) -> {
                ms.pieces.add(new int[] {Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2))});
                ms.afterBar = true;
            }),
            TokenRule.when("member.percent", (ms, s, m) -> s.startsWith("%"), (ms, s, m) -> {}),
            TokenRule.matching("member.segment", SEG, (ms, s, m) -> {
                int w = Integer.parseInt(m.group(2));
                if (m.group(1).equals("track")) ms.mb.track += w;
                else ms.mb.health += w;
                ms.afterBar = true;
            }),
            TokenRule.when(
                    "member.weapon",
                    (ms, s, m) -> s.startsWith("#golden_"),
                    (ms, s, m) -> ms.mb.weapon = s.substring(1)),
            TokenRule.when("member.leader", (ms, s, m) -> s.equals("#crown"), (ms, s, m) -> ms.mb.leader = true),
            TokenRule.when("member.combat", (ms, s, m) -> s.equals("#swords"), (ms, s, m) -> ms.mb.combat = true),
            TokenRule.when(
                    "member.effect",
                    (ms, s, m) -> s.startsWith("#effect_"),
                    (ms, s, m) -> ms.mb.effects.add(s.substring(8))),
            TokenRule.matching("member.arrow", ARROW, (ms, s, m) -> ms.mb.arrow = Integer.parseInt(m.group(1))),
            TokenRule.when("member.icon", (ms, s, m) -> s.startsWith("#"), (ms, s, m) -> {}),
            TokenRule.matching(
                    "member.distance",
                    DISTANCE,
                    (ms, s, m) -> ms.afterBar || !ms.mb.name.isEmpty(),
                    (ms, s, m) -> ms.mb.distance = Integer.parseInt(m.group(1).replace(",", ""))),
            TokenRule.matching(
                    "member.instance",
                    INSTANCE,
                    (ms, s, m) -> ms.afterBar && !ms.mb.name.isEmpty(),
                    (ms, s, m) -> ms.mb.instance = s),
            TokenRule.matching("member.number", NUM, (ms, s, m) -> {
                int v = Integer.parseInt(s.replace(",", ""));
                if (!ms.afterBar) ms.mb.level = v;
                else if (ms.mb.hp < 0) ms.mb.hp = v;
            }),
            TokenRule.when(
                    "member.name",
                    (ms, s, m) -> ms.mb.name.isEmpty()
                            && !SIGNED_NUMBER_LINE.matcher(s).matches(),
                    (ms, s, m) -> ms.mb.name = s));

    /**
     * An icon after a member's bar that is none of the member's own (weapon, crown, swords, effect, bar, and the direction
     * arrow DR draws before a far member's distance): an objective entry starts.
     */
    private static boolean entryIcon(MemberState ms, String t) {
        return ms.afterBar
                && t.startsWith("#")
                && !t.startsWith("#top_bar")
                && !t.startsWith("#effect_")
                && !t.startsWith("#golden_")
                && !t.startsWith("#arrow_")
                && !t.equals("#crown")
                && !t.equals("#swords");
    }

    /** A member: from its head to the next head or the objectives; kept when it has a name. */
    private static void readMember(Reader r) {
        MemberState ms = new MemberState();
        r.i++;
        while (r.more() && !r.atSection() && !entryIcon(ms, r.seq.get(r.i)))
            TokenRule.first(MEMBER, ms, r.seq.get(r.i++));
        compactBar(ms);
        if (!ms.mb.name.isEmpty()) r.out.members.add(ms.mb);
    }

    /**
     * The compact frame has no named bar segments: the bar is swatches, the track (colour 2) then the health. The track is the last
     * descending run of colour-2 widths (a short run before it, e.g. "8 1", is not the bar), the health every other swatch after it.
     * A far member's white bar is no reading. The one number before the bar is then the HP, not a level.
     */
    static void compactBar(MemberState ms) {
        if (ms.pieces.isEmpty() || ms.mb.track > 0) return;
        int trackEnd = -1;
        for (int k = 0; k < ms.pieces.size(); k++) if (ms.pieces.get(k)[1] == TRACK_COLOUR) trackEnd = k;
        if (trackEnd < 0) return;
        int start = trackEnd;
        while (start > 0
                && ms.pieces.get(start - 1)[1] == TRACK_COLOUR
                && ms.pieces.get(start - 1)[0] > ms.pieces.get(start)[0]) start--;
        int track = 0, health = 0;
        boolean far = false;
        for (int k = start; k < ms.pieces.size(); k++) {
            int[] pc = ms.pieces.get(k);
            if (pc[1] == TRACK_COLOUR) {
                if (k <= trackEnd) track += pc[0];
            } else if (pc[1] == FAR_COLOUR) far = true;
            else health += pc[0];
        }
        if (ms.mb.hp < 0 && ms.mb.level > 0) {
            ms.mb.hp = ms.mb.level; // "Name 12889": the only number is the HP
            ms.mb.level = 0;
        }
        if (far || track <= 0) return;
        ms.mb.track = track;
        ms.mb.health = Math.min(health, track);
    }
}
