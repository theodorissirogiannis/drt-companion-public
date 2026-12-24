package com.drtheory.companion.feature.capture.parse;

import static com.drtheory.companion.feature.capture.parse.Text.num;

import com.drtheory.companion.core.domain.ItemKind;
import com.drtheory.companion.core.domain.event.ProfessionEvent.ExpGain;
import com.drtheory.companion.core.domain.event.ProfessionEvent.FishBuff;
import com.drtheory.companion.core.domain.event.ProfessionEvent.FishCaught;
import com.drtheory.companion.core.domain.event.ProfessionEvent.FishExamine;
import com.drtheory.companion.core.domain.event.ProfessionEvent.Lure;
import com.drtheory.companion.core.domain.event.ProfessionEvent.OreAttempt;
import com.drtheory.companion.core.domain.event.ProfessionEvent.Proc;
import com.drtheory.companion.core.domain.event.ProfessionEvent.ProfessionLevel;
import com.drtheory.companion.core.domain.event.ProfessionEvent.Resurgence;
import com.drtheory.companion.core.domain.event.ProfessionEvent.ToolProc;
import com.drtheory.companion.core.text.BuffTime;
import com.drtheory.companion.core.text.LineKinds;
import com.drtheory.companion.platform.input.ChatLine;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Chat rules for mining and fishing. The pickaxe / spear procs ({@link #PROCS}) are one block of the table; treasure
 * lines are shared by both tools, so which profession they belong to is decided by the tracker.
 */
public final class ProfessionRules {

    private ProfessionRules() {}

    /** "+ 1069 EXP [a/b]"; 26.3 adds a label ("+ 1069 EXP (UNDER LVL 20 BONUS) [a/b]"); profession lines end "EXP]". */
    public static final Pattern EXP = LineKinds.PROFESSION_EXP;

    /** "Your Fortune made it a Herring of Agility." (fishing Fortune proc; the catch line that follows is "You caught 4 Raw Herring of Agility!"). */
    public static final Pattern FISH_FORTUNE = Pattern.compile("^Your Fortune made it an? (.+?)\\.$");

    static final Rule<ChatLine> FISH_EXAMINE = ChatRule.clean(
                    "professions.fish-examine",
                    Pattern.compile("^You examine your catch\\.\\.\\."),
                    m -> new FishExamine())
            .finding();

    static final Rule<ChatLine> FISH_CAUGHT = ChatRule.clean(
            "professions.fish-caught",
            Pattern.compile("^\\.\\.\\. you caught (?:some |a |an )?(.+?)!$"),
            m -> new FishCaught(m.group(1)));

    private static Rule<ChatLine> proc(String id, String regex, Proc kind) {
        return proc(id, regex, kind, (m, l) -> new ToolProc(kind, null, 1, m.group(0)));
    }

    private static Rule<ChatLine> proc(
            String id, String regex, Proc kind, BiFunction<Matcher, ChatLine, ToolProc> event) {
        return ChatRule.trimmedLine(
                "professions." + id, Pattern.compile(regex), (m, l) -> Optional.of(event.apply(m, l)));
    }

    /**
     * Pickaxe procs (26.3 mining capture): Double / Triple Find, Gem Find, Treasure Find, Durability, Fracturing;
     * spear fishing: Double / Triple catch, saved fish, Fortune, slipped, caught, treasure, junk. Order as on the server.
     */
    static final List<Rule<ChatLine>> PROCS = List.of(
            proc("mine-double", "^DOUBLE ORE DROP$", Proc.MINE_DOUBLE),
            proc("mine-triple", "^TRIPLE ORE DROP$", Proc.MINE_TRIPLE),
            proc(
                    "mine-gems",
                    "^FOUND ([\\d,]+) GEMS?$",
                    Proc.MINE_GEMS,
                    (m, l) -> new ToolProc(Proc.MINE_GEMS, null, num(m.group(1)), m.group(0))),
            proc(
                    "mine-durability",
                    "^Your Durability prevented your pickaxe from taking damage\\.$",
                    Proc.MINE_DURABILITY),
            proc("mine-fractured", "^ORE FRACTURED$", Proc.MINE_FRACTURED),
            proc("fish-double", "^DOUBLE FISH CATCH$", Proc.FISH_DOUBLE),
            proc("fish-triple", "^TRIPLE FISH CATCH$", Proc.FISH_TRIPLE),
            proc("fish-saved", "^Your Fishing Success Chance saved the fish\\.$", Proc.FISH_SAVED),
            proc(
                    "fish-fortune",
                    FISH_FORTUNE.pattern(),
                    Proc.FORTUNE,
                    (m, l) -> new ToolProc(Proc.FORTUNE, m.group(1).trim(), 1, m.group(0))),
            proc(
                    "fish-slipped",
                    "^The (.+?) slipped off your spear\\.$",
                    Proc.SLIPPED,
                    (m, l) -> new ToolProc(Proc.SLIPPED, m.group(1), 1, m.group(0))),
            proc(
                    "fish-caught-spear",
                    "^You caught (\\d+) (.+?)!$",
                    Proc.CAUGHT,
                    (m, l) -> new ToolProc(Proc.CAUGHT, m.group(2), num(m.group(1)), m.group(0))),
            proc(
                    "treasure",
                    "^YOU FOUND SOME TREASURE! -- (.+)$",
                    Proc.TREASURE,
                    (m, l) -> new ToolProc(Proc.TREASURE, m.group(1).trim(), 1, m.group(0))),
            proc(
                    "fish-junk",
                    "^YOU FOUND SOME JUNK! -- (.+)$",
                    Proc.JUNK,
                    (m, l) -> new ToolProc(Proc.JUNK, m.group(1).trim(), 1, m.group(0))));

    /** Glove RESURGENCE: the mined ore respawns at once (big centred "ORE RESPAWNED"). */
    static final Rule<ChatLine> RESURGENCE =
            ChatRule.trimmed("professions.resurgence", Pattern.compile("^ORE RESPAWNED!?$"), m -> new Resurgence());

    /** Lure trinket: "Your Lure drew another Sardine into the pond." */
    static final Rule<ChatLine> LURE = ChatRule.trimmed(
            "professions.lure",
            Pattern.compile("^Your Lure drew another (.+?) into the pond\\.?$"),
            m -> new Lure(m.group(1)));

    // 26.3 says "Success Chance" (the 1.12 line was "Your Mining Success saved the ore.").
    static final Rule<ChatLine> ORE_SAVED = ChatRule.clean(
            "professions.ore-saved",
            Pattern.compile("^Your Mining Success(?: Chance)? saved the ore\\.$"),
            m -> new OreAttempt(true));

    static final Rule<ChatLine> ORE_FAILED = ChatRule.clean(
            "professions.ore-failed", Pattern.compile("^You fail to gather any ore\\.$"), m -> new OreAttempt(false));

    static final Rule<ChatLine> LEVEL = ChatRule.clean(
            "professions.level",
            Pattern.compile("^Your (\\w+) has increased to level (\\d+)\\.?$"),
            m -> new ProfessionLevel(m.group(1), Integer.parseInt(m.group(2))));

    static final Rule<ChatLine> EXP_GAIN = ChatRule.trimmedLine("professions.exp", EXP, (m, l) -> {
        // Profession EXP: 1.12 ended in " EXP]"; 26.3 prints it yellow ("e") where combat EXP is gold ("6").
        boolean profession = m.group(5) != null || Text.firstColour(l.raw()) == 'e';
        return Optional.of(new ExpGain(
                num(m.group(1)),
                m.group(2),
                num(m.group(3)),
                num(m.group(4)),
                m.group(3) + "/" + m.group(4),
                profession));
    });

    /** "Fish Buff: +24% GEM FIND, +12% ITEM FIND (20s)" after eating a Luck / Agility fish. */
    public static final Pattern FISH_BUFF = Pattern.compile("^Fish Buff: (.+?) \\((" + BuffTime.TIME + ")\\)$");

    static final Rule<ChatLine> FISH_BUFF_RULE = ChatRule.trimmed(
            "professions.fish-buff",
            FISH_BUFF,
            m -> new FishBuff(fishBuffKind(m.group(1)), m.group(1), BuffTime.seconds(m.group(2))));

    /** "Luck" (gem / item find) or "Agility" (movement speed / cooldown recovery) from the buff text. */
    public static String fishBuffKind(String buff) {
        String b = buff.toUpperCase(Locale.ROOT);
        if (b.contains("GEM FIND") || b.contains("ITEM FIND")) return "Luck";
        if (b.contains("MOVEMENT") || b.contains("COOLDOWN")) return "Agility";
        return "Other";
    }

    /** The kind of tool a "Pickaxe level N" / "Rod level N" line names: a pickaxe, a fishing tool, or something else. */
    public static ItemKind toolKind(String tool) {
        if (tool.equalsIgnoreCase("Pickaxe")) return ItemKind.PICKAXE;
        if (tool.equalsIgnoreCase("Rod") || tool.equalsIgnoreCase("Spear")) return ItemKind.FISHING_TOOL;
        return ItemKind.OTHER;
    }
}
