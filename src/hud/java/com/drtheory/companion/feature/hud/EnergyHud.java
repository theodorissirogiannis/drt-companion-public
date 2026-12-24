package com.drtheory.companion.feature.hud;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.api.v0.HudPhase;
import com.drtheory.companion.api.v0.ui.DataPalettes;
import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.api.v0.ui.UiAnchor;
import com.drtheory.companion.api.v0.ui.UiContribution;
import com.drtheory.companion.api.v0.ui.UiNode;
import com.drtheory.companion.api.v0.ui.UiSurface;
import com.drtheory.companion.api.v0.ui.VanillaPart;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.hud.ProfessionXp;
import com.drtheory.companion.platform.hudtext.DrBarsState;
import com.drtheory.companion.platform.hudtext.DrHudText;
import com.drtheory.companion.platform.item.DrItem;
import com.drtheory.companion.platform.item.DrTags;
import com.drtheory.companion.platform.session.PlayerState;
import com.drtheory.companion.platform.text.Legacy;
import com.drtheory.companion.ui.CoreTokens;
import com.drtheory.companion.ui.PanelDraw;
import com.drtheory.companion.ui.ScaledText;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

/**
 * Around the crosshair. Since the 2026-11 update DR draws ENERGY / MANA as a ring in its glyph HUD (DrBarsState.energy() /
 * mana, frame 0–40; not drawn while full). Before that (and as a fallback) ENERGY was the vanilla XP-bar progress
 * (0–100 % of the level) and MANA the XP level number. Left crescent "(" = energy (green), right crescent ")" = mana (blue); both fill bottom-up over a dark red
 * background and fade out once both are full.
 * Bottom frame row (ActionBar layout), left of centre: DR's "Lv / HP / XP" boss bar as a unit frame (HP bar with % and
 * x / X HP, XP bar with the level badge, % and x / X, hunger). Right of centre: named elite frames (BossBars).
 */
public final class EnergyHud {

    private static final Pattern DIGITS = Pattern.compile("\\d+");

    static final int R = 20, GAP = 12, THICK = 3;
    /** Gap between the screen centre and the frames in the bottom frame row (HP / EXP left, named elites right). */
    static final int FRAME_OFFSET = 4;

    static final int FRAME_W = 132;
    private static float alpha = 0F;
    private static long last = 0;
    /** Mana has no max on the client: the highest level seen (at least 100). */
    private static int maxMana = 100;

    /** On disconnect: the mana maximum, the effect lengths and the profession progress seen so far are forgotten. */
    public static void reset() {
        maxMana = 100;
        EFFECT_MAX.clear();
        ProfessionXp.reset();
    }

    /** Energy as a fraction: DR's ring (full while it is not drawn), else the vanilla XP-bar progress. The crescents and the low-energy tint read it. */
    static float energy(Player p) {
        if (DrBarsState.drHud()) return DrBarsState.energy() >= 0 ? DrBarsState.energy() / 40F : 1F;
        return Math.max(0, Math.min(1, p.experienceProgress));
    }

    /** The elements' layout keys and contribution ids. */
    static final Id PLAYER_ID = Id.of("hud", "player");

    static final Id BUFFS_ID = Id.of("hud", "buffs");
    static final Id FOOD_ID = Id.of("hud", "food");

    /** Not Move HUD elements of their own: the ring and the vignette have no layout key. */
    static final Id RING = Id.of("hud", "energy_ring");

    static final Id TINT = Id.of("hud", "screen_tint");

    /** The room a frame's canvas keeps round its content: 1 px bar surrounds and the icons' 2 px overhang. */
    private static final int PAD = 2;

    /** The ring's canvas: the crescents reach {@code GAP + R / 2 + THICK} left and right of the crosshair and {@code R} up and down. */
    private static final int RING_W = 2 * (GAP + R / 2 + THICK + 1), RING_H = 2 * R + 2;

    /** The low-food bar's canvas, and the room it takes ({@code 1 px} frame round the 90 + 14 px bar). */
    private static final int FOOD_W = 90 + 14 + 1, FOOD_H = 5 + 3;

