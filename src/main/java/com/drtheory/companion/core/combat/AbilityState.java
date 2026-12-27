package com.drtheory.companion.core.combat;

import com.drtheory.companion.core.skills.ClassAbilities;
import com.drtheory.companion.core.text.LineKinds;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import org.jspecify.annotations.Nullable;

/**
 * Which class abilities are running, from the chat: "has activated" starts one, "has worn off" ends it, and Death's Grasp (no
 * worn-off line) ends with its ✾ explosion inside the blast window, or at the window's end. Times are epoch ms passed in. An
 * ability keeps running across a world change; only a disconnect clears it ({@code SharedAbilities}). Pure.
 */
public final class AbilityState {

    private static final class Run {
        long at = -1, end = -1, endedAt = -1;
    }

    private final Map<String, Run> runs = new HashMap<>();
    private @Nullable String last;

    /** {@code ability} started at {@code now} (any spelling; one DR announces but the table does not know runs 30 s). */
    public void activated(String ability, long now) {
        String name = ClassAbilities.canonical(ability);
        ClassAbilities.Ability a = ClassAbilities.of(name);
        Run r = runs.computeIfAbsent(name, k -> new Run());
        r.at = now;
        r.end = now + (a != null ? a.windowMs() : ClassAbilities.UNKNOWN_ACTIVE_MS);
        r.endedAt = -1;
        last = name;
    }

    /**
     * The one reader of a chat line: {@code me}'s ability activated or worn off, or a ✾ combat line (Death's Grasp's explosion);
     * returns what the line said about an ability, null for any other line.
     */
    public ClassAbilities.@Nullable Line chatLine(String clean, @Nullable String me, long now) {
        combatLine(clean, now);
        ClassAbilities.Line l = ClassAbilities.parse(clean, me);
        if (l == null) return null;
        if (l.kind() == ClassAbilities.Kind.ACTIVATED) activated(l.name(), now);
        else if (l.kind() == ClassAbilities.Kind.WORN_OFF) wornOff(l.name(), now);
        return l;
    }

    /** {@code ability} wore off at {@code now}. */
    public void wornOff(String ability, long now) {
        Run r = runs.computeIfAbsent(ClassAbilities.canonical(ability), k -> new Run());
        r.endedAt = now;
        if (r.at >= 0) r.end = Math.min(r.end, now);
    }

    /** A combat line: a ✾ hit inside Death's Grasp's blast window is its explosion and ends it. */
    public void combatLine(String clean, long now) {
        if (!inBlastWindow(ClassAbilities.DEATHS_GRASP.name(), now)) return;
        Run r = runs.get(ClassAbilities.DEATHS_GRASP.name());
        if (r == null || now >= r.end) return;
        Matcher out = LineKinds.COMBAT_OUT.matcher(clean.trim());
        if (out.matches() && "✾".equals(out.group(2))) {
            r.end = now;
            r.endedAt = now;
        }
    }

    /** Whether {@code ability} runs at {@code now}. */
    public boolean isActive(String ability, long now) {
        Run r = runs.get(ClassAbilities.canonical(ability));
        return r != null && r.at >= 0 && now >= r.at && now < r.end;
    }

    /** When the running {@code ability} started, -1 when it does not run at {@code now}. */
    public long activeSince(String ability, long now) {
        return isActive(ability, now) ? runs.get(ClassAbilities.canonical(ability)).at : -1;
    }

    /** When {@code ability} was last activated, -1 never (kept after it ended). */
    public long startedAt(String ability) {
        Run r = runs.get(ClassAbilities.canonical(ability));
        return r == null ? -1 : r.at;
    }

    /** When the running or last run of {@code ability} ends or ended (-1 never started). */
    public long endsAt(String ability) {
        Run r = runs.get(ClassAbilities.canonical(ability));
        return r == null || r.at < 0 ? -1 : r.end;
    }

    /** When {@code ability} last wore off or was cut short by its explosion, -1 when it has not since its last start. */
    public long endedAt(String ability) {
        Run r = runs.get(ClassAbilities.canonical(ability));
        return r == null ? -1 : r.endedAt;
    }

    /** Whether any ability runs at {@code now}. */
    public boolean anyActive(long now) {
        for (String name : runs.keySet()) if (isActive(name, now)) return true;
        return false;
    }

    /** The ability activated last, null before any. */
    public @Nullable String lastActivated() {
        return last;
    }

    /**
     * Whether {@code now} is inside the explosion window of {@code ability}'s last activation (Death's Grasp: 4.5 to 7 s after
     * it, whether or not the explosion has come): the ✾ hits in it are the ability's.
     */
    public boolean inBlastWindow(String ability, long now) {
        ClassAbilities.Ability a = ClassAbilities.of(ability);
        long at = startedAt(ability);
        if (a == null || !a.hasBlast() || at < 0) return false;
        long since = now - at;
        return since >= a.blastFromMs() && since <= a.blastToMs();
    }

    /** Forgets everything (a disconnect). */
    public void clear() {
        runs.clear();
        last = null;
    }
}
