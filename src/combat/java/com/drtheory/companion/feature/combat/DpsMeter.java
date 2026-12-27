package com.drtheory.companion.feature.combat;

import com.drtheory.companion.core.combat.FightClock;
import com.drtheory.companion.core.combat.HitSample;
import com.drtheory.companion.core.config.Setting;
import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.core.domain.RiftTitan;
import com.drtheory.companion.core.text.LineKinds;
import com.drtheory.companion.hud.chat.ChatFeed;
import com.drtheory.companion.platform.session.Session;
import com.drtheory.companion.ui.CoreTokens;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import org.jspecify.annotations.Nullable;

/**
 * DPS meters from DR's damage chat lines (2026-11):
 *   outgoing  "611 DMG -> Friendly Bandit [0 HP]"   "1333 ✦DMG -> Player26 [7864 HP]" (✦ crit)
 *             "8 DMG (Thorns) -> Player26 [5944 HP]"   "218 DMG (Reflect) -> Player26 [21972 HP]"
 *   incoming  "-5 HP (Friendly Bandit) [25235 HP]"   "-15 ✦HP (Player26) [24803 HP]"
 *             "-12 HP (Friendly Bandit's Thorns) [25223 HP]"   "-242 HP (Player26's Reflect) [24998 HP]"
 * PvP when the other side is a player in the tab list, else PvE. Four meters — PvE out / in, PvP out / in — each with
 * the fight's DPS (its total over its length, recomputed only when a hit lands, so it never changes between hits or
 * out of combat), the fight's total and its biggest hit; a fight ends 10 s after its last hit or heal and its line stays
 * dimmed until the region tab turns to a safe zone or a new fight starts. Each meter has its own switch. Totals go to the
 * run counters (damage.pveOut …). Movable ("DPS meters"), toggle in settings.
 * Each hit is also a line in the DMG chat section (ChatFeed), with DR's combat notices ("* CRIT *", "* TARGET
 * POISONED *", "* OPPONENT DODGED (X) *"):
 *   "▶ 611 → Friendly Bandit [0 HP]"   "▶ 1,333 ✦ → Player26 [7,864 HP] PvP"   "◀ 242 ← Player26's Reflect [24,998 HP]"
 */
public final class DpsMeter {

    private static final Pattern OUT = LineKinds.COMBAT_OUT;
    private static final Pattern IN = LineKinds.COMBAT_IN;
    /** "+212 HP (Life Steal) [26 Overhealth]": a heal, from life steal, regeneration ("Healing"), an ally's ability or a potion. */
    private static final Pattern HEAL = LineKinds.COMBAT_HEAL;

    /** A fight ends this long after its last hit or heal ({@link FightClock}); its line stays dimmed until {@link Meter#shown}. */
    public static final long FIGHT_GAP = FightClock.GAP;

    /** The region tab's zone icon on the last tick it was read, and when it last turned to {@code safe} (0 = not since the reset). */
    private static @Nullable String zone;

    private static long safeAt;

    static final class Meter {
        final String key, label;
        final int colour;
        final Setting<Boolean> on;
        final ArrayDeque<long[]> hits = new ArrayDeque<>(); // {time, amount}
        /** The fight's hit amounts, for the median shown in the basic detail. */
        final HitSample sample = new HitSample();

        long fightStart, last, total, biggest, sum, count;
        /** The PvE or PvP fight this line belongs to (dealt and taken share it); null before its first hit. */
        FightClock clock;

        String other;

        Meter(String key, String label, int colour, Setting<Boolean> on) {
            this.key = key;
            this.label = label;
            this.colour = colour;
            this.on = on;
        }

        void add(long now, long amount, String who, FightClock fight) {
            clock = fight;
            if (fightStart != fight.start()) { // a new fight of its kind
                fightStart = fight.start();
                total = 0;
                biggest = 0;
                hits.clear();
                sample.clear();
            }
            sample.add(amount);
            last = now;
            total += amount;
            sum += amount;
            count++;
            biggest = Math.max(biggest, amount);
            other = who;
            hits.addLast(new long[] {now, amount});
            Session.count("damage", key, amount);
        }

