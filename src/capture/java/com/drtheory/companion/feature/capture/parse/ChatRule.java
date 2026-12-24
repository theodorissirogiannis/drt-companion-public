package com.drtheory.companion.feature.capture.parse;

import com.drtheory.companion.core.domain.event.DomainEvent;
import com.drtheory.companion.platform.input.ChatLine;
import java.util.Optional;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Constructors for the rules that read a {@link ChatLine}. */
final class ChatRule {

    /** The text without colour codes, as the server sent it. */
    static final Function<ChatLine, String> CLEAN = ChatLine::clean;

    /** The text without colour codes and without the spaces around it. */
    static final Function<ChatLine, String> TRIMMED = l -> l.clean().trim();

    private ChatRule() {}

    /** Matches the whole text; the event is built from the match alone. */
    static Rule<ChatLine> clean(String id, Pattern p, Function<Matcher, DomainEvent> event) {
        return Rule.of(id, CLEAN, p, (m, l) -> Optional.of(event.apply(m)));
    }

    /** Matches the whole trimmed text; the event is built from the match alone. */
    static Rule<ChatLine> trimmed(String id, Pattern p, Function<Matcher, DomainEvent> event) {
        return Rule.of(id, TRIMMED, p, (m, l) -> Optional.of(event.apply(m)));
    }

    /** Matches the whole trimmed text; the event needs the line too. */
    static Rule<ChatLine> trimmedLine(String id, Pattern p, Rule.Translator<ChatLine> on) {
        return Rule.of(id, TRIMMED, p, on);
    }

    /** Matches the whole text; the event needs the line too. */
    static Rule<ChatLine> cleanLine(String id, Pattern p, Rule.Translator<ChatLine> on) {
        return Rule.of(id, CLEAN, p, on);
    }
}