    /** The energy elements as contributions, in the order they draw. */
    static List<UiContribution> contributions() {
        // The frame's bottom edge: 30 px above the slot row's top (the quest row and the air above it), its left edge
        // FRAME_OFFSET + FRAME_W left of the screen's centre (the hotbar part's top centre); both canvases keep PAD
        // round it.
        UiAnchor frame = UiAnchor.to(
                VanillaPart.HOTBAR,
                UiAnchor.Edge.TOP,
                UiAnchor.Edge.BOTTOM_LEFT,
                -(FRAME_OFFSET + FRAME_W) - PAD,
                PAD - SlotPairs.FRAME_GAP);
        UiAnchor food = UiAnchor.to(
                VanillaPart.CROSSHAIR, UiAnchor.Edge.CENTER, UiAnchor.Edge.TOP_LEFT, -(90 / 2 + 7), R + 8 - 2);
        UiAnchor ring = UiAnchor.to(VanillaPart.CROSSHAIR, UiAnchor.Edge.CENTER, UiAnchor.Edge.CENTER, 0, 0);
        return List.of(
                // The one full-frame contribution: the vignette covers the whole screen and takes no input; with the
                // ring
                // it is fixed, not a Move HUD element.
                UiContribution.of(TINT, UiSurface.OVERLAY, UiAnchor.fill(), 53, EnergyHud::tintModel)
                        .asFixed()
                        .inPhase(HudPhase.PANELS),
                UiContribution.of(PLAYER_ID, UiSurface.OVERLAY, frame, 54, EnergyHud::playerModel)
                        .inPhase(HudPhase.PANELS),
                UiContribution.of(BUFFS_ID, UiSurface.OVERLAY, frame, 55, EnergyHud::buffsModel)
                        .inPhase(HudPhase.PANELS),
                UiContribution.of(FOOD_ID, UiSurface.OVERLAY, food, 56, EnergyHud::foodModel)
                        .inPhase(HudPhase.PANELS),
                UiContribution.of(RING, UiSurface.OVERLAY, ring, 57, EnergyHud::ringModel)
                        .visibleWhen(HudSettings.ENERGY_HUD)
                        .asFixed()
                        .inPhase(HudPhase.PANELS));
    }

    /** What stacks under the HP / XP bars, packed with no gaps (user): hunger, fish buff, beacon, bakery, status effects, profession. */
    private record Stack(
            boolean hunger, boolean fish, boolean beacon, boolean bakery, List<DrHudText.Effect> effs, boolean prof) {

        static Stack of(Player p) {
            boolean ed = HudView.editing();
            return new Stack(
                    HudSettings.HIDE_VANILLA_STATUS.get() && HudSettings.FRAME_FOOD.get() && centreFoodHeight(p) == 0,
                    BuffBar.active(System.currentTimeMillis()) || ed,
                    !PlayerState.activeBeacons().isEmpty() || ed,
                    !PlayerState.activeBakery().isEmpty() || ed,
                    BossBars.statusHidden() ? DrBarsState.effects() : List.of(),
                    professionType(p) != null);
        }

        int rows() {
            return (hunger ? 1 : 0) + buffRows() + effs.size() + (prof ? 1 : 0);
        }

        int buffRows() {
            return (fish ? 1 : 0) + (beacon ? 1 : 0) + (bakery ? 1 : 0);
        }

        /**
         * The frame's height down to its last row: at least the frame's own, taller when more rows than its room stack
         * (the frame's bottom stays on the slot row, so it grows upward).
         */
        int height() {
            return frameHeight(rows());
        }
    }

    /** The frame's height with {@code rows} rows under its HP / XP bars. */
    static int frameHeight(int rows) {
        return Math.max(FRAME_H, HUNGER_Y + rows * ROW);
    }

    /** The buffs canvas's content height: from the first buff row down to the frame's bottom edge. */
    static int buffsRoom(int rows, int hungerRows) {
        return frameHeight(rows) - HUNGER_Y - hungerRows * ROW;
    }

    private static boolean shown(Minecraft mc) {
        return mc.player != null && !mc.player.isSpectator();
    }

    private static UiNode playerModel() {
        Minecraft mc = Minecraft.getInstance();
        if (!shown(mc)) return null;
        Player p = mc.player;
        Stack s = Stack.of(p);
        return new UiNode.Canvas(
                "player", FRAME_W + 2 * PAD, s.height() + 2 * PAD, (g, w, h, pt) -> drawPlayer(g, p, s));
    }

    /** The frame, the hunger row, the room of the buff rows (their own element), the status effects and the profession. */
    private static void drawPlayer(Painter g, Player p, Stack s) {
        long now = System.currentTimeMillis();
        DrBarsState.Player pl =
                DrBarsState.player() != null ? DrBarsState.player() : HudView.editing() ? sample() : null;
        if (pl != null) playerFrame(g, pl, PAD, PAD);
        int y = PAD + HUNGER_Y;
        if (s.hunger()) {
            hungerBar(g, p, PAD, y, FRAME_W);
            y += ROW;
        }
        y += s.buffRows() * ROW;
        for (DrHudText.Effect e : s.effs()) {
            effectBar(g, e, PAD, y, now);
            y += ROW;
        }
        if (s.prof()) professionBar(g, p, PAD, y);
        forgetEffects(s.effs());
    }

