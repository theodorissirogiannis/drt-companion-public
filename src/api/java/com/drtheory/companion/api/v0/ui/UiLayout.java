package com.drtheory.companion.api.v0.ui;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * Where the player put things on the HUD, kept by the {@link UiHost} (the standard host persists it in the config section
 * {@code hud_offsets}: {@code <id>.x}, {@code <id>.y}, {@code <id>.scale}, {@code <id>.chatOnly}). An element is named by a plain
 * string: a contribution's {@code Id.toString()}, or the id of a legacy HUD element the core draws itself ({@code "stats"}).
 * The values are the player's: an offset in GUI pixels from the element's default place, a scale in percent (50-200) and a
 * visibility mode. A legacy element reports where it drew with {@link #reportBounds}; the layout editor lists every element
 * with bounds. Experimental (API v0).
 */
public interface UiLayout {

    /** Visibility modes: always shown. */
    int ALWAYS = 0;
    /** Shown only while the chat (or the layout editor) is open. */
    int CHAT = 1;
    /** Always shown, filled with sample data so its place can be checked. */
    int PREVIEW = 2;

    /** Offset from the default place, GUI pixels. */
    int dx(String id);

    int dy(String id);

    /** Scale in percent (50-200, default 100). */
    int pct(String id);

    /** One of {@link #ALWAYS}, {@link #CHAT}, {@link #PREVIEW}. */
    int mode(String id);

    /** Sets the offset; {@code persist} also writes it (a live drag keeps it in memory until the release). */
    void move(String id, int dx, int dy, boolean persist);

    /** Sets the scale (clamped to 50-200) and writes it. */
    void resize(String id, int pct);

    /** Sets the visibility mode and writes it. */
    void setMode(String id, int mode);

    /** Where the element drew this frame, before its offset and scale: {@code x, y, w, h}. */
    void reportBounds(String id, int x, int y, int w, int h);

    /** The last reported bounds ({@code x, y, w, h}), or null when none were reported. */
    int @Nullable [] bounds(String id);

    /** Every element id the layout knows (reported or stored), in a stable order. */
    List<String> ids();

    /**
     * The element's rectangle on a screen of {@code guiWidth x guiHeight}: {@code x, y, w, h} after offset, scale and the shift
     * that keeps it on screen; null while it has no bounds.
     */
    int @Nullable [] screenRect(String id, int guiWidth, int guiHeight);

    /** Whether the layout editor is open (legacy elements then draw with sample data under a screen). */
    boolean editing();

    void setEditing(boolean on);

    /**
     * The first draw of an element whose saved offset is marked unchecked ({@code <id>.settle}): the shift that keeps it on
     * screen is added to the offset and the marker cleared. A no-op for any other element.
     */
    void settle(String id, int guiWidth, int guiHeight);
}
