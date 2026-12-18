package com.drtheory.companion.feature.hud;

import com.drtheory.companion.core.combat.HitSample;
import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.platform.session.Session;
import com.drtheory.companion.ui.Theme;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * DPS meters from DR's damage chat lines (2026-11):
 *   outgoing  "611 DMG -> Friendly Bandit [0 HP]"   "1333 ✦DMG -> Player26 [7864 HP]" (✦ crit)
 *             "8 DMG (Thorns) -> Player26 [5944 HP]"   "218 DMG (Reflect) -> Player26 [21972 HP]"
 *   incoming  "-5 HP (Friendly Bandit) [25235 HP]"   "-15 ✦HP (Player26) [24803 HP]"
 *             "-12 HP (Friendly Bandit's Thorns) [25223 HP]"   "-242 HP (Player26's Reflect) [24998 HP]"
 * PvP when the other side is a player in the tab list, else PvE. Four meters — PvE out / in, PvP out / in — each with
 * the fight's DPS (its total over its length, recomputed only when a hit lands, so it never changes between hits or
 * out of combat), the fight's total and its biggest hit; a fight ends 8 s after its last hit and its line stays dimmed
 * for 20 s. Totals go to the run counters (damage.pveOut …). Movable ("DPS meters"), toggle in settings.
 * Each hit is also a line in the DMG chat section (ChatFeed), with DR's combat notices ("* CRIT *", "* TARGET
 * POISONED *", "* OPPONENT DODGED (X) *"):
 *   "▶ 611 → Friendly Bandit [0 HP]"   "▶ 1,333 ✦ → Player26 [7,864 HP] PvP"   "◀ 242 ← Player26's Reflect [24,998 HP]"
 */
public final class DpsMeter {

    private static final Pattern OUT =
            Pattern.compile("^([\\d,]+) ([✦✾]?)DMG(?: \\(([^)]+)\\))? -> (.+?) \\[[\\d,]+ HP\\]$");
    private static final Pattern IN = Pattern.compile("^-([\\d,]+) ([✦✾]?)HP \\((.+?)\\) \\[[\\d,]+ HP\\]$");
    /** "+212 HP (Life Steal) [26 Overhealth]": a heal, from life steal, regeneration ("Healing"), an ally's ability or a potion. */
    private static final Pattern HEAL =
            Pattern.compile("^\\+([\\d,]+) HP \\((.+?)\\) \\[([\\d,]+ (?:Overhealth|HP))\\]$");

    private static final long FIGHT_GAP = 8000L, LINGER = 20000L;

    static final class Meter {
        final String key, label;
        final int colour;
        final ArrayDeque<long[]> hits = new ArrayDeque<>(); // {time, amount}
        /** The fight's hit amounts, for the median shown in the basic detail. */
        final HitSample sample = new HitSample();

        long fightStart, last, total, biggest, sum, count;
        /** DPS of the current fight, recomputed only when a hit lands (so it doesn't drift between hits / after). */
        double shown;

        String other;

        Meter(String key, String label, int colour) {
            this.key = key;
            this.label = label;
            this.colour = colour;
        }

        void add(long now, long amount, String who) {
            if (now - last > FIGHT_GAP) {
                fightStart = now;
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
            shown = total / Math.max(1.0, (now - fightStart) / 1000.0 + 1.0);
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
            shown = 0;
            other = null;
        }

        boolean fighting(long now) {
            return last > 0 && now - last <= FIGHT_GAP;
        }

        boolean shown(long now) {
            return last > 0 && now - last <= FIGHT_GAP + LINGER;
        }
    }

    private static final Meter PVE_OUT = new Meter("pveOut", "PvE out", 0xFF22C55E),
            PVE_IN = new Meter("pveIn", "PvE in", 0xFFEF4444),
            PVP_OUT = new Meter("pvpOut", "PvP out", 0xFFF59E0B),
            PVP_IN = new Meter("pvpIn", "PvP in", 0xFFB91C1C);
    private static final Meter[] ALL = {PVE_OUT, PVE_IN, PVP_OUT, PVP_IN};

    /** On disconnect: the fights of the world that was left are forgotten, so the meter starts empty in the next one. */
    public static void reset() {
        for (Meter m : ALL) m.reset();
    }

