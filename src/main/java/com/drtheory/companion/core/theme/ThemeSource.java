package com.drtheory.companion.core.theme;

/**
 * The text of one theme file and where it came from (for the warning when it is broken).
 *
 * @param origin a file name or resource path
 * @param text the JSON text
 */
public record ThemeSource(String origin, String text) {}
