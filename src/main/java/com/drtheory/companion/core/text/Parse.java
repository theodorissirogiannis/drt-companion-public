package com.drtheory.companion.core.text;

import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;

/** Reads a number or an enum constant out of text that may be anything (a config value, a saved file): empty when it is not one. */
public final class Parse {

    public static OptionalInt intOf(String s) {
        try {
            return OptionalInt.of(Integer.parseInt(s));
        } catch (NumberFormatException ignored) {
            return OptionalInt.empty(); // not a number
        }
    }

    public static OptionalLong longOf(String s) {
        try {
            return OptionalLong.of(Long.parseLong(s));
        } catch (NumberFormatException ignored) {
            return OptionalLong.empty(); // not a number
        }
    }

    public static <E extends Enum<E>> Optional<E> enumOf(Class<E> type, String name) {
        try {
            return Optional.of(Enum.valueOf(type, name));
        } catch (IllegalArgumentException | NullPointerException ignored) {
            return Optional.empty(); // no such constant
        }
    }

    private Parse() {}
}
