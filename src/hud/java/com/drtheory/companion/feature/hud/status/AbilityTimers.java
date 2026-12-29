package com.drtheory.companion.feature.hud.status;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.api.v0.HudPhase;
import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.api.v0.ui.UiAnchor;
import com.drtheory.companion.api.v0.ui.UiContribution;
import com.drtheory.companion.api.v0.ui.UiNode;
import com.drtheory.companion.api.v0.ui.UiSurface;
import com.drtheory.companion.api.v0.ui.VanillaPart;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.core.io.Failures;
import com.drtheory.companion.core.skills.ClassAbilities;
import com.drtheory.companion.core.text.BuffTime;
import com.drtheory.companion.core.text.Strip;
import com.drtheory.companion.feature.hud.Artifacts;
import com.drtheory.companion.feature.hud.DrSlots;
import com.drtheory.companion.feature.hud.EnergyHud;
import com.drtheory.companion.feature.hud.EnergyRing;
import com.drtheory.companion.feature.hud.Hearthstone;
import com.drtheory.companion.feature.hud.HudDraw;
import com.drtheory.companion.feature.hud.HudSettings;
import com.drtheory.companion.feature.hud.HudTokens;
import com.drtheory.companion.feature.hud.HudView;
import com.drtheory.companion.feature.hud.PotionHud;
import com.drtheory.companion.platform.input.ActionBarLine;
import com.drtheory.companion.platform.session.CastArtifact;
import com.drtheory.companion.platform.session.PlayerState;
import com.drtheory.companion.platform.text.Legacy;
import com.drtheory.companion.ui.CoreTokens;
import com.drtheory.companion.ui.MeasurePainter;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffects;

