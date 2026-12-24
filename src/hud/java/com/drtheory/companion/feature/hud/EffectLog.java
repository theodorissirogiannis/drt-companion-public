package com.drtheory.companion.feature.hud;

import com.drtheory.companion.core.io.Json;
import com.drtheory.companion.platform.hudtext.DrHudText;
import com.drtheory.companion.platform.session.Session;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Status effects from DR's glyph HUD (2026-11) → events.jsonl and the run counters. DR no longer prints buffs / debuffs
 * like slowness or trial omen anywhere else, so the icons are the record:
 *   {"event":"chat_event","kind":"status_effect","target":"self","effect":"slowness","value":"3"}            on appearance
 *   {"event":"chat_event","kind":"status_effect_end","target":"self","effect":"slowness","durationMs":3000}  on removal
 * target = "self" (the player's status row) or "mob" with the mob's name (nameplate / enemy card).
 * Counters: effects.self.<effect>, effects.mob.<effect>.
 */
public final class EffectLog {

    /** target key ("self" / "mob:<entity id>") → effect → first seen. */
    private static final Map<String, Map<String, Long>> ACTIVE = new HashMap<>();
    /** Mob targets not refreshed for this long are considered gone (their effects end silently). */
    private static final long MOB_STALE_MS = 10000L;

    private static final Map<String, Long> LAST_SEEN = new HashMap<>();

    /** On disconnect: the effects seen on the world that was left are forgotten (no end row is written for them). */
    public static void reset() {
        ACTIVE.clear();
        LAST_SEEN.clear();
    }

    /** The full set of effects currently shown for one target (call every frame / update for it). */
    public static void seen(String key, String mobName, List<DrHudText.Effect> now) {
        long t = System.currentTimeMillis();
        LAST_SEEN.put(key, t);
        Map<String, Long> act = ACTIVE.computeIfAbsent(key, k -> new HashMap<String, Long>());
        Set<String> names = new HashSet<>();
        String target = key.equals("self") ? "self" : "mob";
        for (DrHudText.Effect e : now) {
            names.add(e.name);
            if (act.containsKey(e.name)) continue;
            act.put(e.name, t);
            Session.count("effects", target + "." + e.name, 1);
            write(row("status_effect", target, mobName, e.name).put("value", e.value()));
        }
        for (Iterator<Map.Entry<String, Long>> it = act.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<String, Long> en = it.next();
            if (names.contains(en.getKey())) continue;
            write(row("status_effect_end", target, mobName, en.getKey()).put("durationMs", t - en.getValue()));
            it.remove();
        }
        // Forget mobs that went away.
        for (Iterator<Map.Entry<String, Long>> it = LAST_SEEN.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<String, Long> en = it.next();
            if (!en.getKey().equals("self") && t - en.getValue() > MOB_STALE_MS) {
                ACTIVE.remove(en.getKey());
                it.remove();
            }
        }
    }

    private static Json row(String kind, String target, String mobName, String effect) {
        Json j = Session.baseRow("chat_event").put("kind", kind).put("target", target);
        if (mobName != null) j.put("mob", mobName);
        return j.put("effect", effect);
    }

    private static void write(Json j) {
        if (Session.capturing() && Session.eventsWriter() != null)
            Session.eventsWriter().write(j.toString());
    }

    private EffectLog() {}
}
