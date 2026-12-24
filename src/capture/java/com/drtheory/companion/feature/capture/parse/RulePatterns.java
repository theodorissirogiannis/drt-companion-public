package com.drtheory.companion.feature.capture.parse;

import com.drtheory.companion.core.text.BuffTime;
import com.drtheory.companion.core.text.DrDialogs;
import com.drtheory.companion.core.text.EquipLines;
import com.drtheory.companion.core.text.LineKinds;
import com.drtheory.companion.core.text.PatternRegistry;
import com.drtheory.companion.core.text.PatternRegistry.Entry;
import com.drtheory.companion.core.text.Strip;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * The registry of line patterns: every {@link Rule} of the chat, dungeon and world tables (built from the tables, not
 * listed twice) and the {@code core/text} classifier patterns. The rules that accept any line ({@code (?s).*}, the pure
 * state guards) have no wording to register and are left out. The examples are attached by the tests
 * ({@code patterns/examples.txt}); a test requires every entry to have some.
 */
public final class RulePatterns {

    /** The parser name of the chat table in a key. */
    public static final String CHAT = "chat";

    private static final String DUNGEON = "dungeon";
    private static final String WORLD = "world";
    private static final String TEXT = "text";
    private static final String CATCH_ALL = "(?s).*";

    private static final List<Entry> ALL = build();

    private RulePatterns() {}

    /** The registry key of a chat rule (what a {@code chat_event} row names in {@code src}). */
    public static String chatKey(String ruleId) {
        return PatternRegistry.key(CHAT, ruleId);
    }

    /** Every registered pattern, without examples. */
    public static List<Entry> all() {
        return ALL;
    }

    private static List<Entry> build() {
        List<Entry> out = new ArrayList<>();
        addRules(out, CHAT, ChatRules.ALL);
        addRules(out, DUNGEON, DungeonRules.ALL);
        addRules(out, WORLD, WorldRules.ALL);
        addText(out, "line_kinds", LineKinds.patterns(), false);
        addText(out, "dr_dialogs", DrDialogs.patterns(), true);
        addText(out, "equip_lines", EquipLines.patterns(), false);
        addText(out, "buff_time", BuffTime.patterns(), true);
        addText(out, "strip", Strip.patterns(), true);
        return List.copyOf(out);
    }

    private static <C> void addRules(List<Entry> out, String parser, List<Rule<C>> rules) {
        for (Rule<C> r : rules) {
            if (!r.pattern().pattern().equals(CATCH_ALL))
                out.add(new Entry(PatternRegistry.key(parser, r.id()), r.pattern(), r.find(), List.of(), List.of()));
        }
    }

    /** The classifier patterns of a {@code core/text} class; {@code find} says how the class applies them. */
    private static void addText(List<Entry> out, String cls, Map<String, Pattern> patterns, boolean find) {
        patterns.forEach((name, p) ->
                out.add(new Entry(PatternRegistry.key(TEXT, cls + "." + name), p, find, List.of(), List.of())));
    }
}