    /**
     * The timed buffs, their own Move HUD element: where they stack under the frame by default. The canvas runs from the first
     * buff row down to the frame's bottom edge (the status effects and the profession below the buffs take that room), so
     * the same bottom anchor as the frame's puts the rows where they stacked.
     */
    private static UiNode buffsModel() {
        Minecraft mc = Minecraft.getInstance();
        if (!shown(mc)) return null;
        Stack s = Stack.of(mc.player);
        if (s.buffRows() == 0) return null;
        int h = buffsRoom(s.rows(), s.hunger() ? 1 : 0);
        return new UiNode.Canvas("buffs", FRAME_W + 2 * PAD, h + 2 * PAD, (g, w, ch, pt) -> drawBuffs(g, s));
    }

    private static void drawBuffs(Painter g, Stack s) {
        int y = PAD;
        if (s.fish()) {
            buffBar(g, PAD, y);
            y += ROW;
        }
        if (s.beacon()) {
            beaconBar(g, PAD, y);
            y += ROW;
        }
        if (s.bakery()) bakeryBar(g, PAD, y);
    }

    private static UiNode foodModel() {
        Minecraft mc = Minecraft.getInstance();
        if (!shown(mc) || !centreFoodShown(mc.player)) return null;
        Player p = mc.player;
        return new UiNode.Canvas("food", FOOD_W, FOOD_H, (g, w, h, pt) -> hungerBar(g, p, 0, 2, 90 + 14));
    }

