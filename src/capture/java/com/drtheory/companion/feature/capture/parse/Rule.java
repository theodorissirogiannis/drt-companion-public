package com.drtheory.companion.feature.capture.parse;

import com.drtheory.companion.core.domain.event.DomainEvent;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * One named rule of a line parser: it applies to a line when its pattern matches the text it reads and its guard
 * holds, and then turns the match into a {@link DomainEvent} (or none: the line is recognised but says nothing). A
 * parser is an ordered list of rules; the first one that applies wins, as in the {@code else if} chain it replaced.
 *
 * @param <C> what a rule sees of a line (the chat line, or the dungeon / world line with its tracker state)
 * @param id stable name, pinned by the order tests
 * @param text the part of the line the pattern reads
 * @param find {@code find()} instead of {@code matches()}
 * @param guard extra condition on the line or the tracker state
 * @param disposition what the tracker does after the rule applied
 * @param on the translator
 */
public record Rule<C>(
        String id,
        Function<C, String> text,
        Pattern pattern,
        boolean find,
        Predicate<C> guard,
        Disposition disposition,
        Translator<C> on) {

    /** What happens to the line after a rule applied. */
    public enum Disposition {
        /** The line is used up: the chain stops and later handlers do not see it. */
        CONSUME,
        /** The chain stops but later handlers still get the line. */
        PASS_ON,
        /** The event is applied and the next rule is tried (state bookkeeping that every later line needs). */
        CONTINUE
    }

    /** Reads a match; an empty result means "recognised, nothing to record". */
    @FunctionalInterface
    public interface Translator<C> {
        Optional<DomainEvent> translate(Matcher m, C line);
    }

    /** A rule that consumes the line, reading it whole with {@code matches()}. */
    public static <C> Rule<C> of(String id, Function<C, String> text, Pattern pattern, Translator<C> on) {
        return new Rule<>(id, text, pattern, false, c -> true, Disposition.CONSUME, on);
    }

    public Rule<C> finding() {
        return new Rule<>(id, text, pattern, true, guard, disposition, on);
    }

    public Rule<C> when(Predicate<C> condition) {
        return new Rule<>(id, text, pattern, find, condition, disposition, on);
    }

    public Rule<C> then(Disposition next) {
        return new Rule<>(id, text, pattern, find, guard, next, on);
    }

    /** The matcher when the rule applies to the line, else null. */
    public Matcher match(C line) {
        Matcher m = pattern.matcher(text.apply(line));
        return (find ? m.find() : m.matches()) && guard.test(line) ? m : null;
    }

    /** The event the line means under this rule, given the matcher from {@link #match}. */
    public Optional<DomainEvent> translate(Matcher m, C line) {
        return on.translate(m, line);
    }
}
