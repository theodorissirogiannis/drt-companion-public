package com.drtheory.companion.core.chat.parse;

import com.drtheory.companion.core.chat.DrLine;
import com.drtheory.companion.core.domain.event.DomainEvent;
import java.util.Optional;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Constructors for the rules that read a {@link DrLine}. */
final class ChatRule {

    /** The text without colour codes, as the server sent it. */
    static final Function<DrLine, String> CLEAN = DrLine::clean;

    /** The text without colour codes and without the spaces around it. */
    static final Function<DrLine, String> TRIMMED = l -> l.clean().trim();

    private ChatRule() {}

    /** Matches the whole text; the event is built from the match alone. */
    static Rule<DrLine> clean(String id, Pattern p, Function<Matcher, DomainEvent> event) {
        return Rule.of(id, CLEAN, p, (m, l) -> Optional.of(event.apply(m)));
    }

    /** Matches the whole trimmed text; the event is built from the match alone. */
    static Rule<DrLine> trimmed(String id, Pattern p, Function<Matcher, DomainEvent> event) {
        return Rule.of(id, TRIMMED, p, (m, l) -> Optional.of(event.apply(m)));
    }

    /** Matches the whole trimmed text; the event needs the line too. */
    static Rule<DrLine> trimmedLine(String id, Pattern p, Rule.Translator<DrLine> on) {
        return Rule.of(id, TRIMMED, p, on);
    }

    /** Matches the whole text; the event needs the line too. */
    static Rule<DrLine> cleanLine(String id, Pattern p, Rule.Translator<DrLine> on) {
        return Rule.of(id, CLEAN, p, on);
    }
}
