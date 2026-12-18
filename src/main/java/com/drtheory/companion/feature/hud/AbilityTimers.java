package com.drtheory.companion.feature.hud;

import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.core.io.Failures;
import com.drtheory.companion.core.text.Strip;
import com.drtheory.companion.platform.input.ActionBarLine;
import com.drtheory.companion.platform.text.Legacy;
import com.drtheory.companion.ui.Theme;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/**
 * DR's action-bar timers as slim bars under the crosshair crescents. The action bar is one line of segments joined
 * by " ▪ " (ReadyGetRekt capture):
 *   "§aThe Fast is ready, press swap to activate." · "§aThe Fast: [8s]" (active, green) · "§cThe Fast: [26s]"
 *   (cooldown, red) · "§cDash [6s]" · "§c§lPvM Combat: [5s]" / "PvE Combat: [2s]" · "§aRESISTANCE [1m 59s]" …
 * Segments drawn as bars are removed; the rest (potion timers etc.) stays on the vanilla action bar.
 * Order, top → bottom: hearthstone cast, class ability, Dash, PvE / PvM combat, PvP combat.
 *  - Class ability (The Fast, Death's Grasp, Berserker, Divine Protection): gold while active, red on cooldown,
 *    green "ready" for 2 s once it is back.
 *  - Dash: red draining on cooldown, then green "ready" for 2 s and hidden until the next use.
 *  - PvE / PvM / PvP combat: red, draining; nothing out of combat.
 * The full length of a timer is the largest value seen since it started, so the bar drains from full.
 * Since the 2026-11 update the class ability and double jump are DR status-row slots with key labels (F / J by
 * default): their cooldowns come from DrSlots (learned lengths) and DR's own icons are hidden with its status row.
 */
public final class AbilityTimers {

    private static final Pattern TRAILING_CODES = Pattern.compile("(\u00a7.)+$");

    private static final Pattern DASH = Pattern.compile("^Dash:? ?\\[(\\d+)s\\]$");
    private static final Pattern PVM = Pattern.compile("^(PvM|PvE) Combat:? ?\\[(\\d+)s\\]$");
    /** Assumed wording, like PvM (not captured yet — new action-bar wordings are logged to chat.jsonl). */
    private static final Pattern PVP = Pattern.compile("^PvP Combat:? ?\\[(\\d+)s\\]$");
    /** DR's fish-buff countdown "LUCK FISH [15s]"; the buff bar in the frame shows it instead. */
    private static final Pattern FISH = Pattern.compile("^(LUCK|AGILITY) FISH:? ?\\[(" + BuffBar.TIME + ")\\]$");
    /** "[3/5] Potions: [50s]" — potion charges recharging (PotionHud). */
    private static final Pattern POTIONS = Pattern.compile("^\\[(\\d+)/(\\d+)\\] Potions:? ?\\[(\\d+)s\\]$");
    /** Upper-case timers ("COOKED RABBIT [7m 59s]", "RESISTANCE [1m 59s]"): only hidden when one is a bakery buff. */
    private static final Pattern NAMED_TIMER = Pattern.compile("^([A-Z][A-Z' ]+) \\[(?:(\\d+)m)?\\s*(?:(\\d+)s)?\\]$");

    private static final String ABILITIES = "The Fast|Death's Grasp|Berserker|Divine Protection";
    private static final Pattern ABILITY_TIMER = Pattern.compile("^(" + ABILITIES + "):? ?\\[(\\d+)s\\]$");
    private static final Pattern ABILITY_READY = Pattern.compile("^(" + ABILITIES + ") is ready.*$");

    private static final class Timer {
        long endsAt, totalMs;
        boolean seen;

        void update(int secs, long now) {
            long remaining = Math.max(0, endsAt - now);
            long incoming = secs * 1000L;
            // New cooldown / combat refresh (value jumped up) → restart the bar from full.
            if (remaining <= 0 || incoming > remaining + 1200L) totalMs = Math.max(incoming, 1000L);
            else totalMs = Math.max(totalMs, incoming);
            // The server rounds to whole seconds: only re-sync when it disagrees by more than one.
            if (Math.abs((endsAt - now) - incoming) > 1000L || remaining <= 0) endsAt = now + incoming;
            seen = true;
        }

