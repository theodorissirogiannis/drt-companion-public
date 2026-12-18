package com.drtheory.companion.feature.hud;

import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.platform.item.DrItem;
import com.drtheory.companion.platform.item.DrTags;
import com.drtheory.companion.platform.text.Legacy;
import com.drtheory.companion.ui.PanelDraw;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

/**
 * Around the crosshair. Since the 2026-11 update DR draws ENERGY / MANA as a ring in its glyph HUD (BossBars.energy() /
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
        PROF_XP.clear();
    }

    /** Energy as a fraction: DR's ring (full while it is not drawn), else the vanilla XP-bar progress. The crescents and the low-energy tint read it. */
    static float energy(Player p) {
        if (BossBars.drHud()) return BossBars.energy() >= 0 ? BossBars.energy() / 40F : 1F;
        return Math.max(0, Math.min(1, p.experienceProgress));
    }

    public static void render(GuiGraphicsExtractor g, DeltaTracker dt) {
        Minecraft mc = Minecraft.getInstance();
        Player p = mc.player;
        if (p == null || p.isSpectator() || HudPos.hiddenByScreen(mc)) return;
        int cx = g.guiWidth() / 2, cy = g.guiHeight() / 2;
        screenTint(g, p);
        int ftop = ActionBar.frameTop(g);
        // Rows under the HP / XP bars, packed with no gaps (user): hunger, fish buff, beacon, bakery, status effects,
        // profession. More rows than the frame's room → the whole frame moves up by the overflow.
        long now = System.currentTimeMillis();
        boolean ed = HudPos.editing();
        boolean hunger = Settings.HIDE_VANILLA_STATUS.get() && Settings.FRAME_FOOD.get() && centreFoodHeight(p) == 0;
        boolean fish = BuffBar.active(now) || ed;
        boolean beacon = !PlayerState.activeBeacons().isEmpty() || ed,
                bakery = !PlayerState.activeBakery().isEmpty() || ed;
        List<DrHudText.Effect> effs = BossBars.statusHidden() ? BossBars.effects() : List.of();
        boolean prof = professionType(p) != null;
        // The frame's position follows the rows that are really there; the Move HUD's sample rows hang below it, so the
        // box sits where the game puts it.
        int rows = (hunger ? 1 : 0)
                + (BuffBar.active(now) ? 1 : 0)
                + (!PlayerState.activeBeacons().isEmpty() ? 1 : 0)
                + (!PlayerState.activeBakery().isEmpty() ? 1 : 0)
                + effs.size()
                + (prof ? 1 : 0);
        ftop -= Math.max(0, rows * ROW - (FRAME_H - HUNGER_Y));
        HudPos.push(g, "player");
        BossBars.Player pl = BossBars.player() != null ? BossBars.player() : ed ? sample() : null;
        if (pl != null) playerFrame(g, mc.font, pl, fx0x(cx), ftop);
        int y = ftop + HUNGER_Y;
        // Hunger sits under the XP bar — at 10 food or below it moves under the crosshair instead (user).
        if (hunger) {
            hungerBar(g, mc.font, p, fx0x(cx), y, FRAME_W);
            y += ROW;
        }
        // The timed buffs are their own Move HUD element ("buffs"), drawn where they stack under the frame by default,
        // with the mod's frame or with vanilla's HP.
        int by = y;
        if (fish || beacon || bakery) {
            HudPos.pop(g);
            HudPos.push(g, "buffs");
            if (fish) {
                buffBar(g, mc.font, fx0x(cx), y);
                y += ROW;
            }
            if (beacon) {
                beaconBar(g, mc.font, fx0x(cx), y);
                y += ROW;
            }
            if (bakery) {
                bakeryBar(g, mc.font, fx0x(cx), y);
                y += ROW;
            }
            HudPos.pop(g);
            HudPos.bounds("buffs", fx0x(cx), by, FRAME_W, y - by);
            HudPos.push(g, "player");
        } else HudPos.bounds("buffs", 0, 0, 0, 0);
        for (DrHudText.Effect e : effs) {
            effectBar(g, mc.font, e, fx0x(cx), y, now);
            y += ROW;
        }
        if (prof) {
            professionBar(g, mc.font, p, fx0x(cx), y);
            y += ROW;
        }
        HudPos.pop(g);
        HudPos.bounds("player", fx0x(cx), ftop, FRAME_W, Math.max(FRAME_H, y - ftop));
        forgetEffects(effs);
        centreFood(g, mc, p, cx, cy);
        if (!Settings.ENERGY_HUD.get()) return;
        float energy = energy(p), mana;
        if (BossBars.drHud()) {
            mana = BossBars.mana() >= 0 ? BossBars.mana() / 40F : 1F;
        } else {
            maxMana = Math.max(maxMana, p.experienceLevel);
            mana = Math.max(0, Math.min(1, p.experienceLevel / (float) maxMana));
        }
        now = System.currentTimeMillis();
        float step = last == 0 ? 0 : Math.min(0.1F, (now - last) / 1000F);
        last = now;
        boolean full = energy >= 0.99F && mana >= 1F;
        // Full → fade out over ~0.6 s; draining → fade in over ~0.15 s.
        alpha = full ? Math.max(0F, alpha - step / 0.6F) : Math.min(1F, alpha + step / 0.15F);
        if (alpha <= 0.01F) return;
        int a = (int) (alpha * 255) << 24;
        int green = a | 0x4ADE80, blue = a | 0x60A5FA, empty = (int) (alpha * 0xA0) << 24 | 0x7F1D1D;
        for (int dy = -R; dy <= R; dy++) {
            // Filled from the bottom: row fraction 0 at the bottom, 1 at the top.
            float frac = (R - dy) / (float) (2 * R);
            int bulge = (int) Math.round(Math.sqrt(R * R - dy * dy) * 0.5);
            int lx = cx - GAP - bulge, rx = cx + GAP + bulge;
            g.fill(lx - THICK, cy + dy, lx, cy + dy + 1, frac <= energy ? green : empty);
            g.fill(rx, cy + dy, rx + THICK, cy + dy + 1, frac <= mana ? blue : empty);
        }
    }

    /** One row under the HP / XP bars (hunger, buffs, effects, profession): 5 px bar + 5 px gap (icons clear the row above). */
    static final int ROW = 10;

    private static int fx0x(int cx) {
        return cx - FRAME_OFFSET - FRAME_W;
    }

    /** Frame rows: class 7 + HP 11 + 2 + XP 9 + 3 + hunger 5 + 3 + fish buff 5 + 3 + profession bar 7. */
    static final int HUNGER_Y = 34, HUNGER_H = 5, PROF_H = 7, FRAME_H = 73;

    private static ItemStack FOOD_ICON;

    private static BossBars.Player sample() {
        BossBars.Player s = new BossBars.Player();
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
    private static void effectBar(GuiGraphicsExtractor g, Font font, DrHudText.Effect e, int x, int y, long now) {
        int secs = DIGITS.matcher(e.value()).matches() ? Integer.parseInt(e.value()) : -1;
        int max = Math.max(secs, EFFECT_MAX.getOrDefault(e.name, secs));
        if (secs >= 0) EFFECT_MAX.put(e.name, max);
        float frac = secs < 0 ? 1F : max > 0 ? secs / (float) max : 0F;
        int colour = DEBUFFS.contains(e.name) ? 0xFFEF4444 : e.name.endsWith("omen") ? 0xFFF59E0B : 0xFF22C55E;
        g.pose().pushMatrix();
        g.pose().translate(x + 2, y - 2);
        g.pose().scale(0.55F, 0.55F);
        DrHudText.drawEffect(g, font, e, 0, -2);
        g.pose().popMatrix();
        row(g, font, x, y, frac, colour, e.pretty(), secs < 0 ? "1m+" : secs + "s");
    }

    /** Effects gone from DR's row: forget their full length. */
    private static void forgetEffects(List<DrHudText.Effect> fx) {
        if (EFFECT_MAX.isEmpty()) return;
        Set<String> now = new HashSet<>();
        for (DrHudText.Effect e : fx) now.add(e.name);
        EFFECT_MAX.keySet().retainAll(now);
    }

    /** A slim row bar right of a 14 px icon column: text left (shrunk to fit), value right. */
    private static void row(
            GuiGraphicsExtractor g, Font font, int x, int y, float frac, int colour, String text, String value) {
        int bx = x + 14, w = FRAME_W - 14;
        g.fill(bx - 1, y - 1, bx + w + 1, y + HUNGER_H + 1, 0x80000000);
        g.fill(bx, y, bx + w, y + HUNGER_H, 0x60151821);
        g.fill(bx, y, bx + Math.round(w * Math.max(0, Math.min(1, frac))), y + HUNGER_H, alpha(colour));
        int vw = (int) Math.ceil(font.width(value) * 0.5F);
        label(g, font, "\u00a7f" + value, bx + w - 2 - vw, y, 0.5F, false);
        PanelDraw.fitLabel(g, font, "\u00a7f" + text, bx + 2, y, w - vw - 8, 0.5F);
    }

    // ------------------------------------------------------------------ profession bar

    /** The last "+ N EXP ... [x/y]" reading per profession: the held tool's level then, and the level's total. Never saved. */
    record XpReading(int level, long max) {}

    private static final Map<String, XpReading> PROF_XP = new HashMap<>();

    /** Profession EXP line: remember the level's total for the x / X label, for the tool level held now only. */
    public static void profXp(String prof, long cur, long max) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null) return;
        int level = DrItem.num(mc.player.getMainHandItem(), DrTags.LEVEL, 0);
        // A level-up line reports the old level's total: only totals the current XP fits under count.
        if (level > 0 && cur <= max) PROF_XP.put(prof, new XpReading(level, max));
    }

    /**
     * The XP total to show beside {@code cur}: the one read at this very level, and never one below {@code cur} (a total that the XP has
     * passed belongs to another level or an old reading). 0 when unknown: the bar then shows the XP alone.
     */
    static long knownMax(XpReading r, int level, long cur) {
        return r != null && r.level() == level && r.max() >= cur && r.max() > 0 ? r.max() : 0;
    }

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

    private static void professionBar(GuiGraphicsExtractor g, Font font, Player p, int x, int y) {
        ItemStack held = p.getMainHandItem();
        String prof = professionType(p);
        if (prof == null) return;
        int level = DrItem.num(held, DrTags.LEVEL, 0);
        long cur = DrItem.num(held, DrTags.XP, 0);
        long max = knownMax(PROF_XP.get(prof), level, cur);
        float frac = loreXpFraction(held);
        // Final stage (LVL 20): the tooltip has no XP bar and the tool earns no more XP — full bar, "MAX".
        boolean maxed = frac < 0 && level >= 20;
        if (maxed) frac = 1F;
        else if (frac < 0) frac = max > 0 ? Math.min(1F, cur / (float) max) : 0F;
        int badge = 12;
        StatPanel.icon(g, held, x, y - 2, 0.6F);
        String lv = String.valueOf(level);
        g.fill(x + badge - 1, y - 1, x + badge + 12, y + PROF_H + 1, 0x80000000);
        label(g, font, "\u00a7e" + lv, x + badge + 6 - (int) (font.width(lv) * 0.55F / 2), y + 1, 0.55F, false);
        bar(
                g,
                font,
                x + badge + 14,
                y,
                FRAME_W - badge - 14,
                PROF_H,
                frac,
                alpha(0xFF0369A1),
                alpha(0xFF0EA5E9),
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
    private static void screenTint(GuiGraphicsExtractor g, Player p) {
        if (p.isDeadOrDying()) return;
        BossBars.Player pl = BossBars.player();
        float hp =
                pl != null && pl.hpMax > 0 ? pl.hp / (float) pl.hpMax : p.getHealth() / Math.max(1F, p.getMaxHealth());
        ScreenTint.Tint t = ScreenTint.pick(
                Settings.LOW_HP_TINT.get(), hp, Settings.LOW_ENERGY_TINT.get(), energy(p), System.currentTimeMillis());
        if (t == null) return;
        int rgb = t.rgb(), maxA = t.maxAlpha();
        int w = g.guiWidth(), h = g.guiHeight(), bands = 16, step = Math.max(2, Math.min(w, h) / 48);
        for (int i = 0; i < bands; i++) {
            float f = 1F - i / (float) bands;
            int a = (int) (maxA * f * f);
            if (a <= 0) continue;
            int c = (a << 24) | rgb, o = i * step;
            g.fill(o, h - o - step, w - o, h - o, c); // bottom
            if (t.bottomOnly()) continue;
            g.fill(o, o, w - o, o + step, c); // top
            g.fill(o, o + step, o + step, h - o - step, c); // left
            g.fill(w - o - step, o + step, w - o, h - o - step, c); // right
        }
    }

    // ------------------------------------------------------------------ low food / fish buff

    /**
     * Height the low-food bar takes under the crosshair for real (0 when food is above 10 or the feature is off). Things placed under it (the
     * cooldown bars, the Ready icons, the hunger row of the frame) use this, never the editor's sample bar, so they sit in the editor where they sit in the game.
     */
    static int centreFoodHeight(Player p) {
        boolean low = lowFood(p.getFoodData().getFoodLevel(), BossBars.drHud(), BossBars.energy());
        return Settings.HIDE_VANILLA_STATUS.get() && Settings.FOOD_WARNING.get() && low ? HUNGER_H + 8 : 0;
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
                || (HudPos.editing() && Settings.HIDE_VANILLA_STATUS.get() && Settings.FOOD_WARNING.get());
    }

    /** At 10 food or below the hunger bar leaves the frame and sits centred under the crosshair (clean + visible). */
    private static void centreFood(GuiGraphicsExtractor g, Minecraft mc, Player p, int cx, int cy) {
        if (!centreFoodShown(p)) return;
        int w = 90, x = cx - w / 2 - 7, y = cy + R + 8;
        HudPos.push(g, "food");
        hungerBar(g, mc.font, p, x, y, w + 14);
        HudPos.pop(g);
        HudPos.bounds("food", x, y - 2, w + 14, HUNGER_H + 3);
    }

    private static ItemStack BEACON_ICON, BAKERY_ICON;

    /** Beacon buffs ("Beacon Buff: +16% vs. MONSTERS (2m)"): cyan row under the fish buff. */
    private static void beaconBar(GuiGraphicsExtractor g, Font font, int x, int y) {
        if (BEACON_ICON == null) BEACON_ICON = new ItemStack(Items.BEACON);
        timedBuffBar(g, font, x, y, PlayerState.activeBeacons(), BEACON_ICON, 0xFF06B6D4, "+16% vs. MONSTERS");
    }

    /** Bakery buffs (baked goods): warm row under the beacon buff. */
    private static void bakeryBar(GuiGraphicsExtractor g, Font font, int x, int y) {
        if (BAKERY_ICON == null) BAKERY_ICON = new ItemStack(Items.BREAD);
        timedBuffBar(g, font, x, y, PlayerState.activeBakery(), BAKERY_ICON, 0xFFF97316, "Bakery buff");
    }

    /** Newest-ending buff of a list as a slim bar (icon, buff text, time left; "+N" when several are active). */
    private static void timedBuffBar(
            GuiGraphicsExtractor g,
            Font font,
            int x,
            int y,
            List<PlayerState.Buff> active,
            ItemStack icon,
            int colour,
            String previewText) {
        long now = System.currentTimeMillis();
        if (active.isEmpty() && !HudPos.editing()) return;
        PlayerState.Buff b = active.isEmpty() ? null : active.get(0);
        float frac = b != null ? Math.max(0, Math.min(1, (b.end - now) / (float) (b.end - b.start))) : 0.6F;
        // Bakery: no food name, the food itself as the icon (user); fish keep their "Luck fish" source.
        boolean food = icon == BAKERY_ICON;
        StatPanel.icon(g, food ? FoodIcons.of(b != null ? b.text : "30% DEX MULTIPLIER") : icon, x + 2, y - 2, 0.5F);
        long left = b != null ? (b.end - now) / 1000L : 95;
        String t = (left >= 60 ? left / 60 + "m " : "") + left % 60 + "s"
                + (active.size() > 1 ? " +" + (active.size() - 1) : "");
        String desc = b != null
                ? (!food && b.source != null ? b.source + (b.text.isEmpty() ? "" : " \u00b7 ") : "") + b.text
                : food ? "30% DEX MULTIPLIER, +3% EXECUTE" : previewText;
        row(g, font, x, y, frac, colour, desc, t);
    }

    /** Luck / Agility fish buff — same row style as the bakery / beacon rows: fish icon, "Luck fish · stats", time left. */
    private static void buffBar(GuiGraphicsExtractor g, Font font, int x, int y) {
        long now = System.currentTimeMillis();
        boolean active = BuffBar.active(now);
        if (!active && !HudPos.editing()) return;
        String k = active ? BuffBar.kind() : "Agility";
        PlayerState.Buff b = null;
        if (active) {
            b = new PlayerState.Buff(
                    BuffBar.text() == null ? "" : BuffBar.text(), BuffBar.startedAt(), BuffBar.endsAt());
            b.source = k + " fish";
        }
        timedBuffBar(
                g,
                font,
                x,
                y,
                b == null ? List.of() : List.of(b),
                BuffBar.icon(k),
                active ? BuffBar.colour() : 0xFF22C55E,
                "Agility fish \u00b7 +12% MOVEMENT SPEED");
    }

    /**
     * Hunger replaces the vanilla drumsticks: a slim orange bar (food level / 20) with a thin gold line on top for
     * saturation, a drumstick in the badge column and "16 / 20" at the right; it pulses red when you can't sprint (≤ 6).
     */
    private static void hungerBar(GuiGraphicsExtractor g, Font font, Player p, int x, int y, int frameW) {
        int food = p.getFoodData().getFoodLevel();
        float sat = p.getFoodData().getSaturationLevel();
        if (FOOD_ICON == null) FOOD_ICON = new ItemStack(Items.COOKED_BEEF);
        StatPanel.icon(g, FOOD_ICON, x + 1, y - 2, 0.6F);
        int bx = x + 14, w = frameW - 14;
        boolean low = food <= 6 && (System.currentTimeMillis() / 400) % 2 == 0;
        g.fill(bx - 1, y - 1, bx + w + 1, y + HUNGER_H + 1, 0x80000000);
        g.fill(bx, y, bx + w, y + HUNGER_H, 0x60151821);
        g.fill(bx, y, bx + Math.round(w * food / 20F), y + HUNGER_H, alpha(low ? 0xFFDC2626 : 0xFFD97706));
        g.fill(bx, y, bx + Math.round(w * Math.min(20F, sat) / 20F), y + 1, alpha(0xFFFDE047));
        String t = food + " / 20";
        label(g, font, "\u00a7f" + t, bx + w - 2 - (int) Math.ceil(font.width(t) * 0.5F), y, 0.5F, false);
    }

    /**
     * WoW-style unit frame, left edge at x, top at `top` (the frame row's top):
     *   Rogue
     *   [ 84%                 487 / 523 HP ]
     *   (29)[ 15%              462 / 1,558 ]
     */
    private static void playerFrame(GuiGraphicsExtractor g, Font font, BossBars.Player pl, int x, int top) {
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
                g,
                font,
                head.toString(),
                x + 1,
                top,
                FRAME_W - 2,
                0.65F); // shrinks with the frame instead of sticking out
        float hpFrac = pl.hpMax > 0 ? pl.hp / (float) pl.hpMax : pl.progress;
        String hpPct = Math.round(hpFrac * 100) + "%";
        String hpText = String.format("%,d / %,d HP", pl.hp, pl.hpMax);
        if (pl.over > 0) hpText += String.format(" \u00a76+%,d", pl.over);
        bar(g, font, x, hpY, FRAME_W, hpH, hpFrac, alpha(0xFF16A34A), alpha(0xFF22C55E), hpPct, hpText);
        overhealth(g, x, hpY, FRAME_W, hpH, hpFrac, pl.hpMax > 0 ? pl.over / (float) pl.hpMax : 0F);
        // DR's element charge on you (fills as you get hit; the debuff lands when full): a strip along the HP bar's
        // foot,
        // read from your own nameplate.
        DrHudText.Plate own = mc.player != null ? MobHealthHud.plate(mc.player) : null;
        if (own != null) MobHealthHud.chargeStrip(g, x, hpY + hpH - 2, FRAME_W, 2, own);
        if (!Settings.FRAME_XP.get()) return; // XP bar under the HP bar switched off (user toggle)
        // Level badge left of the XP bar.
        g.fill(x - 1, xpY - 2, x + badge + 1, xpY + xpH + 1, 0x80000000);
        g.fill(x, xpY - 1, x + badge, xpY + xpH, 0x903B2A0A);
        String lv = pl.level > 0 ? String.valueOf(pl.level) : "?";
        float ls = lv.length() > 2 ? 0.55F : 0.7F;
        label(g, font, "§e" + lv, x + badge / 2 - (int) (font.width(lv) * ls / 2), xpY + 1, ls, false);
        // Chat x / X only while it agrees with the boss bar's % (a level-up or a missed line makes it stale).
        // DR's 2026-11 HUD shows no XP %: unknown (-1) until the vanilla XP bar or an EXP line gives one.
        long cur = BossBars.xpCur(), max = BossBars.xpMax();
        boolean known = pl.xpPct >= 0;
        boolean fresh = known && max > 0 && Math.abs(100.0 * cur / max - pl.xpPct) <= 3;
        bar(
                g,
                font,
                x + badge + 2,
                xpY,
                FRAME_W - badge - 2,
                xpH,
                known ? pl.xpPct / 100F : 0F,
                alpha(0xFF6D28D9),
                alpha(0xFF8B5CF6),
                known ? pl.xpPct + "%" : "XP ?",
                fresh ? String.format("%,d / %,d", cur, max) : "");
    }

    /** Frame fills are translucent so the world stays visible behind them (user). */
    static final int FILL_ALPHA = 0xA0;

    /**
     * Overhealth on an HP bar, one look for every frame (player, target, elite, the cards over heads): gold edges, top
     * and bottom, after the health fill (over its right end when health is full), `over` as a share of the bar.
     */
    static void overhealth(GuiGraphicsExtractor g, int x, int y, int w, int h, float hpFrac, float over) {
        if (over <= 0) return;
        int ow = Math.max(1, Math.round(w * Math.min(1F, over))),
                hx = x + Math.round(w * Math.max(0F, Math.min(1F, hpFrac)));
        int ox = Math.min(x + w - ow, hx), e = h >= 9 ? 2 : 1;
        g.fill(ox, y, ox + ow, y + e, alpha(0xFFFFC233));
        g.fill(ox, y + h - e, ox + ow, y + h, alpha(0xFFFFC233));
    }

    /** " +2,566" in gold: overhealth as HP (share × max), empty when none or the max is unknown. */
    static String overText(float over, int max) {
        return over > 0 && max > 0 ? String.format(" \u00a76+%,d", Math.round(over * max)) : "";
    }

    public static int alpha(int argb) {
        return (FILL_ALPHA << 24) | (argb & 0xFFFFFF);
    }

    /** Framed bar: two-tone fill (darker lower half), % left and value right inside. */
    public static void bar(
            GuiGraphicsExtractor g,
            Font font,
            int x,
            int y,
            int w,
            int h,
            float frac,
            int dark,
            int light,
            String left,
            String right) {
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, 0x80000000);
        g.fill(x, y, x + w, y + h, 0x60151821);
        int fw = Math.round(w * Math.max(0, Math.min(1, frac)));
        g.fill(x, y, x + fw, y + h / 2, light);
        g.fill(x, y + h / 2, x + fw, y + h, dark);
        float sc = h >= 11 ? 0.7F : 0.6F;
        int ty = y + (h - (int) (8 * sc)) / 2;
        label(g, font, left, x + 2, ty, sc, false);
        if (!right.isEmpty()) label(g, font, right, x + w - 2 - (int) Math.ceil(font.width(right) * sc), ty, sc, false);
    }

    public static void label(GuiGraphicsExtractor g, Font font, String s, int x, int y, float sc, boolean noShadow) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(sc, sc);
        g.text(font, s, 0, 0, 0xFFFFFFFF, !noShadow);
        g.pose().popMatrix();
    }

    private EnergyHud() {}
}