    private static char markOf(String g) {
        return g == null || g.isEmpty() ? ' ' : g.charAt(0);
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
            (pvp ? PVP_OUT : PVE_OUT).add(now, n, who);
            CombatLive.hit(true, who, n, markOf(m.group(2)), m.group(3));
            String hp = s.substring(s.lastIndexOf('[') + 1, s.length() - 1);
            line("§a▶ §f§l" + String.format("%,d", n) + (m.group(2).isEmpty() ? "" : " §6" + m.group(2)) + " §7→ §f"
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
            (pvp ? PVP_IN : PVE_IN).add(now, n, who);
            CombatLive.hit(false, who, n, markOf(m.group(2)), null);
            String hp = s.substring(s.lastIndexOf('[') + 1, s.length() - 1);
            line("§c◀ §f§l" + String.format("%,d", n) + (m.group(2).isEmpty() ? "" : " §6" + m.group(2)) + " §7← "
                    + RiftTitan.styled(who, "§f") + (apos > 0 ? "§7's " + src.substring(apos + 3) : "") + " §8[" + hp
                    + "]"
                    + (pvp ? " §6PvP" : ""));
            return true;
        }
        m = HEAL.matcher(s);
        if (m.matches()) {
            long n = Long.parseLong(m.group(1).replace(",", ""));
            CombatLive.heal(m.group(2).trim(), n);
            line("§a✚ §f§l+" + String.format("%,d", n) + " §7← §f" + m.group(2).trim() + " §8[" + m.group(3) + "]");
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

    /** DR's centred combat notices: "* CRIT *", "* TARGET POISONED *", "* OPPONENT DODGED (Player26) *". */
    private static final Pattern NOTICE = Pattern.compile(
            "^\\* (?!YOU ARE)([A-Z][A-Z !'()+,\\w]*?) \\*$"); // not "* YOU ARE NOW CHAOTIC *" (alignment)

    /** Whether a chat line belongs in the DMG section (damage dealt / taken, combat notices). */
    public static boolean isCombatLine(String clean) {
        String s = clean.trim();
        return OUT.matcher(s).matches()
                || IN.matcher(s).matches()
                || HEAL.matcher(s).matches()
                || NOTICE.matcher(s).matches();
    }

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

    private static final float TXT = 0.6F;
    private static final int W = 128, ROW_H = 11, TITLE_H = 11;

    /**
     * WoW-meter style (Details! / Skada): a title strip, then one full-width bar per line — PvE Dealt, PvE Taken, PvP
     * Dealt, PvP Taken (those with a fight in the last ~28 s) — filled relative to the biggest DPS shown, with the name on
     * the left and "DPS · fight total" on the right, all in one text size. Dealt green / gold, taken red; a finished
     * fight's bar dims. No target names (the Damage chat has them).
     */
    public static void render(GuiGraphicsExtractor g, DeltaTracker dt) {
        Minecraft mc = Minecraft.getInstance();
        if (!Settings.DPS_HUD.get() || mc.player == null || HudPos.hiddenByScreen(mc)) return;
        long now = System.currentTimeMillis();
        List<Object[]> lines = new ArrayList<>(); // {label, meter, colour, dps, total, median}
        boolean full = Settings.combatFull();
        boolean preview = true;
        for (Meter m : ALL)
            if (m.shown(now)) {
                preview = false;
                break;
            }
        if (preview && !HudPos.editing()) return;
        Meter[] order = {PVE_OUT, PVE_IN, PVP_OUT, PVP_IN};
        String[] names = {"PvE Dealt", "PvE Taken", "PvP Dealt", "PvP Taken"};
        int[] colours = {0xFF3FB950, 0xFFDA3633, 0xFFD4A72C, 0xFFB62324};
        double[][] sample = {{1234, 23456}, {56, 890}, {0, 0}, {0, 0}};
        for (int k = 0; k < 4; k++) {
            Meter m = order[k];
            if (preview ? sample[k][0] <= 0 : !m.shown(now)) continue;
            lines.add(new Object[] {
                names[k],
                m,
                colours[k],
                preview ? sample[k][0] : m.shown,
                preview ? sample[k][1] : (double) m.total,
                preview ? sample[k][0] / 3 : m.sample.median()
            });
        }
        double top = 1;
        for (Object[] l : lines) top = Math.max(top, (Double) l[3]);
        List<CombatLines.Row> extra = List.of();
        if (full)
            extra = preview
                    ? CombatLines.sample()
                    : CombatLines.rows(CombatLive.live(FIGHT_GAP + LINGER), CombatLive.pvp(FIGHT_GAP + LINGER));
        int x = g.guiWidth() - W - 6,
                y = (int) (g.guiHeight() * 0.62F),
                h = TITLE_H + lines.size() * ROW_H + 1 + (extra.isEmpty() ? 0 : (extra.size() + 1) * ROW_H);
        Font font = mc.font;
        HudPos.push(g, "dps");
        // Window: dark body, title strip with an accent underline.
        g.fill(x, y, x + W, y + h, 0xB0101318);
        g.fill(x, y, x + W, y + TITLE_H, 0xE0181C24);
        g.fill(x, y + TITLE_H - 1, x + W, y + TITLE_H, Theme.ACCENT);
        text(g, font, "Damage", x + 3, y + 2, 0xFFFFFFFF);
        String mode = full ? "per second · fight" : "per second · median hit";
        text(g, font, mode, x + W - 3 - w(font, mode), y + 2, Theme.MUTED);
        int ry = y + TITLE_H + 1;
        int idx = 1;
        for (Object[] l : lines) {
            Meter m = (Meter) l[1];
            boolean live = preview || m.fighting(now);
            double dps = (Double) l[3], total = (Double) l[4];
            int c = (Integer) l[2];
            int fill = (int) Math.round((W - 2) * Math.min(1.0, dps / top));
            g.fill(x + 1, ry, x + W - 1, ry + ROW_H - 1, 0x40000000);
            g.fill(
                    x + 1,
                    ry,
                    x + 1 + fill,
                    ry + ROW_H - 1,
                    live ? (0xC0000000 | (c & 0xFFFFFF)) : (0x60000000 | (c & 0xFFFFFF)));
            g.fill(x + 1, ry, x + 1 + fill, ry + 1, Theme.HOVER); // a hint of gloss on top
            String left = idx++ + ". " + l[0];
            String right = fmt(dps) + "/s · " + fmt(full ? total : (Double) l[5]);
            int tc = live ? 0xFFFFFFFF : 0xFFB0B6C2;
            text(g, font, left, x + 4, ry + 2, tc);
            text(g, font, right, x + W - 4 - w(font, right), ry + 2, tc);
            ry += ROW_H;
        }
        if (!extra.isEmpty()) drawExtra(g, font, extra, x, ry);
        HudPos.pop(g);
        HudPos.bounds("dps", x, y, W, h);
    }

    /** The Beta lines: a thin header, then one row each (label left, value right, cut to the window's width). */
    private static void drawExtra(GuiGraphicsExtractor g, Font font, List<CombatLines.Row> rows, int x, int y) {
        g.fill(x + 1, y, x + W - 1, y + ROW_H - 1, 0x60181C24);
        text(g, font, "Combat estimates", x + 4, y + 2, 0xFFD4A72C);
        String beta = "Beta";
        text(g, font, beta, x + W - 4 - w(font, beta), y + 2, 0xFFD4A72C);
        y += ROW_H;
        for (CombatLines.Row r : rows) {
            g.fill(x + 1, y, x + W - 1, y + ROW_H - 1, 0x30000000);
            int room = W - 8;
            String left = fit(font, r.left(), r.right().isEmpty() ? room : room / 2);
            text(g, font, left, x + 4, y + 2, r.colour());
            if (!r.right().isEmpty()) {
                String right = fit(font, r.right(), room - w(font, left) - 4);
                text(g, font, right, x + W - 4 - w(font, right), y + 2, 0xFFFFFFFF);
            }
            y += ROW_H;
        }
    }

    private static String fit(Font font, String s, int maxPx) {
        String t = s;
        while (t.length() > 1 && w(font, t) > maxPx) t = t.substring(0, t.length() - 1);
        return t;
    }

    /** All meter text: one size, white with a shadow (readable over the bars). */
    private static void text(GuiGraphicsExtractor g, Font font, String s, int x, int y, int colour) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(TXT, TXT);
        g.text(font, s, 0, 0, colour, true);
        g.pose().popMatrix();
    }

    private static int w(Font font, String s) {
        return (int) Math.ceil(font.width(s) * TXT);
    }

    static String fmt(double v) {
        if (v >= 1e6) return String.format("%.1fM", v / 1e6);
        if (v >= 1e4) return String.format("%.1fk", v / 1e3);
        return String.format("%,d", Math.round(v));
    }

    private DpsMeter() {}
}
