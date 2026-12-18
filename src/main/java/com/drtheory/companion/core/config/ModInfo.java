package com.drtheory.companion.core.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** What the mod calls itself: the mod id, the display name, the JSONL schema number and the one mod logger. */
public final class ModInfo {

    public static final String MODID = "drtcompanion";
    public static final String NAME = "DRT Companion"; // Dungeon Realms Theory Companion

    /** Bumped whenever a JSONL row shape changes. 10 = first 26.3 schema (custom_data view + component patch). */
    public static final int SCHEMA = 10;

    public static final Logger LOGGER = LoggerFactory.getLogger(NAME);

    private ModInfo() {}
}