        void clear() {
            endsAt = 0;
            totalMs = 0;
            seen = false;
        }

        void restart(int secs, long now) {
            endsAt = 0;
            update(secs, now);
        }

        float frac(long now) {
            return totalMs <= 0 ? 0 : Math.max(0, Math.min(1, (endsAt - now) / (float) totalMs));
        }

        boolean active(long now) {
            return endsAt > now;
        }
    }

    private static final Timer DASH_T = new Timer(), PVM_T = new Timer(), PVP_T = new Timer(), ABILITY_T = new Timer();
    private static String pvmLabel = "PvM Combat", abilityName = null;
    /** Class ability phase: true = active (buff running), false = cooldown. */
    private static boolean abilityActive;

    private static long abilityReadyAt = 0;

    /** Whether DR's "PvP Combat: [Ns]" timer is running at {@code now}. */
    public static boolean pvpActive(long now) {
        return PVP_T.active(now);
    }

    /** On disconnect: every timer, the PvM label and the class ability's phase are forgotten (the action bar sends them again). */
    public static void reset() {
        DASH_T.clear();
        PVM_T.clear();
        PVP_T.clear();
        ABILITY_T.clear();
        pvmLabel = "PvM Combat";
        abilityName = null;
        abilityActive = false;
        abilityReadyAt = 0;
    }

    /**
     * The action bar packet: DRT's bars take their timers out of it ("Dash [6s]", "PvM Combat: [1s]"), and what is left
     * (potion timers etc.) is shown instead; nothing left means no action bar at all.
     *
     * @return true when vanilla must not show the original text (it held something of ours)
     */
    public static boolean onActionBar(ActionBarLine line) {
        String raw = Legacy.of(line.text());
        String rest = onActionBar(raw);
        if (rest.equals(raw)) return false; // nothing of ours in it
        // Ours was in it, so vanilla must not show the raw text: that stays true even if showing what is left throws
        // (the mixin used to cancel before this call).
        try {
            if (!Strip.strip(rest).isBlank())
                Minecraft.getInstance().gui.hud.setOverlayMessage(Component.literal(rest), false);
        } catch (Throwable t) {
            Failures.boundary("AbilityTimers.onActionBar", t);
        }
        return true;
    }

    /**
     * Action-bar line (legacy § text). Updates the timers and returns the line without the segments drawn as bars:
     * the same string when nothing was taken out, "" when nothing is left (hide the action bar).
     */
    public static String onActionBar(String raw) {
        long now = System.currentTimeMillis();
        String[] parts = raw.split("\\s*\u25aa\\s*");
        StringBuilder rest = new StringBuilder();
        boolean removed = false;
        for (String part : parts) {
            String clean = Strip.strip(part).trim();
            if (clean.isEmpty()) continue;
            if (consume(part, clean, now) && Settings.ABILITY_BARS.get()) {
                removed = true;
                continue;
            }
            if (rest.length() > 0) rest.append("\u00a7r\u00a78 \u25aa \u00a7r");
            rest.append(
                    TRAILING_CODES.matcher(part.trim()).replaceAll("")); // drop the separator's leftover colour codes
        }
        return removed ? rest.toString() : raw;
    }