        /** Forgets the fight, the totals and the last target. */
        void reset() {
            hits.clear();
            sample.clear();
            fightStart = 0;
            last = 0;
            total = 0;
            biggest = 0;
            sum = 0;
            count = 0;
            other = null;
            clock = null;
        }

        /** Whether this line has hits in its kind's current (or last) fight. */
        boolean current() {
            return clock != null && last > 0 && fightStart == clock.start();
        }

        /** The fight's damage per second over the fight's length, the divisor the lines under the meter use too. */
        double dps() {
            return current() ? total / clock.seconds() : 0;
        }

        boolean fighting(long now) {
            return current() && clock.fighting(now);
        }

        /**
         * While its fight runs; afterwards, dimmed, until the region tab turns to a safe zone or a new fight (PvE or PvP) starts. A
         * fight inside a safe zone (a training dummy) stays until the next one, as the tab did not turn.
         */
        boolean shown(long now) {
            if (!on.get() || !current()) return false;
            if (clock.fighting(now)) return true;
            long ended = clock.last();
            return safeAt <= ended
                    && CombatLive.clock(false).start() <= ended
                    && CombatLive.clock(true).start() <= ended;
        }
    }

    private static final Meter
            PVE_OUT = new Meter("pveOut", "PvE out", CoreTokens.GREEN.argb(), CombatSettings.METER_PVE_OUT),
            PVE_IN = new Meter("pveIn", "PvE in", CoreTokens.RED.argb(), CombatSettings.METER_PVE_IN),
            PVP_OUT = new Meter("pvpOut", "PvP out", CoreTokens.AMBER.argb(), CombatSettings.METER_PVP_OUT),
            PVP_IN = new Meter("pvpIn", "PvP in", CoreTokens.RED_DARK.argb(), CombatSettings.METER_PVP_IN);
    private static final Meter[] ALL = {PVE_OUT, PVE_IN, PVP_OUT, PVP_IN};

    /** On disconnect: the fights of the world that was left are forgotten, so the meter starts empty in the next one. */
    public static void reset() {
        for (Meter m : ALL) m.reset();
        zone = null;
        safeAt = 0;
    }

    /** Every client tick: the region tab's zone icon ({@code safe}, {@code wild} ...; null when DR shows no tab, which changes nothing). */
    static void zone(@Nullable String now, long at) {
        if (now == null) return;
        if (now.equals("safe") && !now.equals(zone)) safeAt = at;
        zone = now;
    }

    private static char markOf(String g) {
        return g == null || g.isEmpty() ? ' ' : g.charAt(0);
    }

    /** "1,234 HP" to 1234; -1 when it is not a number. */
    static long hpOf(String hp) {
        String d = hp.replace(" HP", "").replace(",", "").trim();
        try {
            return Long.parseLong(d);
        } catch (NumberFormatException notANumber) {
            return -1;
        }
    }

