package com.drtheory.companion.feature.capture;

import java.util.Locale;

/** The run HUD's title (pure): the run's name in capitals when it has one ("BANDIT TROVE #1"), else "RUN #n". */
public final class RunTitle {

    public static String of(String name, int number) {
        if (name == null || name.isBlank()) return "RUN #" + number;
        return name.trim().replaceAll("\\s+", " ").toUpperCase(Locale.ROOT);
    }

    private RunTitle() {}
}
