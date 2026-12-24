package com.drtheory.companion.feature.dungeon;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The T5 helper's state machine (no Minecraft types): it is fed the boss chat lines ({@code <Boss>: <Ability>}), a
 * {@link Scene} of what the client sees (entity counts, boss nameplate glyphs, the golden weapons of a Cyclone) and the
 * clock, and says which warning lines are active. {@link #update} returns the kinds that became active in that call, so the
 * caller plays a sound once per appearance.
 */
public final class T5Helper {

    /** The four warnings, in the order their lines are shown. */
    public enum Kind {
        GLACIALS,
        CRYSTALS,
        RAMPAGE,
        CYCLONE
    }

    /** What the Cyclone line asks of the player; {@code RUN_AWAY} is the collapse of the weapons, which is not produced yet. */
    public enum Phase {
        STAY_STILL,
        RUN_AWAY
    }

    /** One boss as the client sees it: in range, the private-use code points on its nameplate and the golden weapons around it. */
    public record Boss(boolean present, Set<Integer> glyphs, int weapons) {
        public static final Boss ABSENT = new Boss(false, Set.of(), 0);
    }

    /** What the client sees now; {@code bosses} is keyed by {@link #CHAOS}, {@link #CARNAGE}, {@link #ATZEIL} and {@link #WATCHER}. */
    public record Scene(int glacials, int crystals, Map<String, Boss> bosses) {
        public static final Scene EMPTY = new Scene(0, 0, Map.of());

        Boss boss(String key) {
            return bosses.getOrDefault(key, Boss.ABSENT);
        }
    }

    /** One line to show. */
    public record Line(Kind kind, String text) {}

    public static final String CHAOS = "chaos", CARNAGE = "carnage", ATZEIL = "atzeil", WATCHER = "watcher";

    /** The nameplate glyph shown while a Rampage lasts. */
    public static final int RAMPAGE_GLYPH = 0xF307;

    static final long RAMPAGE_GLYPH_WINDOW_MS = 3_000, FALLBACK_MS = 6_000, CAP_MS = 10_000;
    /**
     * Rampage without its nameplate icon ends this long after the chat line: the owner's run (2026-12-23) showed the icon
     * 0.9 s after the line for 4.2 s.
     */
    static final long RAMPAGE_FALLBACK_MS = 5_500;
    /**
     * "Run away" this long after the Cyclone weapons appear: in the owner's run they stood in a ring for 1.4 s, spun until
     * 3.4 s, collapsed to the middle from 3.5 s and were gone at 4.2 s.
     */
    static final long RUN_AWAY_AFTER_MS = 3_000;

    private static final Pattern LINE = Pattern.compile("^([^:]{3,60}): (.{1,80})$");

    private int glacials;
    private int crystals;
    private boolean imprisoned;
    private boolean atzeilNear;
    private boolean watcherNear;
    private boolean crystalsSeen;

    private long rampageAt = -1;
    private String rampageBoss = "";
    private boolean rampageGlyphSeen;
    private long cycloneAt = -1;
    private String cycloneBoss = "";
    private boolean weaponsSeen;
    private long weaponsAt = -1;
    private boolean runAwayStarted;
    private Phase cyclone = Phase.STAY_STILL;

    private final Set<Kind> active = EnumSet.noneOf(Kind.class);

    /** The boss key a chat or entity name belongs to ({@code contains}, case-insensitive), or null. */
    public static String bossKey(String name) {
        if (name == null) return null;
        String n = name.toLowerCase(Locale.ROOT);
        // A boss's adds carry its name in the possessive ("Harbinger of Chaos's Bodyguard", "Atzeil's Reflection").
        if (n.contains("'s ") || n.contains("’s ")) return null;
        if (n.contains("harbinger of chaos")) return CHAOS;
        if (n.contains("harbinger of carnage")) return CARNAGE;
        if (n.contains("atzeil")) return ATZEIL;
        if (n.contains("void watcher")) return WATCHER;
        return null;
    }

    /** Takes one chat line (colour codes removed) at {@code now} (milliseconds). */
    public void onChat(String clean, long now) {
        if (clean == null) return;
        String text = clean.strip();
        if (text.startsWith("Dungeon Modifiers:") || text.startsWith("Dungeon Complete!")) {
            reset();
            return;
        }
        Matcher m = LINE.matcher(text);
        if (!m.matches()) return;
        String boss = bossKey(m.group(1));
        if (boss == null) return;
        String ability = m.group(2).strip().replaceAll("[.!]+$", "");
        switch (ability.toLowerCase(Locale.ROOT)) {
            case "rampage" -> {
                rampageAt = now;
                rampageBoss = boss;
                rampageGlyphSeen = false;
            }
            case "cyclone" -> {
                cycloneAt = now;
                weaponsAt = -1;
                cycloneBoss = boss;
                weaponsSeen = false;
                cyclone = Phase.STAY_STILL;
            }
            case "imprison" -> {
                if (ATZEIL.equals(boss)) imprisoned = true;
            }
            default -> {}
        }
    }

    /** Takes what the client sees at {@code now}; returns the kinds that became active since the last call. */
    public List<Kind> update(Scene scene, long now) {
        glacials = scene.glacials();
        crystals = scene.crystals();
        atzeilNear = scene.boss(ATZEIL).present();
        watcherNear = scene.boss(WATCHER).present();
        if (crystals > 0) crystalsSeen = true;
        else if (crystalsSeen) {
            crystalsSeen = false;
            imprisoned = false;
        }
        if (rampageAt >= 0) updateRampage(scene.boss(rampageBoss), now);
        if (cycloneAt >= 0) updateCyclone(scene.boss(cycloneBoss), now);
        Set<Kind> now2 = EnumSet.noneOf(Kind.class);
        for (Line l : lines()) now2.add(l.kind());
        List<Kind> appeared = new ArrayList<>();
        for (Kind k : now2) if (!active.contains(k)) appeared.add(k);
        // "Run away" is a new warning on the same line: it sounds again.
        if (runAwayStarted && now2.contains(Kind.CYCLONE) && !appeared.contains(Kind.CYCLONE))
            appeared.add(Kind.CYCLONE);
        runAwayStarted = false;
        active.clear();
        active.addAll(now2);
        return appeared;
    }

    private void updateRampage(Boss boss, long now) {
        long elapsed = now - rampageAt;
        boolean glyph = boss.glyphs().contains(RAMPAGE_GLYPH);
        if (glyph && !rampageGlyphSeen && elapsed <= RAMPAGE_GLYPH_WINDOW_MS) rampageGlyphSeen = true;
        boolean over = elapsed >= CAP_MS || (rampageGlyphSeen ? !glyph : elapsed >= RAMPAGE_FALLBACK_MS);
        if (over) rampageAt = -1;
    }

    private void updateCyclone(Boss boss, long now) {
        long elapsed = now - cycloneAt;
        if (boss.weapons() > 0 && !weaponsSeen) {
            weaponsSeen = true;
            weaponsAt = now;
        }
        if (weaponsSeen && cyclone == Phase.STAY_STILL && now - weaponsAt >= RUN_AWAY_AFTER_MS) {
            cyclone = Phase.RUN_AWAY;
            runAwayStarted = true;
        }
        boolean over = elapsed >= CAP_MS || (weaponsSeen ? boss.weapons() == 0 : elapsed >= FALLBACK_MS);
        if (over) cycloneAt = -1;
    }

    /** The phase the Cyclone line is in. */
    public Phase cyclonePhase() {
        return cyclone;
    }

    /** The lines to show now, in {@link Kind} order. */
    public List<Line> lines() {
        List<Line> out = new ArrayList<>();
        if (glacials > 0)
            out.add(new Line(Kind.GLACIALS, "Kill " + glacials + (glacials == 1 ? " glacial" : " glacials")));
        if (crystals > 0) out.add(new Line(Kind.CRYSTALS, crystalText()));
        if (rampageAt >= 0) out.add(new Line(Kind.RAMPAGE, "Stay still: Rampage"));
        if (cycloneAt >= 0)
            out.add(new Line(Kind.CYCLONE, cyclone == Phase.RUN_AWAY ? "Run away: Cyclone" : "Stay still: Cyclone"));
        return out;
    }

    private String crystalText() {
        String n = crystals + (crystals == 1 ? " crystal" : " crystals");
        if (imprisoned || atzeilNear) return "Imprison: break " + n;
        if (watcherNear) return "Healing: " + n;
        return n + " remaining";
    }

    /** Forgets everything (disconnect, a new or finished run). */
    public void reset() {
        glacials = 0;
        crystals = 0;
        imprisoned = false;
        atzeilNear = false;
        watcherNear = false;
        crystalsSeen = false;
        rampageAt = -1;
        cycloneAt = -1;
        rampageBoss = "";
        cycloneBoss = "";
        rampageGlyphSeen = false;
        weaponsSeen = false;
        weaponsAt = -1;
        runAwayStarted = false;
        cyclone = Phase.STAY_STILL;
        active.clear();
    }
}