    /** A clean chat line; true when it was a damage line. */
    public static boolean onChat(String clean) {
        String s = clean.trim();
        Matcher m = OUT.matcher(s);
        long now = System.currentTimeMillis();
        if (m.matches()) {
            String who = m.group(4).trim();
            long n = Long.parseLong(m.group(1).replace(",", ""));
            boolean pvp = isPlayer(who);
            String hp = s.substring(s.lastIndexOf('[') + 1, s.length() - 1);
            CombatLive.hit(true, who, n, markOf(m.group(2)), m.group(3), hpOf(hp));
            (pvp ? PVP_OUT : PVE_OUT).add(now, n, who, CombatLive.clock(pvp));
            line("§a▶ §f§l" + String.format(Locale.ROOT, "%,d", n) + (m.group(2).isEmpty() ? "" : " §6" + m.group(2))
                    + " §7→ §f"
                    + RiftTitan.styled(who, "§f") + (m.group(3) != null ? " §8(" + m.group(3) + ")" : "") + " §8[" + hp
                    + "]"
                    + (pvp ? " §6PvP" : ""));
            return true;
        }
        m = IN.matcher(s);
        if (m.matches()) {
            String src = m.group(3).trim();
            int apos = src.indexOf("'s ");
            String who = apos > 0 ? src.substring(0, apos) : src;
            long n = Long.parseLong(m.group(1).replace(",", ""));
            boolean pvp = isPlayer(who);
            CombatLive.hit(false, who, n, markOf(m.group(2)), null, -1);
            (pvp ? PVP_IN : PVE_IN).add(now, n, who, CombatLive.clock(pvp));
            String hp = s.substring(s.lastIndexOf('[') + 1, s.length() - 1);
            line("§c◀ §f§l" + String.format(Locale.ROOT, "%,d", n) + (m.group(2).isEmpty() ? "" : " §6" + m.group(2))
                    + " §7← "
                    + RiftTitan.styled(who, "§f") + (apos > 0 ? "§7's " + src.substring(apos + 3) : "") + " §8[" + hp
                    + "]"
                    + (pvp ? " §6PvP" : ""));
            return true;
        }
        m = HEAL.matcher(s);
        if (m.matches()) {
            long n = Long.parseLong(m.group(1).replace(",", ""));
            CombatLive.heal(m.group(2).trim(), n);
            line("§a✚ §f§l+" + String.format(Locale.ROOT, "%,d", n) + " §7← §f"
                    + m.group(2).trim() + " §8[" + m.group(3) + "]");
            return true;
        }
        m = NOTICE.matcher(s);
        if (m.matches()) {
            String t = m.group(1).trim();
            CombatLive.notice(t);
            boolean mine = t.startsWith("TARGET") || t.startsWith("OPPONENT");
            line((mine ? "§e  · " : "§6  · ") + t);
            return true;
        }
        return false;
    }

    private static final Pattern NOTICE = LineKinds.COMBAT_NOTICE;

    private static void line(String legacy) {
        if (Settings.CHAT_SECTION_DMG.get()) ChatFeed.add(ChatFeed.Channel.DMG, legacy);
    }

    /** Overridable for offline replays (tests); in game: the tab list. */
    private static Predicate<String> players = name -> {
        Minecraft mc = Minecraft.getInstance();
        return mc != null && mc.getConnection() != null && mc.getConnection().getPlayerInfo(name) != null;
    };

    static boolean isPlayer(String name) {
        return players.test(name);
    }

    /** One meter line of the window: its name, colour, DPS, fight total and median hit; {@code live} while the fight runs. */
    public record Line(String name, int colour, double dps, double total, double median, boolean live) {}

    /** True while any of the four meters has a fight to show ({@link Meter#shown}). */
    public static boolean anyShown(long now) {
        for (Meter m : ALL) if (m.shown(now)) return true;
        return false;
    }

    /**
     * The lines of the window, in order PvE Dealt, PvE Taken, PvP Dealt, PvP Taken: those with a fight to show, or in
     * {@code preview} the sample numbers (the layout editor shows them when no fight is on).
     */
    public static List<Line> lines(long now, boolean preview) {
        Meter[] order = {PVE_OUT, PVE_IN, PVP_OUT, PVP_IN};
        String[] names = {"PvE Dealt", "PvE Taken", "PvP Dealt", "PvP Taken"};
        int[] colours = {
            CoreTokens.COMBAT_GOOD.argb(),
            CoreTokens.COMBAT_BAD.argb(),
            CoreTokens.COMBAT_GOLD.argb(),
            CombatTokens.PVP_TAKEN.argb()
        };
        double[][] sample = {{1234, 23456}, {56, 890}, {0, 0}, {0, 0}};
        List<Line> lines = new ArrayList<>();
        for (int k = 0; k < 4; k++) {
            Meter m = order[k];
            if (preview ? sample[k][0] <= 0 || !m.on.get() : !m.shown(now)) continue;
            lines.add(new Line(
                    names[k],
                    colours[k],
                    preview ? sample[k][0] : m.dps(),
                    preview ? sample[k][1] : (double) m.total,
                    preview ? sample[k][0] / 3 : m.sample.median(),
                    preview || m.fighting(now)));
        }
        return lines;
    }

    public static String fmt(double v) {
        if (v >= 1e6) return String.format(Locale.ROOT, "%.1fM", v / 1e6);
        if (v >= 1e4) return String.format(Locale.ROOT, "%.1fk", v / 1e3);
        return String.format(Locale.ROOT, "%,d", Math.round(v));
    }

    private DpsMeter() {}
}
