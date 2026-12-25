package com.drtheory.companion.feature.uihost;

import com.drtheory.companion.api.v0.ui.UiAnchor;
import com.drtheory.companion.api.v0.ui.UiLayout;
import com.drtheory.companion.core.config.CompanionConfig;
import com.drtheory.companion.core.config.MiniMapLayout;
import com.drtheory.companion.ui.Fit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * The standard host's layout store: the player's offset, scale and visibility mode of every HUD element and contribution,
 * kept in the config section {@code hud_offsets} ({@code <id>.x}, {@code <id>.y}, {@code <id>.scale}, {@code <id>.chatOnly},
 * the unchecked-offset marker {@code <id>.settle} and the minimap's {@code minimap.legacyAnchor}). Each value is read from the
 * config once and written when it changes. The element ids of the official legacy HUD are known up front, so the editor
 * lists them in a stable order; any other id joins when it is first named.
 */
final class HudLayoutStore implements UiLayout {

    static final String CAT = "hud_offsets";
    static final String SETTLE = ".settle";
    static final String LEGACY_ANCHOR = "minimap.legacyAnchor";
    private static final String MINIMAP = "minimap";

    /** The legacy elements the core draws, in the order the editor lists them. */
    static final List<String> LEGACY = List.of(
            "stats",
            "player",
            "buffs",
            "profession",
            "elites",
            "target",
            "party",
            "objectives",
            "dps",
            "crossbow",
            "armor",
            "slots67",
            "slots89",
            "trinkets",
            "quests",
            "potions",
            "mount",
            "durability",
            "weapon",
            "pouch",
            "abilities",
            "ready",
            "food",
            "chat",
            "drtChat",
            "expChat",
            "dmgChat",
            "guildChat",
            "partyChat",
            "messagesChat",
            "minimap");

    private static final class El {
        final String id;
        int x, y, w, h;
        @Nullable
        Integer dx, dy, pct, mode;

        El(String id) {
            this.id = id;
        }
    }

    private final Map<String, El> elements = new LinkedHashMap<>();
    private boolean editing;

    HudLayoutStore() {
        for (String id : LEGACY) elements.put(id, new El(id));
    }

    private El el(String id) {
        return elements.computeIfAbsent(id, El::new);
    }

    @Override
    public int dx(String id) {
        El e = el(id);
        if (e.dx == null) e.dx = CompanionConfig.getInt(CAT, id + ".x", 0);
        return e.dx;
    }

    @Override
    public int dy(String id) {
        El e = el(id);
        if (e.dy == null) e.dy = CompanionConfig.getInt(CAT, id + ".y", 0);
        return e.dy;
    }

    @Override
    public int pct(String id) {
        El e = el(id);
        if (e.pct == null) e.pct = CompanionConfig.getInt(CAT, id + ".scale", 100);
        return e.pct;
    }

    @Override
    public int mode(String id) {
        El e = el(id);
        if (e.mode == null) e.mode = CompanionConfig.getInt(CAT, id + ".chatOnly", ALWAYS);
        return e.mode;
    }

    @Override
    public void move(String id, int dx, int dy, boolean persist) {
        El e = el(id);
        e.dx = dx;
        e.dy = dy;
        if (persist) CompanionConfig.setInts(CAT, id + ".x", dx, id + ".y", dy);
    }

    /** Remembers where a contribution was moved to ({@code UiHost.move}): edge and offset, next to the legacy offsets. World anchors are not kept. */
    void saveAnchor(String id, UiAnchor a) {
        if (a.world() != null) return;
        CompanionConfig.setString(CAT, id + ".edge", a.edge().name());
        CompanionConfig.setInts(CAT, id + ".ax", a.dx(), id + ".ay", a.dy());
    }

    /** The anchor {@link #saveAnchor} stored, or null when the contribution was never moved (or the stored edge is unknown). */
    @Nullable
    UiAnchor loadAnchor(String id) {
        String edge = CompanionConfig.getString(CAT, id + ".edge", "");
        if (edge.isEmpty()) return null;
        try {
            return new UiAnchor(
                    UiAnchor.Edge.valueOf(edge),
                    CompanionConfig.getInt(CAT, id + ".ax", 0),
                    CompanionConfig.getInt(CAT, id + ".ay", 0));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    @Override
    public void resize(String id, int pct) {
        El e = el(id);
        e.pct = Math.max(50, Math.min(200, pct));
        CompanionConfig.setInt(CAT, id + ".scale", e.pct);
    }

    @Override
    public void setMode(String id, int mode) {
        El e = el(id);
        e.mode = mode == CHAT || mode == PREVIEW ? mode : ALWAYS;
        CompanionConfig.setInt(CAT, id + ".chatOnly", e.mode);
    }

    @Override
    public void reportBounds(String id, int x, int y, int w, int h) {
        El e = el(id);
        e.x = x;
        e.y = y;
        e.w = w;
        e.h = h;
    }

    @Override
    public int @Nullable [] bounds(String id) {
        El e = elements.get(id);
        return e == null || e.w <= 0 ? null : new int[] {e.x, e.y, e.w, e.h};
    }

    @Override
    public List<String> ids() {
        return new ArrayList<>(elements.keySet());
    }

    private int sw(El e) {
        return Math.round(e.w * pct(e.id) / 100F);
    }

    private int sh(El e) {
        return Math.round(e.h * pct(e.id) / 100F);
    }

    private int lift(El e, int guiHeight) {
        return e.w > 0 ? Fit.fit(e.y + dy(e.id), sh(e), guiHeight) : 0;
    }

    private int liftX(El e, int guiWidth) {
        return e.w > 0 ? Fit.fitX(e.x + dx(e.id), sw(e), guiWidth) : 0;
    }

    @Override
    public int @Nullable [] screenRect(String id, int guiWidth, int guiHeight) {
        El e = elements.get(id);
        if (e == null || e.w <= 0) return null;
        return new int[] {e.x + dx(id) + liftX(e, guiWidth), e.y + dy(id) + lift(e, guiHeight), sw(e), sh(e)};
    }

    @Override
    public boolean editing() {
        return editing;
    }

    @Override
    public void setEditing(boolean on) {
        editing = on;
    }

    @Override
    public void settle(String id, int guiWidth, int guiHeight) {
        El e = elements.get(id);
        if (e == null || !CompanionConfig.hasKey(CAT, id + SETTLE) || e.w <= 0) return;
        e.dx = dx(id) + liftX(e, guiWidth);
        e.dy = dy(id) + lift(e, guiHeight);
        CompanionConfig.setIntsRemoving(CAT, id + ".x", e.dx, id + ".y", e.dy, id + SETTLE);
    }

    /** Calls of {@link #settleLegacyAnchor} the run stats panel may still be missing before the old spot is taken to be the corner. */
    static final int LEGACY_WAIT_CALLS = 180;

    private int legacyCalls;

    /** Whether the minimap's saved offset is still relative to the old default spot (config version 1 and older). */
    boolean legacyAnchorPending() {
        return CompanionConfig.hasKey(CAT, LEGACY_ANCHOR) && CompanionConfig.getInt(CAT, LEGACY_ANCHOR, 0) == 1;
    }

    /**
     * The one-off step behind config version 2: a saved minimap offset was relative to the old default spot, which sat below the
     * run stats panel when that reached into the minimap's column. Once both elements have bounds the offset gets the old spot's
     * distance below the corner added, in one write, so the minimap stays where it was. When the panel is not drawn within
     * {@link #LEGACY_WAIT_CALLS} calls (a few seconds of frames) the old spot was the corner and the offset stays as it is. Either
     * way the marker is cleared and the step never runs again. The host calls it once per HUD frame.
     */
    void settleLegacyAnchor(int guiWidth, int guiHeight, int margin) {
        if (!legacyAnchorPending()) return;
        El mini = elements.get(MINIMAP);
        if (mini == null || mini.w <= 0) return;
        int[] stats = screenRect("stats", guiWidth, guiHeight);
        if (stats == null && ++legacyCalls < LEGACY_WAIT_CALLS) return;
        int shift = stats == null
                ? 0
                : MiniMapLayout.legacyShiftY(
                        guiWidth,
                        guiHeight,
                        margin,
                        pct(MINIMAP) / 100F,
                        mini.w,
                        mini.h,
                        stats[0] + stats[2],
                        stats[1] + stats[3]);
        mini.dy = dy(MINIMAP) + shift;
        CompanionConfig.setInts(CAT, MINIMAP + ".y", mini.dy, LEGACY_ANCHOR, 0);
    }
}
