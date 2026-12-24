package com.drtheory.companion.core.text;

import com.drtheory.companion.core.id.Id;
import java.util.List;
import java.util.regex.Pattern;

/**
 * What the registry of line patterns is made of: one {@link Entry} per pattern the mod reads server text with (the chat,
 * dungeon and world rules, the {@code core/text} classifiers). The entries are built where the patterns live
 * ({@code RulePatterns}); the guards and the dump task read them. Minecraft-free.
 */
public final class PatternRegistry {

    private PatternRegistry() {}

    /**
     * One registered pattern.
     *
     * @param key {@code drtcompanion:<module>/<segment>...}, see {@link #key}
     * @param pattern the pattern
     * @param find the pattern is applied with {@code find()} (else {@code matches()})
     * @param examples lines the pattern applies to
     * @param counterExamples lines it does not apply to
     */
    public record Entry(
            String key, Pattern pattern, boolean find, List<String> examples, List<String> counterExamples) {

        public Entry {
            if (!Id.isValid(key)) throw new IllegalArgumentException("bad pattern key: '" + key + "'");
            examples = List.copyOf(examples);
            counterExamples = List.copyOf(counterExamples);
        }

        /** The same entry with its example lines. */
        public Entry withExamples(List<String> yes, List<String> no) {
            return new Entry(key, pattern, find, yes, no);
        }

        /** Whether the pattern applies to the line. */
        public boolean applies(String line) {
            var m = pattern.matcher(line);
            return find ? m.find() : m.matches();
        }
    }

    /**
     * The key of a rule: {@code drtcompanion:<parser>/<id>} where the id's dots become segments and its hyphens
     * underscores (the {@link Id} grammar has neither), and a leading segment equal to the parser name is dropped
     * ({@code dungeon.enter} of the dungeon parser is {@code drtcompanion:dungeon/enter}).
     */
    public static String key(String parser, String ruleId) {
        String id = ruleId.startsWith(parser + ".") ? ruleId.substring(parser.length() + 1) : ruleId;
        return Id.of(parser, id.replace('-', '_').replace('.', '/').split("/", -1))
                .toString();
    }
}
