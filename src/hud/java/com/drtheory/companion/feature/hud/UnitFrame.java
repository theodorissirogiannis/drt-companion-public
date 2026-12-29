package com.drtheory.companion.feature.hud;

import static com.drtheory.companion.feature.hud.EnergyHud.*;
import static com.drtheory.companion.feature.hud.EnergyRing.*;
import static com.drtheory.companion.feature.hud.HudDraw.*;

import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.api.v0.ui.UiAnchor;
import com.drtheory.companion.api.v0.ui.VanillaPart;
import com.drtheory.companion.platform.hudtext.DrBarsState;
import com.drtheory.companion.platform.hudtext.DrHudText;
import com.drtheory.companion.platform.session.PlayerState;
import com.drtheory.companion.ui.CoreTokens;
import com.drtheory.companion.ui.PanelDraw;
import com.drtheory.companion.ui.ScaledText;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;

/** The bottom unit frame (ActionBar layout), left of centre: DR's "Lv / HP / XP" boss bar as an HP bar with % and x / X HP and an XP bar with the level badge, % and x / X, and the hunger row. Other HUD parts anchor to it. Right of centre: named elite frames (BossBars). */
public final class UnitFrame {

    /** Gap between the screen centre and the frames in the bottom frame row (HP / EXP left, named elites right). */
    static final int FRAME_OFFSET = 4;

    public static final int FRAME_W = 132;

    /**
     * The frame's anchor: its bottom edge 30 px above the slot row's top (the quest row and the air above it), plus
     * {@code growth}; its left edge FRAME_OFFSET + FRAME_W left of the screen's centre (the hotbar part's top centre). Both
     * canvases keep PAD round it.
     */
    static UiAnchor frameAnchor(int growth) {
        return UiAnchor.to(
                VanillaPart.HOTBAR,
                UiAnchor.Edge.TOP,
                UiAnchor.Edge.BOTTOM_LEFT,
                -(FRAME_OFFSET + FRAME_W) - PAD,
                PAD - SlotPairs.FRAME_GAP + growth);
    }

    /** The frame's growth below its own room for a frame {@code height} tall. */
    public static int growth(int height) {
        return Math.max(0, height - FRAME_H);
    }

    /** The frame's height with {@code rows} full rows under its HP / XP bars. */
    static int frameHeight(int rows) {
        return frameHeightPx(rows * ROW);
    }

    /** The frame's height with {@code content} px of rows under its HP / XP bars. */
    public static int frameHeightPx(int content) {
        return Math.max(FRAME_H, HUNGER_Y + content);
    }

    /**
     * DRT's HP / XP frame follows the Player bar switch: it is drawn exactly while DRT hides DR's own player bar, so one of
     * the two is on screen, never both.
     */
    static boolean frameShown() {
        return HudSettings.OBJ_PLAYER_BAR.get();
    }

    /** The player's HP share: DR's Lv / HP bar (x / X HP), vanilla health as a fallback. */
    public static float hpShare(Player p) {
        DrBarsState.Player pl = DrBarsState.player();
        return pl != null && pl.hpMax > 0 ? pl.hp / (float) pl.hpMax : p.getHealth() / Math.max(1F, p.getMaxHealth());
    }

    /** One row under the HP / XP bars (hunger, buffs, effects, profession): 5 px bar + 5 px gap (icons clear the row above). */
    public static final int ROW = 10;

    /** One more line of a tall row: half-size text is 4.5 px high, so its lines sit right under each other. */
    public static final int LINE = 5;

    /** Frame rows: class 7 + HP 11 + 2 + XP 9 + 3 + hunger 5 + 3 + fish buff 5 + 3 + profession bar 7. */
    public static final int HUNGER_Y = 34, HUNGER_H = 5, PROF_H = 7, FRAME_H = 73;