    /** Feeds one segment to its timer; true when it is one of ours. */
    private static boolean consume(String raw, String clean, long now) {
        Matcher m;
        if ((m = DASH.matcher(clean)).matches()) {
            DASH_T.update(Integer.parseInt(m.group(1)), now);
            return true;
        }
        if ((m = PVM.matcher(clean)).matches()) {
            pvmLabel = m.group(1) + " Combat";
            PVM_T.update(Integer.parseInt(m.group(2)), now);
            return true;
        }
        if ((m = PVP.matcher(clean)).matches()) {
            PVP_T.update(Integer.parseInt(m.group(1)), now);
            return true;
        }
        if ((m = FISH.matcher(clean)).matches()) {
            BuffBar.tick(m.group(1), BuffBar.seconds(m.group(2)));
            return true;
        }
        if ((m = ABILITY_TIMER.matcher(clean)).matches()) {
            // Green = the ability is running, red = cooling down; a phase change restarts the bar from full.
            boolean active = firstColour(raw) == 'a';
            int secs = Integer.parseInt(m.group(2));
            if (active != abilityActive || !m.group(1).equals(abilityName)) ABILITY_T.restart(secs, now);
            else ABILITY_T.update(secs, now);
            abilityName = m.group(1);
            abilityActive = active;
            return true;
        }
        if ((m = ABILITY_READY.matcher(clean)).matches()) {
            if (ABILITY_T.active(now) || abilityReadyAt == 0) abilityReadyAt = now;
            ABILITY_T.endsAt = 0;
            abilityName = m.group(1);
            ABILITY_T.seen = true;
            return true;
        }
        if ((m = POTIONS.matcher(clean)).matches()) {
            PotionHud.update(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3)));
            return Settings.POTION_HUD.get();
        }
        if ((m = NAMED_TIMER.matcher(clean)).matches() && (m.group(2) != null || m.group(3) != null)) {
            long secs = (m.group(2) != null ? Long.parseLong(m.group(2)) * 60 : 0)
                    + (m.group(3) != null ? Long.parseLong(m.group(3)) : 0);
            return PlayerState.matchBakery(m.group(1).trim(), secs);
        }
        return false;
    }

    private static char firstColour(String raw) {
        for (int i = 0; i + 1 < raw.length(); i++)
            if (raw.charAt(i) == '\u00a7' && "0123456789abcdef".indexOf(raw.charAt(i + 1)) >= 0)
                return raw.charAt(i + 1);
        return 0;
    }

    private static final Pattern ACTIVATED = Pattern.compile("^(?:.*\\s)?(\\w+) has activated (.+)\\.$");
    private static final Pattern WORN_OFF = Pattern.compile("^(?:.*\\s)?(\\w+)'s (.+) has worn off\\.$");
    private static final Pattern ON_COOLDOWN = Pattern.compile("^(.+) is on cooldown for another (\\d+)s\\.$");

    /**
     * Chat (2026-11): "[DOG] Player1 has activated The Fast.", "[DOG] Player1's The Fast has worn off.", "The Fast is on
     * cooldown for another 34s." — only for the ability's name and its active phase (the timing comes from DR's slot).
     */
    public static void onChat(String clean, String me) {
        long now = System.currentTimeMillis();
        Matcher m;
        if ((m = ACTIVATED.matcher(clean)).matches() && m.group(1).equals(me)) {
            abilityName = m.group(2).trim();
            abilityActive = true;
            ABILITY_T.restart(60, now);
        } else if ((m = WORN_OFF.matcher(clean)).matches() && m.group(1).equals(me)) {
            abilityName = m.group(2).trim();
            abilityActive = false;
            ABILITY_T.endsAt = 0;
        } else if ((m = ON_COOLDOWN.matcher(clean)).matches()) {
            abilityName = m.group(1).trim();
        }
    }

    public static void render(GuiGraphicsExtractor g, DeltaTracker dt) {
        Minecraft mc = Minecraft.getInstance();
        if (!Settings.ABILITY_BARS.get() || mc.player == null || mc.player.isSpectator() || HudPos.hiddenByScreen(mc))
            return;
        long now = System.currentTimeMillis();
        // Under the crescents, below the low-food bar when that is shown there.
        int w = 64,
                h = 3,
                cx = g.guiWidth() / 2,
                y0 = g.guiHeight() / 2 + EnergyHud.R + 8 + EnergyHud.centreFoodHeight(mc.player),
                y = y0;
        boolean preview = HudPos.editing();
        int live = 0; // the height the bars take with real state only (the Move HUD's sample bars do not count)
        HudPos.push(g, "abilities");
        // Mount jump charge: the top bar while riding and charging (it was its own bar under the mount's HP).
        float jump = mc.player.jumpableVehicle() != null ? mc.player.getJumpRidingScale() : 0F;
        if (jump > 0.01F || (preview && Settings.MOUNT_HUD.get())) {
            bar(
                    g,
                    mc,
                    cx - w / 2,
                    y,
                    w,
                    h,
                    jump > 0.01F ? jump : 0.5F,
                    0xFF60A5FA,
                    "Mount jump",
                    Math.round((jump > 0.01F ? jump : 0.5F) * 100) + "%");
            y += h + 9;
            if (jump > 0.01F) live += h + 9;
        }
        // Hearthstone / teleport cast: purple, filling up until you are teleported.
        float cast = Hearthstone.castProgress(now);
        if (cast >= 0 || preview) {
            bar(
                    g,
                    mc,
                    cx - w / 2,
                    y,
                    w,
                    h,
                    cast >= 0 ? cast : 0.4F,
                    0xFFA855F7,
                    cast >= 0 ? Hearthstone.castName() : "Hearthstone",
                    cast >= 0 ? String.format("%.1fs", Math.max(0, Hearthstone.castEnd() - now) / 1000F) : "6.0s");
            y += h + 9;
            if (cast >= 0) live += h + 9;
        }
        // Class ability, between the cast and Dash (user): gold active, red cooldown, green "ready" for 2 s.
        boolean ab = ABILITY_T.active(now);
        if (abilityShownLive(ab, now) || preview) {
            String name = abilityName != null ? abilityName : "The Fast";
            bar(
                    g,
                    mc,
                    cx - w / 2,
                    y,
                    w,
                    h,
                    ab ? ABILITY_T.frac(now) : 1F,
                    ab ? (abilityActive ? 0xFFF59E0B : 0xFFEF4444) : Theme.ON,
                    name + (ab && abilityActive ? " \u00a7e(active)" : ""),
                    ab ? secs(ABILITY_T, now) : "ready");
            y += h + 9;
            if (abilityShownLive(ab, now)) live += h + 9;
        }
        // DR's status-row slots (2026-11): the class ability [F] (gold while it runs), dash / double jump [J].
        if (DrSlots.active()) {
            String an = abilityName != null ? abilityName : "Ability";
            for (String slot : new String[] {"ability", "artifact", "dash"})
                if (slotShown(DrSlots.get(slot), now)) live += h + 9;
            y = slotBar(
                    g,
                    mc,
                    cx - w / 2,
                    y,
                    w,
                    h,
                    DrSlots.get("ability"),
                    an + " [" + DrSlots.abilityKey() + "]",
                    now,
                    preview);
            y = slotBar(g, mc, cx - w / 2, y, w, h, DrSlots.get("artifact"), "Ability artifact", now, false);
            y = slotBar(
                    g,
                    mc,
                    cx - w / 2,
                    y,
                    w,
                    h,
                    DrSlots.get("dash"),
                    "Double jump [" + DrSlots.jumpKey() + "]",
                    now,
                    false);
        }
        // Dash: red + draining on cooldown, green "ready" for 2 s once it is back, then gone (user).
        boolean cd = DASH_T.active(now);
        boolean dashLive = DASH_T.seen && (cd || now - DASH_T.endsAt < 2000L);
        if (dashLive || preview) {
            bar(
                    g,
                    mc,
                    cx - w / 2,
                    y,
                    w,
                    h,
                    cd ? DASH_T.frac(now) : 1F,
                    cd ? 0xFFEF4444 : Theme.ON,
                    "Dash",
                    cd ? secs(DASH_T, now) : "ready");
            y += h + 9;
            if (dashLive) live += h + 9;
        }
        if (PVM_T.active(now) || preview) {
            bar(
                    g,
                    mc,
                    cx - w / 2,
                    y,
                    w,
                    h,
                    preview && !PVM_T.active(now) ? 0.6F : PVM_T.frac(now),
                    0xFFEF4444,
                    pvmLabel,
                    preview && !PVM_T.active(now) ? "6.0s" : secs(PVM_T, now));
            y += h + 9;
            if (PVM_T.active(now)) live += h + 9;
        }
        // PvP combat: dark red, gone out of combat.
        if (PVP_T.active(now) || preview) {
            bar(
                    g,
                    mc,
                    cx - w / 2,
                    y,
                    w,
                    h,
                    preview && !PVP_T.active(now) ? 0.8F : PVP_T.frac(now),
                    0xFFB91C1C,
                    "PvP Combat",
                    preview && !PVP_T.active(now) ? "8.0s" : secs(PVP_T, now));
            y += h + 9;
            if (PVP_T.active(now)) live += h + 9;
        }
        HudPos.pop(g);
        HudPos.bounds("abilities", cx - w / 2 - 1, y0, w + 2, Math.max(h + 9, y - y0));
        liveHeight = Math.max(h + 9, live);
    }

    /**
     * One DR slot: red + draining on cooldown (learned length; before the first full one an elapsed count-up over a
     * full bar), green "ready" for 2 s once it is back. Returns the next y.
     */
    private static boolean slotShown(DrSlots.Cd c, long now) {
        return c.active
                || (c.name.equals("ability") && abilityActive && ABILITY_T.active(now))
                || c.cooling
                || (c.readyAt > 0 && now - c.readyAt < 2000L);
    }

    /** Whether the class-ability bar of the old (chat-driven) timers shows for real state. */
    private static boolean abilityShownLive(boolean abilityTimerActive, long now) {
        return !DrSlots.active()
                && abilityName != null
                && (abilityTimerActive || now - Math.max(abilityReadyAt, ABILITY_T.endsAt) < 2000L);
    }

    private static int liveHeight = 12;

    /**
     * The height of the bars as they are for real (never the Move HUD's sample bars), at least one bar's: what the Ready icons sit under, so
     * the editor shows them where the game does.
     */
    public static int liveHeight() {
        return liveHeight;
    }

    private static int slotBar(
            GuiGraphicsExtractor g,
            Minecraft mc,
            int x,
            int y,
            int w,
            int h,
            DrSlots.Cd c,
            String label,
            long now,
            boolean preview) {
        if (c.active || (c.name.equals("ability") && abilityActive && ABILITY_T.active(now))) {
            bar(
                    g,
                    mc,
                    x,
                    y,
                    w,
                    h,
                    1F,
                    0xFFF59E0B,
                    label + " \u00a7e(active)",
                    c.cooling ? String.format("%.0fs", (now - c.start) / 1000F) : "");
            return y + h + 9;
        }
        if (c.cooling) {
            float left = c.secondsLeft();
            String v = left > 0 ? String.format("%.1fs", left) : Math.round(c.remaining() * 100) + "%";
            bar(g, mc, x, y, w, h, c.remaining(), 0xFFEF4444, label, v);
            return y + h + 9;
        }
        if ((c.readyAt > 0 && now - c.readyAt < 2000L) || preview) {
            bar(g, mc, x, y, w, h, 1F, Theme.ON, label, "ready");
            return y + h + 9;
        }
        return y;
    }

    private static String secs(Timer t, long now) {
        return String.format("%.1fs", Math.max(0, t.endsAt - now) / 1000F);
    }

    /** Label left and value right on a line above a slim bar. */
    private static void bar(
            GuiGraphicsExtractor g,
            Minecraft mc,
            int x,
            int y,
            int w,
            int h,
            float frac,
            int colour,
            String label,
            String value) {
        EnergyHud.label(g, mc.font, "\u00a77" + label, x, y, 0.5F, false);
        int vw = (int) Math.ceil(mc.font.width(value) * 0.5F);
        EnergyHud.label(g, mc.font, "\u00a7f" + value, x + w - vw, y, 0.5F, false);
        int by = y + 5;
        g.fill(x - 1, by - 1, x + w + 1, by + h + 1, 0x80000000);
        g.fill(x, by, x + w, by + h, 0x60151821);
        g.fill(x, by, x + Math.round(w * frac), by + h, EnergyHud.alpha(colour));
    }

    private AbilityTimers() {}
}
