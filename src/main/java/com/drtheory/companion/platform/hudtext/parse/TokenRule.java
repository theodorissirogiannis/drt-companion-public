package com.drtheory.companion.platform.hudtext.parse;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * One named rule of a token reader: it applies to a token when its pattern matches the whole token (if it has one)
 * and its guard holds, and then updates the reader's state. A reader is an ordered list of rules; the first one that
 * applies wins, as in the {@code if / else if} chain it replaced. A rule whose action does nothing says "this token
 * is skipped".
 *
 * @param <S> the reader's state
 * @param id stable name, pinned by the order tests
 * @param pattern what the token must match, or null for a rule that reads the token by its guard alone
 * @param guard extra condition on the state, the token and the match
 * @param action what the rule does with the token
 */
public record TokenRule<S>(String id, Pattern pattern, Guard<S> guard, Action<S> action) {

    /** Extra condition of a rule; {@code m} is the match of its pattern, null for a rule without one. */
    @FunctionalInterface
    public interface Guard<S> {
        boolean test(S state, String token, Matcher m);
    }

    /** What a rule does once it applies; {@code m} as in {@link Guard}. */
    @FunctionalInterface
    public interface Action<S> {
        void run(S state, String token, Matcher m);
    }

    /** The rule that applied to a token and its match. */
    public record Hit<S>(TokenRule<S> rule, Matcher match) {}

    /** A rule on a token pattern. */
    public static <S> TokenRule<S> matching(String id, Pattern pattern, Action<S> action) {
        return new TokenRule<>(id, pattern, (s, t, m) -> true, action);
    }

    /** A rule on a token pattern and a condition that may read the match. */
    public static <S> TokenRule<S> matching(String id, Pattern pattern, Guard<S> guard, Action<S> action) {
        return new TokenRule<>(id, pattern, guard, action);
    }

    /** A rule on a condition of the state and the token. */
    public static <S> TokenRule<S> when(String id, Guard<S> guard, Action<S> action) {
        return new TokenRule<>(id, null, guard, action);
    }

    /** The first rule that applies to the token, or null. */
    public static <S> Hit<S> find(List<TokenRule<S>> rules, S state, String token) {
        for (TokenRule<S> r : rules) {
            Matcher m = null;
            if (r.pattern != null) {
                m = r.pattern.matcher(token);
                if (!m.matches()) continue;
            }
            if (r.guard.test(state, token, m)) return new Hit<>(r, m);
        }
        return null;
    }

    /** Runs the first rule that applies to the token; false when none does. */
    public static <S> boolean first(List<TokenRule<S>> rules, S state, String token) {
        Hit<S> h = find(rules, state, token);
        if (h == null) return false;
        h.rule.action.run(state, token, h.match);
        return true;
    }
}