    private static UiNode tintModel() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.player.isSpectator()) return null;
        Player p = mc.player;
        // A full-frame canvas: the one thing here that is the whole screen.
        return new UiNode.Canvas(
                "screen_tint", UiNode.Canvas.FRAME, UiNode.Canvas.FRAME, (g, w, h, pt) -> screenTint(g, p, w, h));
    }

    private static UiNode ringModel() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.player.isSpectator()) return null;
        Player p = mc.player;
        return new UiNode.Canvas("energy_ring", RING_W, RING_H, (g, w, h, pt) -> drawRing(g, p, w / 2, h / 2));
    }

    /** The two crescents round {@code (cx, cy)}, once the fade says they show. */
    private static void drawRing(Painter g, Player p, int cx, int cy) {
        float energy = energy(p), mana;
        if (DrBarsState.drHud()) {
            mana = DrBarsState.mana() >= 0 ? DrBarsState.mana() / 40F : 1F;
        } else {
            maxMana = Math.max(maxMana, p.experienceLevel);
            mana = Math.max(0, Math.min(1, p.experienceLevel / (float) maxMana));
        }
        long now = System.currentTimeMillis();
        float step = last == 0 ? 0 : Math.min(0.1F, (now - last) / 1000F);
        last = now;
        boolean full = energy >= 0.99F && mana >= 1F;
        // Full → fade out over ~0.6 s; draining → fade in over ~0.15 s.
        alpha = full ? Math.max(0F, alpha - step / 0.6F) : Math.min(1F, alpha + step / 0.15F);
        if (alpha <= 0.01F) return;
        int a = (int) (alpha * 255), ea = (int) (alpha * 0xA0);
        ColourToken green = HudTokens.RING_ENERGY.withAlphaByte(a),
                blue = HudTokens.RING_MANA.withAlphaByte(a),
                empty = HudTokens.RING_EMPTY.withAlphaByte(ea);
        for (int dy = -R; dy <= R; dy++) {
            // Filled from the bottom: row fraction 0 at the bottom, 1 at the top.
            float frac = (R - dy) / (float) (2 * R);
            int bulge = (int) Math.round(Math.sqrt(R * R - dy * dy) * 0.5);
            int lx = cx - GAP - bulge, rx = cx + GAP + bulge;
            g.fill(lx - THICK, cy + dy, THICK, 1, frac <= energy ? green : empty);
            g.fill(rx, cy + dy, THICK, 1, frac <= mana ? blue : empty);
        }
    }

    /** One row under the HP / XP bars (hunger, buffs, effects, profession): 5 px bar + 5 px gap (icons clear the row above). */
    static final int ROW = 10;

    /** Frame rows: class 7 + HP 11 + 2 + XP 9 + 3 + hunger 5 + 3 + fish buff 5 + 3 + profession bar 7. */
    static final int HUNGER_Y = 34, HUNGER_H = 5, PROF_H = 7, FRAME_H = 73;

    private static ItemStack FOOD_ICON;

    private static DrBarsState.Player sample() {
        DrBarsState.Player s = new DrBarsState.Player();
        s.level = 29;
        s.cls = "Preview";
        s.area = "Cyrene";
        s.region = "Cyrene Plains";
        s.zone = "wild";
        s.hp = 487;
        s.hpMax = 523;
        s.xpPct = 41;
        s.progress = 0.93F;
        return s;
    }

    // ------------------------------------------------------------------ status effects

    /** Debuffs (red row); omens amber; everything else a buff (green). */
    private static final Set<String> DEBUFFS = Set.of(
            "slowness",
            "weakness",
            "poison",
            "wither",
            "blindness",
            "nausea",
            "darkness",
            "mining_fatigue",
            "unluck",
            "levitation",
            "glowing");
    /** Effect → the largest seconds-left seen since it appeared (the bar's full length). */
    private static final Map<String, Integer> EFFECT_MAX = new HashMap<>();

    /**
     * A status effect from DR's status row as a row like the buff rows: DR's icon, its name, a draining bar and the
     * seconds left (DR shows the seconds only under 100 s; above that the bar is full and reads "1m+").
     */
    private static void effectBar(Painter g, DrHudText.Effect e, int x, int y, long now) {
        int secs = DIGITS.matcher(e.value()).matches() ? Integer.parseInt(e.value()) : -1;
        int max = Math.max(secs, EFFECT_MAX.getOrDefault(e.name, secs));
        if (secs >= 0) EFFECT_MAX.put(e.name, max);
        float frac = secs < 0 ? 1F : max > 0 ? secs / (float) max : 0F;
        ColourToken colour = DEBUFFS.contains(e.name)
                ? CoreTokens.RED
                : e.name.endsWith("omen") ? CoreTokens.AMBER : CoreTokens.GREEN;
        g.pushPose();
        g.translate(x + 2, y - 2);
        g.scale(0.55F, 0.55F);
        drawEffect(g, e, 0, -2);
        g.popPose();
        row(g, x, y, frac, colour, e.pretty(), secs < 0 ? "1m+" : secs + "s");
    }

    /** An effect icon and value; returns its width. */
    static int drawEffect(Painter g, DrHudText.Effect e, int x, int y) {
        Component icon = e.glyph();
        g.text(icon, x, y + 2, CoreTokens.WHITE, false);
        int w = Math.max(9, g.width(icon));
        String v = e.value();
        if (v.isEmpty()) return w;
        g.pushPose();
        g.translate(x + w, y + 4);
        g.scale(0.55F, 0.55F);
        g.text(Component.literal("\u00a7f" + v), 0, 0, CoreTokens.WHITE, true);
        g.popPose();
        return w + (int) Math.ceil(g.width(Component.literal(v)) * 0.55F) + 1;
    }

    /** As {@link DrHudText#drawArrow} on a {@link Painter}: a solid white arrow with a 2 px black outline. */
    static void drawArrow(Painter g, DrHudText.Effect e, int x, int cy) {
        Component icon = e.glyph();
        g.pushPose();
        g.translate(x, cy);
        g.scale(1.25F, 1.25F);
        for (int[] o : ARROW_OUTLINE) g.text(icon, o[0], -2 + o[1], CoreTokens.BLACK, false);
        g.text(icon, 0, -2, CoreTokens.WHITE, false);
        g.popPose();
    }

    private static final int[][] ARROW_OUTLINE = {
        {-1, -1}, {0, -1}, {1, -1}, {-1, 0}, {1, 0}, {-1, 1}, {0, 1}, {1, 1}, {-2, 0}, {2, 0}, {0, -2}, {0, 2}
    };

    /** Effects gone from DR's row: forget their full length. */
    private static void forgetEffects(List<DrHudText.Effect> fx) {
        if (EFFECT_MAX.isEmpty()) return;
        Set<String> now = new HashSet<>();
        for (DrHudText.Effect e : fx) now.add(e.name);
        EFFECT_MAX.keySet().retainAll(now);
    }

    /** A slim row bar right of a 14 px icon column: text left (shrunk to fit), value right. */
    private static void row(Painter g, int x, int y, float frac, ColourToken colour, String text, String value) {
        int bx = x + 14, w = FRAME_W - 14;
        g.fill(bx - 1, y - 1, w + 2, HUNGER_H + 2, CoreTokens.SCRIM_50);
        g.fill(bx, y, w, HUNGER_H, HudTokens.BAR_BACK);
        g.fill(bx, y, Math.round(w * Math.max(0, Math.min(1, frac))), HUNGER_H, alpha(colour));
        int vw = (int) Math.ceil(g.width(Component.literal(value)) * 0.5F);
        label(g, "\u00a7f" + value, bx + w - 2 - vw, y, 0.5F, false);
        PanelDraw.fitLabel(g, "\u00a7f" + text, bx + 2, y, w - vw - 8, 0.5F);
    }

    // ------------------------------------------------------------------ profession bar

    /**
     * Held pickaxe / spear: a mini XP bar like the player's. % = the tooltip's XP bar (green segments out of the total,
     * exact to 2 %); x = the item's dr:xp; X = the level's total from a profession EXP line read at that level (none is saved).
     */
    /** "mining" / "fishing" when a pickaxe / rod / spear is in hand, else null. */
    private static String professionType(Player p) {
        String type = DrItem.str(p.getMainHandItem(), DrTags.TYPE);
        return "PICKAXE".equals(type)
                ? "mining"
                : "FISHING_ROD".equals(type) || "FISHING_SPEAR".equals(type) ? "fishing" : null;
    }

    private static void professionBar(Painter g, Player p, int x, int y) {
        ItemStack held = p.getMainHandItem();
        String prof = professionType(p);
        if (prof == null) return;
        int level = DrItem.num(held, DrTags.LEVEL, 0);
        long cur = DrItem.num(held, DrTags.XP, 0);
        long max = ProfessionXp.knownMax(ProfessionXp.of(prof), level, cur);
        float frac = loreXpFraction(held);
        // Final stage (LVL 20): the tooltip has no XP bar and the tool earns no more XP — full bar, "MAX".
        boolean maxed = frac < 0 && level >= 20;
        if (maxed) frac = 1F;
        else if (frac < 0) frac = max > 0 ? Math.min(1F, cur / (float) max) : 0F;
        int badge = 12;
        ScaledText.icon(g, held, x, y - 2, 0.6F);
        String lv = String.valueOf(level);
        g.fill(x + badge - 1, y - 1, 13, PROF_H + 2, CoreTokens.SCRIM_50);
        label(
                g,
                "\u00a7e" + lv,
                x + badge + 6 - (int) (g.width(Component.literal(lv)) * 0.55F / 2),
                y + 1,
                0.55F,
                false);
        bar(
                g,
                x + badge + 14,
                y,
                FRAME_W - badge - 14,
                PROF_H,
                frac,
                alpha(HudTokens.PROF_BAR_DARK),
                alpha(HudTokens.PROF_BAR_LIGHT),
                maxed ? "MAX" : Math.round(frac * 100) + "%",
                maxed ? "" : max > 0 ? String.format("%,d / %,d", cur, max) : String.format("%,d XP", cur));
    }

    /** "XP: §a||||§c||||…" → filled / total segments, or -1 when the lore has no XP bar. */
    private static float loreXpFraction(ItemStack st) {
        ItemLore lore = st.get(DataComponents.LORE);
        if (lore == null) return -1;
        for (Component c : lore.lines()) {
            String raw = Legacy.of(c);
            if (!c.getString().trim().startsWith("XP:")) continue;
            int filled = 0, total = 0;
            boolean green = false;
            for (int i = 0; i < raw.length(); i++) {
                char ch = raw.charAt(i);
                if (ch == '\u00a7' && i + 1 < raw.length()) {
                    green = raw.charAt(i + 1) == 'a';
                    i++;
                    continue;
                }
                if (ch == '|') {
                    total++;
                    if (green) filled++;
                }
            }
            return total == 0 ? -1 : filled / (float) total;
        }
        return -1;
    }

    // ------------------------------------------------------------------ low HP

    /**
     * Low HP or energy: a soft vignette around the screen edges (energy: the bottom edge only), see {@link ScreenTint}. HP comes from DR's Lv / HP boss
     * bar (x / X HP), vanilla health as a fallback; energy from the same source as the crescents.
     */
    private static void screenTint(Painter g, Player p, int w, int h) {
        if (p.isDeadOrDying()) return;
        DrBarsState.Player pl = DrBarsState.player();
        float hp =
                pl != null && pl.hpMax > 0 ? pl.hp / (float) pl.hpMax : p.getHealth() / Math.max(1F, p.getMaxHealth());
        ScreenTint.Tint t = ScreenTint.pick(
                HudSettings.LOW_HP_TINT.get(),
                hp,
                HudSettings.LOW_ENERGY_TINT.get(),
                energy(p),
                System.currentTimeMillis());
        if (t == null) return;
        int rgb = t.rgb(), maxA = t.maxAlpha();
        int bands = 16, step = Math.max(2, Math.min(w, h) / 48);
        for (int i = 0; i < bands; i++) {
            float f = 1F - i / (float) bands;
            int a = (int) (maxA * f * f);
            if (a <= 0) continue;
            ColourToken c = DataPalettes.tint(rgb, a);
            int o = i * step;
            g.fill(o, h - o - step, w - 2 * o, step, c); // bottom
            if (t.bottomOnly()) continue;
            g.fill(o, o, w - 2 * o, step, c); // top
            g.fill(o, o + step, step, h - 2 * o - 2 * step, c); // left
            g.fill(w - o - step, o + step, step, h - 2 * o - 2 * step, c); // right
        }
    }

    // ------------------------------------------------------------------ low food / fish buff

    /**
     * Height the low-food bar takes under the crosshair for real (0 when food is above 10 or the feature is off). Things placed under it (the
     * cooldown bars, the Ready icons, the hunger row of the frame) use this, never the editor's sample bar, so they sit in the editor where they sit in the game.
     */
    static int centreFoodHeight(Player p) {
        boolean low = lowFood(p.getFoodData().getFoodLevel(), DrBarsState.drHud(), DrBarsState.energy());
        return HudSettings.HIDE_VANILLA_STATUS.get() && HudSettings.FOOD_WARNING.get() && low ? HUNGER_H + 8 : 0;
    }

    /**
     * Whether the food level calls for the low-food bar under the crosshair: 10 food or below, but not while energy is empty (DR empties
     * the food bar then, so its 0 says nothing about hunger). {@code ring} is DR's energy ring frame (0..40, -1 while not drawn).
     */
    static boolean lowFood(int food, boolean drHud, int ring) {
        return food <= 10 && !(drHud && ring == 0);
    }

    /** Whether the low-food bar is drawn: for real, or as a sample in the Move HUD editor. */
    private static boolean centreFoodShown(Player p) {
        return centreFoodHeight(p) > 0
                || (HudView.editing() && HudSettings.HIDE_VANILLA_STATUS.get() && HudSettings.FOOD_WARNING.get());
    }

    private static ItemStack BEACON_ICON, BAKERY_ICON;

    /** Beacon buffs ("Beacon Buff: +16% vs. MONSTERS (2m)"): cyan row under the fish buff. */
    private static void beaconBar(Painter g, int x, int y) {
        if (BEACON_ICON == null) BEACON_ICON = new ItemStack(Items.BEACON);
        timedBuffBar(g, x, y, PlayerState.activeBeacons(), BEACON_ICON, HudTokens.BEACON_BAR, "+16% vs. MONSTERS");
    }

    /** Bakery buffs (baked goods): warm row under the beacon buff. */
    private static void bakeryBar(Painter g, int x, int y) {
        if (BAKERY_ICON == null) BAKERY_ICON = new ItemStack(Items.BREAD);
        timedBuffBar(g, x, y, PlayerState.activeBakery(), BAKERY_ICON, HudTokens.BAKERY_BAR, "Bakery buff");
    }

    /** Newest-ending buff of a list as a slim bar (icon, buff text, time left; "+N" when several are active). */
    private static void timedBuffBar(
            Painter g,
            int x,
            int y,
            List<PlayerState.Buff> active,
            ItemStack icon,
            ColourToken colour,
            String previewText) {
        long now = System.currentTimeMillis();
        if (active.isEmpty() && !HudView.editing()) return;
        PlayerState.Buff b = active.isEmpty() ? null : active.get(0);
        float frac = b != null ? Math.max(0, Math.min(1, (b.end - now) / (float) (b.end - b.start))) : 0.6F;
        // Bakery: no food name, the food itself as the icon (user); fish keep their "Luck fish" source.
        boolean food = icon == BAKERY_ICON;
        ScaledText.icon(g, food ? FoodIcons.of(b != null ? b.text : "30% DEX MULTIPLIER") : icon, x + 2, y - 2, 0.5F);
        long left = b != null ? (b.end - now) / 1000L : 95;
        String t = (left >= 60 ? left / 60 + "m " : "") + left % 60 + "s"
                + (active.size() > 1 ? " +" + (active.size() - 1) : "");
        String desc = b != null
                ? (!food && b.source != null ? b.source + (b.text.isEmpty() ? "" : " \u00b7 ") : "") + b.text
                : food ? "30% DEX MULTIPLIER, +3% EXECUTE" : previewText;
        row(g, x, y, frac, colour, desc, t);
    }

    /** Luck / Agility fish buff — same row style as the bakery / beacon rows: fish icon, "Luck fish · stats", time left. */
    private static void buffBar(Painter g, int x, int y) {
        long now = System.currentTimeMillis();
        boolean active = BuffBar.active(now);
        if (!active && !HudView.editing()) return;
        String k = active ? BuffBar.kind() : "Agility";
        PlayerState.Buff b = null;
        if (active) {
            b = new PlayerState.Buff(
                    BuffBar.text() == null ? "" : BuffBar.text(), BuffBar.startedAt(), BuffBar.endsAt());
            b.source = k + " fish";
        }
        timedBuffBar(
                g,
                x,
                y,
                b == null ? List.of() : List.of(b),
                BuffBar.icon(k),
                active ? DataPalettes.buff(k, BuffBar.colour()) : CoreTokens.GREEN,
                "Agility fish \u00b7 +12% MOVEMENT SPEED");
    }

    /**
     * Hunger replaces the vanilla drumsticks: a slim orange bar (food level / 20) with a thin gold line on top for
     * saturation, a drumstick in the badge column and "16 / 20" at the right; it pulses red when you can't sprint (≤ 6).
     */
    private static void hungerBar(Painter g, Player p, int x, int y, int frameW) {
        int food = p.getFoodData().getFoodLevel();
        float sat = p.getFoodData().getSaturationLevel();
        if (FOOD_ICON == null) FOOD_ICON = new ItemStack(Items.COOKED_BEEF);
        ScaledText.icon(g, FOOD_ICON, x + 1, y - 2, 0.6F);
        int bx = x + 14, w = frameW - 14;
        boolean low = food <= 6 && (System.currentTimeMillis() / 400) % 2 == 0;
        g.fill(bx - 1, y - 1, w + 2, HUNGER_H + 2, CoreTokens.SCRIM_50);
        g.fill(bx, y, w, HUNGER_H, HudTokens.BAR_BACK);
        g.fill(bx, y, Math.round(w * food / 20F), HUNGER_H, alpha(low ? CoreTokens.RED_STRONG : HudTokens.AMBER_DARK));
        g.fill(bx, y, Math.round(w * Math.min(20F, sat) / 20F), 1, alpha(HudTokens.SATURATION));
        String t = food + " / 20";
        label(g, "\u00a7f" + t, bx + w - 2 - (int) Math.ceil(g.width(Component.literal(t)) * 0.5F), y, 0.5F, false);
    }

    /**
     * WoW-style unit frame, left edge at x, top at `top` (the frame row's top):
     *   Rogue
     *   [ 84%                 487 / 523 HP ]
     *   (29)[ 15%              462 / 1,558 ]
     */
    private static void playerFrame(Painter g, DrBarsState.Player pl, int x, int top) {
        int hpH = 11, xpH = 9, badge = 12;
        int hpY = top + 7, xpY = hpY + hpH + 2;
        // "Rogue · Neutral": class and PvP alignment (from chat). The region, sub-region and coordinates are the
        // minimap's caption now.
        StringBuilder head = new StringBuilder();
        if (pl.cls != null && !pl.cls.isEmpty()) head.append("§6").append(pl.cls);
        String align = PlayerState.alignment();
        if (align != null)
            head.append(head.length() > 0 ? " §8· " : "")
                    .append(PlayerState.alignmentColour(align))
                    .append(align);
        Minecraft mc = Minecraft.getInstance();
        PanelDraw.fitLabel(
                g, head.toString(), x + 1, top, FRAME_W - 2, 0.65F); // shrinks with the frame instead of sticking out
        float hpFrac = pl.hpMax > 0 ? pl.hp / (float) pl.hpMax : DrBarsState.liveProgress(pl.barId, pl.progress);
        String hpPct = Math.round(hpFrac * 100) + "%";
        String hpText = String.format("%,d / %,d HP", pl.hp, pl.hpMax);
        if (pl.over > 0) hpText += String.format(" \u00a76+%,d", pl.over);
        bar(g, x, hpY, FRAME_W, hpH, hpFrac, alpha(HudTokens.BAR_GREEN_DARK), alpha(HudTokens.HP_GREEN), hpPct, hpText);
        overhealth(g, x, hpY, FRAME_W, hpH, hpFrac, pl.hpMax > 0 ? pl.over / (float) pl.hpMax : 0F);
        // DR's element charge on you (fills as you get hit; the debuff lands when full): a strip along the HP bar's
        // foot,
        // read from your own nameplate.
        DrHudText.Plate own = mc.player != null ? MobHealthHud.plate(mc.player) : null;
        if (own != null) MobHealthHud.chargeStrip(g, x, hpY + hpH - 2, FRAME_W, 2, own);
        if (!HudSettings.FRAME_XP.get()) return; // XP bar under the HP bar switched off (user toggle)
        // Level badge left of the XP bar.
        g.fill(x - 1, xpY - 2, badge + 2, xpH + 3, CoreTokens.SCRIM_50);
        g.fill(x, xpY - 1, badge, xpH + 1, HudTokens.XP_BADGE);
        String lv = pl.level > 0 ? String.valueOf(pl.level) : "?";
        float ls = lv.length() > 2 ? 0.55F : 0.7F;
        label(g, "§e" + lv, x + badge / 2 - (int) (g.width(Component.literal(lv)) * ls / 2), xpY + 1, ls, false);
        // Chat x / X only while it agrees with the boss bar's % (a level-up or a missed line makes it stale).
        // DR's 2026-11 HUD shows no XP %: unknown (-1) until the vanilla XP bar or an EXP line gives one.
        long cur = PlayerState.xpCur(), max = PlayerState.xpMax();
        boolean known = pl.xpPct >= 0;
        boolean fresh = known && max > 0 && Math.abs(100.0 * cur / max - pl.xpPct) <= 3;
        bar(
                g,
                x + badge + 2,
                xpY,
                FRAME_W - badge - 2,
                xpH,
                known ? pl.xpPct / 100F : 0F,
                alpha(HudTokens.XP_BAR_DARK),
                alpha(HudTokens.XP_BAR_LIGHT),
                known ? pl.xpPct + "%" : "XP ?",
                fresh ? String.format("%,d / %,d", cur, max) : "");
    }

    /** Frame fills are translucent so the world stays visible behind them (user). */
    static final int FILL_ALPHA = 0xA0;

    /**
     * Overhealth on an HP bar, one look for every frame (player, target, elite, the cards over heads): gold edges, top
     * and bottom, after the health fill (over its right end when health is full), `over` as a share of the bar.
     */
    static void overhealth(Painter g, int x, int y, int w, int h, float hpFrac, float over) {
        if (over <= 0) return;
        int ow = Math.max(1, Math.round(w * Math.min(1F, over))),
                hx = x + Math.round(w * Math.max(0F, Math.min(1F, hpFrac)));
        int ox = Math.min(x + w - ow, hx), e = h >= 9 ? 2 : 1;
        g.fill(ox, y, ow, e, alpha(HudTokens.HIGHLIGHT_GOLD));
        g.fill(ox, y + h - e, ow, e, alpha(HudTokens.HIGHLIGHT_GOLD));
    }

    /** " +2,566" in gold: overhealth as HP (share × max), empty when none or the max is unknown. */
    static String overText(float over, int max) {
        return over > 0 && max > 0 ? String.format(" \u00a76+%,d", Math.round(over * max)) : "";
    }

    /** The token at the frame fills' alpha: a token derived from the themeable one. */
    public static ColourToken alpha(ColourToken t) {
        return t.withAlphaByte(FILL_ALPHA);
    }

    /** Framed bar: two-tone fill (darker lower half), % left and value right inside. */
    public static void bar(
            Painter p,
            int x,
            int y,
            int w,
            int h,
            float frac,
            ColourToken dark,
            ColourToken light,
            String left,
            String right) {
        p.fill(x - 1, y - 1, w + 2, h + 2, CoreTokens.SCRIM_50);
        p.fill(x, y, w, h, HudTokens.BAR_BACK);
        int fw = Math.round(w * Math.max(0, Math.min(1, frac)));
        p.fill(x, y, fw, h / 2, light);
        p.fill(x, y + h / 2, fw, h - h / 2, dark);
        float sc = h >= 11 ? 0.7F : 0.6F;
        int ty = y + (h - (int) (8 * sc)) / 2;
        label(p, left, x + 2, ty, sc, false);
        if (!right.isEmpty())
            label(p, right, x + w - 2 - (int) Math.ceil(p.width(Component.literal(right)) * sc), ty, sc, false);
    }

    /** A label at scale {@code sc} with its top-left at (x, y). */
    public static void label(Painter p, String s, int x, int y, float sc, boolean noShadow) {
        p.pushScale(x, y, sc);
        p.text(Component.literal(s), x, y, CoreTokens.WHITE, !noShadow);
        p.popScale();
    }

    private EnergyHud() {}
}