/**
 * DR's action-bar timers as slim bars under the crosshair crescents. The action bar is one line of segments joined
 * by " ▪ " (ReadyGetRekt capture):
 *   "§aThe Fast is ready, press swap to activate." · "§aThe Fast: [8s]" (active, green) · "§cThe Fast: [26s]"
 *   (cooldown, red) · "§cDash [6s]" · "§c§lPvM Combat: [5s]" / "PvE Combat: [2s]" · "§aRESISTANCE [1m 59s]" …
 * Segments drawn as bars are removed; the rest (potion timers etc.) stays on the vanilla action bar.
 * Order, top → bottom: hearthstone cast, class ability, Dash, PvE / PvM combat, PvP combat.
 *  - Class ability (The Fast, Death's Grasp, Berserk, Divine Protection): gold while active, red on cooldown,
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
    /** A timer segment of DR's status line: "[5s]", "[1m 49s]". */
    private static final Pattern TIMED = Pattern.compile("\\[(?:\\d+m)?\\s*(?:\\d+s)?\\]$");

    private static final Pattern PVP = Pattern.compile("^PvP Combat:? ?\\[(\\d+)s\\]$");
    /** DR's fish-buff countdown "LUCK FISH [15s]"; the buff bar in the frame shows it instead. */
    private static final Pattern FISH = Pattern.compile("^(LUCK|AGILITY) FISH:? ?\\[(" + BuffTime.TIME + ")\\]$");
    /** "[3/5] Potions: [50s]" — potion charges recharging (PotionHud). */
    private static final Pattern POTIONS = Pattern.compile("^\\[(\\d+)/(\\d+)\\] Potions:? ?\\[(\\d+)s\\]$");
    /** Upper-case timers ("COOKED RABBIT [7m 59s]", "RESISTANCE [1m 59s]"): only hidden when one is a bakery buff. */
    private static final Pattern NAMED_TIMER = Pattern.compile("^([A-Z][A-Z' ]+) \\[(?:(\\d+)m)?\\s*(?:(\\d+)s)?\\]$");

    /**
     * The class abilities' names from {@link ClassAbilities} (with DR's "Deaths Grasp" spelling). "Berserker" is not among them:
     * it is the class, no fixture or log shows DR sending it as an ability name.
     */
    private static final String ABILITIES = ClassAbilities.namesRegex();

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

    /** Whether the class ability seen in chat or on the action bar is The Fast (the Rogue's). */
    static boolean rogue() {
        return "The Fast".equals(abilityName);
    }

    /** Whether one of DR's combat timers (PvM / PvE / PvP) has been on the action bar since the last disconnect. */
    private static boolean pvmKnown;

    /**
     * When DR's combat timers (PvM / PvE and PvP, the later of the two) end: -1 while none has been seen since the last
     * disconnect, 0 when DR ended them (a status line without them), else the time they run out. Shadowmeld's shorter timer
     * and Scoundrel's drop out of combat show here as DR counts them.
     */
    public static long combatEnd() {
        return pvmKnown ? Math.max(PVM_T.endsAt, PVP_T.endsAt) : -1;
    }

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
        pvmKnown = false;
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
        boolean removed = false, timed = false, pvm = false;
        for (String part : parts) {
            String clean = Strip.strip(part).trim();
            if (clean.isEmpty()) continue;
            if (TIMED.matcher(clean).find()) timed = true;
            if (PVM.matcher(clean).matches()) pvm = true;
            if (consume(part, clean, now) && HudSettings.ABILITY_BARS.get()) {
                removed = true;
                continue;
            }
            if (rest.length() > 0) rest.append("\u00a7r\u00a78 \u25aa \u00a7r");
            rest.append(
                    TRAILING_CODES.matcher(part.trim()).replaceAll("")); // drop the separator's leftover colour codes
        }
        // DR's status line holds every running timer: one with timers but no combat timer means DR ended the fight
        // early.
        if (timed && !pvm && PVM_T.active(now)) PVM_T.endsAt = 0;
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
            pvmKnown = true;
            return true;
        }
        if ((m = PVP.matcher(clean)).matches()) {
            PVP_T.update(Integer.parseInt(m.group(1)), now);
            pvmKnown = true;
            return true;
        }
        if ((m = FISH.matcher(clean)).matches()) {
            BuffBar.tick(m.group(1), BuffTime.seconds(m.group(2)));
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
            return HudSettings.POTION_HUD.get();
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

    /**
     * Chat (2026-11): "[DOG] Player1 has activated The Fast.", "[DOG] Player1's The Fast has worn off.", "The Fast is on
     * cooldown for another 34s." — for the names, the class ability's active phase and the framed slot's length (the
     * timing comes from DR's slot). DR announces only class abilities; an artifact is named by its cooldown line ("Smite
     * is on cooldown for another 3s."). "Dash is on cooldown" names nothing. Which ability runs is the shared state
     * ({@code SharedAbilities}), written before this is called.
     */
    public static void onChat(String clean, String me) {
        long now = System.currentTimeMillis();
        ClassAbilities.Line l = ClassAbilities.parse(clean, me);
        if (l == null) return;
        String name = l.ability() != null ? l.ability().name() : l.name();
        switch (l.kind()) {
            case ACTIVATED -> {
                abilityName = name;
                abilityActive = true;
                ABILITY_T.restart(60, now);
                DrSlots.named(abilityName, -1);
                DrSlots.activated(abilityName);
            }
            case WORN_OFF -> {
                abilityName = name;
                abilityActive = false;
                ABILITY_T.endsAt = 0;
            }
            case COOLDOWN -> {
                if (name.equals("Dash")) return;
                boolean classAbility = l.ability() != null;
                if (classAbility) abilityName = name;
                DrSlots.named(name, l.secs());
                DrSlots.cooldownLine(name, classAbility, l.secs(), now);
            }
        }
    }

    /**
     * The class ability's "active" phase, from the chat: "has activated" until "has worn off" (Death's Grasp sends no such
     * line: the shared {@code AbilityState} ends it at the explosion), whatever DR's overlay does meanwhile (it drains from the cast for most abilities).
     */
    private static boolean chatActive(DrSlots.Cd c, long now) {
        if (!c.name.equals("ability") || !DrSlots.chatActive(now)) return false;
        String learned = c.learnedName();
        return learned == null || learned.equals(abilityName);
    }

    /**
     * A framed slot's name: what started its cycle (the class ability activated, the artifact a quickcast fired), else what chat
     * taught for its sprite, else the only artifact on the hotbar for the artifact, else the class ability's.
     */
    static String slotName(DrSlots.Cd c, Minecraft mc) {
        if (c.cycle != null) return c.cycle;
        String learned = c.learnedName();
        if (learned != null) return learned;
        if (c.name.equals("artifact")) {
            String artifact = Artifacts.equipped(mc);
            return artifact != null ? artifact : "Artifact";
        }
        return abilityName != null ? abilityName : "Ability";
    }

    /** The element's layout key and contribution id. */
    public static final Id ID = Id.of("hud", "abilities");

    /** The bars' width, the 1 px the bar frames overhang on each side, and the canvas width. */
    private static final int BAR_W = 64, BAR_H = 3, OVERHANG = 1, CANVAS_W = BAR_W + 2 * OVERHANG;

    /**
     * The bars as a contribution: hung under the crosshair, under the crescents (the canvas reserves the low-food bar's
     * height above its first bar, when that is shown there).
     */
    public static UiContribution contribution() {
        return UiContribution.of(
                        ID,
                        UiSurface.OVERLAY,
                        UiAnchor.to(
                                VanillaPart.CROSSHAIR, UiAnchor.Edge.CENTER, UiAnchor.Edge.TOP, 0, EnergyRing.R + 8),
                        50,
                        AbilityTimers::model)
                .visibleWhen(HudSettings.ABILITY_BARS)
                .inPhase(HudPhase.PANELS);
    }

    private static UiNode model() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.player.isSpectator()) return null;
        // A quickcast holds the artifact for a moment only: look every frame, not just every tick.
        CastArtifact.watch(mc);
        DrSlots.chill(mc.player.hasEffect(MobEffects.WIND_CHARGED), System.currentTimeMillis());
        int food = EnergyHud.centreFoodHeight(mc.player);
        // One dry run learns how tall the bars are now (and keeps liveHeight current, even while the element is
        // hidden).
        int end = draw(MeasurePainter.INSTANCE, mc, food);
        return new UiNode.Canvas(
                "abilities", CANVAS_W, food + Math.max(BAR_H + 9, end - food), (g, cw, ch, pt) -> draw(g, mc, food));
    }

    /** The bars from the canvas's top, {@code top} px down (the room of the low-food bar); returns the y under the last bar. */
    private static int draw(Painter g, Minecraft mc, int top) {
        long now = System.currentTimeMillis();
        int w = BAR_W, h = BAR_H, cx = OVERHANG + w / 2, y0 = top, y = y0;
        boolean preview = HudView.editing();
        int live = 0; // the height the bars take with real state only (the Move HUD's sample bars do not count)
        // Mount jump charge: the top bar while riding and charging (it was its own bar under the mount's HP).
        float jump = mc.player.jumpableVehicle() != null ? mc.player.getJumpRidingScale() : 0F;
        if (jump > 0.01F || (preview && HudSettings.MOUNT_HUD.get())) {
            bar(
                    g,
                    mc,
                    cx - w / 2,
                    y,
                    w,
                    h,
                    jump > 0.01F ? jump : 0.5F,
                    HudTokens.ABILITY_BLUE,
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
                    HudTokens.ABILITY_PURPLE,
                    cast >= 0 ? Hearthstone.castName() : "Hearthstone",
                    cast >= 0
                            ? String.format(Locale.ROOT, "%.1fs", Math.max(0, Hearthstone.castEnd() - now) / 1000F)
                            : "6.0s");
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
                    ab ? (abilityActive ? CoreTokens.AMBER : CoreTokens.RED) : CoreTokens.ON,
                    name + (ab && abilityActive ? " \u00a7e(active)" : ""),
                    ab ? secs(ABILITY_T, now) : "ready");
            y += h + 9;
            if (abilityShownLive(ab, now)) live += h + 9;
        }
        // DR's status-row slots (2026-11): the class ability [F] (gold while it runs), dash / double jump [J].
        if (DrSlots.active()) {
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
                    slotName(DrSlots.get("ability"), mc) + " [" + DrSlots.abilityKey() + "]",
                    now,
                    preview);
            y = slotBar(
                    g,
                    mc,
                    cx - w / 2,
                    y,
                    w,
                    h,
                    DrSlots.get("artifact"),
                    slotName(DrSlots.get("artifact"), mc),
                    now,
                    false);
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
                    cd ? CoreTokens.RED : CoreTokens.ON,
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
                    CoreTokens.RED,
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
                    CoreTokens.RED_DARK,
                    "PvP Combat",
                    preview && !PVP_T.active(now) ? "8.0s" : secs(PVP_T, now));
            y += h + 9;
            if (PVP_T.active(now)) live += h + 9;
        }
        liveHeight = Math.max(h + 9, live);
        return y;
    }

    /**
     * One DR slot: red + draining on cooldown (learned length; before the first full one an elapsed count-up over a
     * full bar), green "ready" for 2 s once it is back. Returns the next y.
     */
    private static boolean slotShown(DrSlots.Cd c, long now) {
        return c.active || chatActive(c, now) || c.cooling || (c.readyAt > 0 && now - c.readyAt < 2000L);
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
            Painter g,
            Minecraft mc,
            int x,
            int y,
            int w,
            int h,
            DrSlots.Cd c,
            String label,
            long now,
            boolean preview) {
        if (c.active || chatActive(c, now)) {
            bar(g, mc, x, y, w, h, 1F, CoreTokens.AMBER, label, "\u00a7eactive");
            return y + h + 9;
        }
        if (c.cooling) {
            float left = c.secondsLeft();
            String v = left > 0 ? String.format(Locale.ROOT, "%.1fs", left) : Math.round(c.remaining() * 100) + "%";
            bar(g, mc, x, y, w, h, c.remaining(), CoreTokens.RED, label, v);
            return y + h + 9;
        }
        if ((c.readyAt > 0 && now - c.readyAt < 2000L) || preview) {
            bar(g, mc, x, y, w, h, 1F, CoreTokens.ON, label, "ready");
            return y + h + 9;
        }
        return y;
    }

    private static String secs(Timer t, long now) {
        return String.format(Locale.ROOT, "%.1fs", Math.max(0, t.endsAt - now) / 1000F);
    }

    /** Label left and value right on a line above a slim bar. */
    private static void bar(
            Painter g,
            Minecraft mc,
            int x,
            int y,
            int w,
            int h,
            float frac,
            ColourToken colour,
            String label,
            String value) {
        int vw = (int) Math.ceil(mc.font.width(value) * 0.5F);
        // The label gives way to the value: cut with "…" so the two never overlap (the text is drawn at half size).
        int room = (w - vw - 3) * 2;
        String shown = label;
        if (mc.font.width(shown) > room) {
            while (!shown.isEmpty() && mc.font.width(shown + "\u2026") > room)
                shown = shown.substring(0, shown.length() - 1);
            if (shown.endsWith("\u00a7")) shown = shown.substring(0, shown.length() - 1);
            shown = shown.stripTrailing() + "\u2026";
        }
        HudDraw.label(g, "\u00a77" + shown, x, y, 0.5F, false);
        HudDraw.label(g, "\u00a7f" + value, x + w - vw, y, 0.5F, false);
        int by = y + 5;
        g.fill(x - 1, by - 1, w + 2, h + 2, CoreTokens.SCRIM_50);
        g.fill(x, by, w, h, HudTokens.BAR_BACK);
        g.fill(x, by, Math.round(w * frac), h, HudDraw.alpha(colour));
    }

    private AbilityTimers() {}
}
