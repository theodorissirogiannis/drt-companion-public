package com.drtheory.companion.feature.capture.dashboard.api;

import java.util.Map;

/** Where the dashboard's numbers come from: a live run's counters or a finished run's stored row. */
public interface PanelSource {

    /** The counter {@code key} in category {@code cat}. */
    long get(String cat, String key);

    /** The sum of every counter in category {@code cat}. */
    long total(String cat);

    /** Every counter of category {@code cat}. */
    Map<String, Long> map(String cat);
}