    static DrBarsState.Player sample() {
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

    /**
     * Hunger replaces the vanilla drumsticks: a slim orange bar (food level / 20) with a thin gold line on top for
     * saturation, a drumstick in the badge column and "16 / 20" at the right; it pulses red when you can't sprint (≤ 6).
     */
    public static void hungerBar(Painter g, Player p, int x, int y, int frameW) {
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

    /** "Rogue · Neutral": class and PvP alignment (from chat). The region, sub-region and coordinates are the minimap's caption now. */
    static String headerText(DrBarsState.Player pl) {
        StringBuilder head = new StringBuilder();
        if (pl.cls != null && !pl.cls.isEmpty()) head.append("§6").append(pl.cls);
        String align = PlayerState.alignment();
        if (align != null)
            head.append(head.length() > 0 ? " §8· " : "")
                    .append(PlayerState.alignmentColour(align))
                    .append(align);
        return head.toString();
    }

    /** The player the frame draws for (DR's, or a sample in the Move HUD editor); null while the frame is not drawn. */
    public static DrBarsState.@Nullable Player framePlayer() {
        DrBarsState.Player pl =
                DrBarsState.player() != null ? DrBarsState.player() : HudView.editing() ? sample() : null;
        return pl != null && frameShown() ? pl : null;
    }

    /**
     * WoW-style unit frame, left edge at x, top at `top` (the frame row's top):
     *   Rogue
     *   [ 84%                 487 / 523 HP ]
     *   (29)[ 15%              462 / 1,558 ]
     */
    public static void playerFrame(Painter g, DrBarsState.Player pl, int x, int top) {
        int hpH = 11, xpH = 9, badge = 12;
        int hpY = top + 7, xpY = hpY + hpH + 2;
        String head = headerText(pl);
        Minecraft mc = Minecraft.getInstance();
        // The header is always at the frame's top, with the class's skill-tree icon in front of "Rogue · Lawful".
        int icon = classIcon(g, pl.cls, x + 1, top - 1, 0.75F);
        int lx = x + 1 + (icon > 0 ? icon + 2 : 0);
        PanelDraw.fitLabel(
                g, head, lx, top, FRAME_W - 2 - (lx - x - 1), 0.65F); // shrinks with the frame instead of sticking out
        float hpFrac = pl.hpMax > 0 ? pl.hp / (float) pl.hpMax : DrBarsState.liveProgress(pl.barId, pl.progress);
        String hpPct = Math.round(hpFrac * 100) + "%";
        String hpText = String.format(Locale.ROOT, "%,d / %,d HP", pl.hp, pl.hpMax);
        if (pl.over > 0) hpText += String.format(" \u00a76+%,d", pl.over);
        if (pl.guard > 0) hpText += String.format(" \u00a77+%,d", pl.guard);
        bar(g, x, hpY, FRAME_W, hpH, hpFrac, alpha(HudTokens.BAR_GREEN_DARK), alpha(HudTokens.HP_GREEN), hpPct, hpText);
        float overFrac = pl.hpMax > 0 ? pl.over / (float) pl.hpMax : 0F;
        overhealth(g, x, hpY, FRAME_W, hpH, hpFrac, overFrac);
        guard(g, x, hpY, FRAME_W, hpH, hpFrac + overFrac, pl.hpMax > 0 ? pl.guard / (float) pl.hpMax : 0F);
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
                fresh ? String.format(Locale.ROOT, "%,d / %,d", cur, max) : "");
    }

    /**
     * Overhealth on an HP bar, one look for every frame (player, target, elite, the cards over heads): gold edges, top
     * and bottom, after the health fill (over its right end when health is full), `over` as a share of the bar.
     */
    public static void overhealth(Painter g, int x, int y, int w, int h, float hpFrac, float over) {
        if (over <= 0) return;
        int ow = Math.max(1, Math.round(w * Math.min(1F, over))),
                hx = x + Math.round(w * Math.max(0F, Math.min(1F, hpFrac)));
        int ox = Math.min(x + w - ow, hx), e = h >= 9 ? 2 : 1;
        g.fill(ox, y, ow, e, alpha(HudTokens.HIGHLIGHT_GOLD));
        g.fill(ox, y + h - e, ow, e, alpha(HudTokens.HIGHLIGHT_GOLD));
    }

    /**
     * Divine Protection's guard on the player's HP bar: a grey block in the overhealth's shape (DR greys the bar's left end
     * with a shield icon), right of the health and overhealth (over the bar's right end when they fill it), `guard` as a
     * share of the bar.
     */
    static void guard(Painter g, int x, int y, int w, int h, float startFrac, float guard) {
        if (guard <= 0) return;
        int gw = Math.max(1, Math.round(w * Math.min(1F, guard))),
                sx = x + Math.round(w * Math.max(0F, Math.min(1F, startFrac)));
        int gx = Math.min(x + w - gw, sx), e = h >= 9 ? 2 : 1;
        g.fill(gx, y, gw, h, HudTokens.GREY_TEXT.withAlphaByte(0x60));
        g.fill(gx, y, gw, e, alpha(HudTokens.GREY_TEXT));
        g.fill(gx, y + h - e, gw, e, alpha(HudTokens.GREY_TEXT));
    }

    /** " +2,566" in gold: overhealth as HP (share × max), empty when none or the max is unknown. */
    static String overText(float over, int max) {
        return over > 0 && max > 0 ? String.format(" \u00a76+%,d", Math.round(over * max)) : "";
    }

    /**
     * How far the frame's rows reach below its own room, as the last model build measured them. The anchor moves down by
     * that much, so the rows grow downward and the HP / XP bars stay where they are.
     */
    private static volatile int frameGrowth;

    /** Records the frame's growth, as the status rows' model build measured it. */
    public static void measureGrowth(int growth) {
        frameGrowth = growth;
    }

    /** The frame's growth as the last model build measured it. */
    static int measuredGrowth() {
        return frameGrowth;
    }

    /** The class's icon from DR's skill tree at {@code (x, y)}, scaled; returns its width, 0 when the class has none. */
    public static int classIcon(Painter g, @Nullable String cls, int x, int y, float scale) {
        Component icon = DrHudText.classIcon(cls);
        if (icon == null) return 0;
        g.pushScale(x, y, scale);
        g.text(icon, x, y, CoreTokens.WHITE, false);
        g.popScale();
        return (int) Math.ceil(g.width(icon) * scale);
    }

    private static ItemStack FOOD_ICON;

    private UnitFrame() {}
}
