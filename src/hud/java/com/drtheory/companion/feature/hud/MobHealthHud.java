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
import com.drtheory.companion.core.domain.RiftTitan;
import com.drtheory.companion.core.domain.Tier;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.feature.hud.nameplates.api.Nameplates;
import com.drtheory.companion.feature.hud.status.api.StatusHud;
import com.drtheory.companion.hud.RecentHits;
import com.drtheory.companion.platform.Displays;
import com.drtheory.companion.platform.hudtext.DrBarsState;
import com.drtheory.companion.platform.hudtext.DrHudText;
import com.drtheory.companion.ui.CoreTokens;
import com.drtheory.companion.ui.MeasurePainter;
import com.drtheory.companion.ui.ScaledText;
import com.drtheory.companion.ui.Theme;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Mob health frame. While it is on, DR's cell bar under mob nameplates is replaced by DRT's own health bar drawn at the
 * mob's head (TextDisplayMixin hides DR's plate, the nameplates feature draws the bar). The frame shows
 * the mob under the crosshair, else the one you looked at in the last 3 s, else the one you hit in the last 6 s.
 * Right of centre in the bottom frame row (named elite frames stack above it), mirroring the player frame:
 *   ☣ Friendly Bandit  Lv 15  T1   [debuff icons]
 *   [ 58%                    130 / 224 HP ]
 * HP comes from the nameplate (DrHudText.plate): the number DR prints and its 30-cell bar. The max is the HP seen while
 * the bar was full (exact), else estimated from the cells (± 3 %), shown with "~".
 * A named elite that already has DR's enemy card (BossBars) is not repeated here.
 */
public final class MobHealthHud {

    private static Entity current;
    private static long currentSeen;
    /** The mob the target frame shows now (the plate icons' current target), null when it shows none. */
    private static Entity shown;
    /** entity id → {highest HP seen (the first reading, usually full), 1 once a full bar confirmed it}. */
    private static final Map<Integer, int[]> MAX_HP = new HashMap<>();

    private static ItemStack ICON;

    /** On disconnect: forgets the mob in view and the max HP seen per entity id (ids are reused in the next world). */
    public static void reset() {
        current = null;
        currentSeen = 0;
        shown = null;
        Nameplates.resetIcons();
        MAX_HP.clear();
    }

    /** The mob the target frame shows now, or null. */
    public static Entity shown() {
        return shown;
    }

    public static boolean enabled() {
        return HudSettings.MOB_HEALTH_HUD.get();
    }

    /** The element's layout key and contribution id. */
    static final Id TARGET_ID = Id.of("hud", "target");

    /** Draw position in the world layer, after the nameplate cards. */
    static final int ORDER = 40;

    /** The room a canvas keeps round the frame (the icon and effects overhang its top), and the canvas's height. */
    private static final int PAD = 3, CANVAS_H = 24;

    /** The canvas's bottom-left, from the top-left of the hotbar's top edge. */
    private static final int X = UnitFrame.FRAME_OFFSET - PAD, BOTTOM = 21 - SlotPairs.FRAME_GAP - UnitFrame.FRAME_H;

    /**
     * Where the elite frames stand: on the top of the target frame's own spot (its canvas is always {@link #CANVAS_H} tall), not
     * on where the player moved it, so a moved elite frame lands in one place with or without a target.
     */
    static UiAnchor aboveTarget() {
        return UiAnchor.to(VanillaPart.HOTBAR, UiAnchor.Edge.TOP, UiAnchor.Edge.BOTTOM_LEFT, X, BOTTOM - CANVAS_H);
    }

    /**
     * The target frame: right of the screen's centre, its bottom a little under the frame row's top. The canvas ends 21 px under
     * that top, so the elite frames above it ({@link BossBarsHud#elites}) sit where they did with or without a target.
     */
    static UiContribution contribution() {
        return UiContribution.of(
                        TARGET_ID,
                        UiSurface.OVERLAY,
                        UiAnchor.to(VanillaPart.HOTBAR, UiAnchor.Edge.TOP, UiAnchor.Edge.BOTTOM_LEFT, X, BOTTOM),
                        ORDER,
                        MobHealthHud::model)
                .visibleWhen(HudSettings.MOB_HEALTH_HUD)
                .inPhase(HudPhase.WORLD_OVERLAY);
    }

    private static UiNode model() {
        Minecraft mc = Minecraft.getInstance();
        if (!enabled() || mc.player == null) {
            shown = null;
            Nameplates.target(null);
            return null;
        }
        long now = System.currentTimeMillis();
        Entity tgt = null;
        DrHudText.Plate pl = null;
        Entity pick = mc.crosshairPickEntity;
        if (valid(pick) && (pl = plate(pick)) != null) {
            tgt = current = pick;
            currentSeen = now;
        }
        if (tgt == null
                && current != null
                && now - currentSeen < 3000L
                && valid(current)
                && (pl = plate(current)) != null) tgt = current;
        if (tgt == null) {
            Entity hit = RecentHits.lastTarget(6000L);
            if (valid(hit) && (pl = plate(hit)) != null) tgt = hit;
        }
        shown = tgt;
        Nameplates.target(tgt);
        if (tgt != null) EffectLog.seen("mob:" + tgt.getId(), pl.name, pl.effects);
        if (tgt != null)
            for (String n : DrBarsState.eliteNames())
                if (!n.isEmpty() && pl.name.endsWith(n)) return null; // DR's card shows it
        if (tgt == null) {
            if (!HudView.editing()) return null;
            pl = new DrHudText.Plate();
            pl.name = "Friendly Bandit (preview)";
            pl.level = 15;
            pl.hp = 130;
            pl.cells = 30;
            pl.filled = 17;
        }
        int[] mx = observe(tgt != null ? tgt.getId() : -1, pl);
        int max = mx[0];
        boolean exact = mx[1] == 1;
        float frac = max > 0 ? Math.min(1F, pl.hp / (float) max) : pl.filled / (float) pl.cells;
        DrHudText.Plate plate = pl;
        int w = frame(MeasurePainter.INSTANCE, PAD, PAD, plate, frac, max, exact);
        return new UiNode.Canvas(
                "target", w + 2 * PAD, CANVAS_H, (g, cw, ch, pt) -> frame(g, PAD, PAD, plate, frac, max, exact));
    }

    /**
     * A nameplate read for mob / player `id`: {max HP, 1 if exact}. DR shows only the current HP, so the max is the first
     * HP seen for that entity, raised by any higher reading later (HP never goes above max): a mob first seen at full HP
     * (the usual case — the health line appears with the first hit) keeps that value for the whole fight instead of an
     * estimate that drifts as it loses HP. Exact once a full bar was seen; otherwise also at least the estimate from the
     * 30 cells (± 3 %), shown with "~". Shared by the target frame and the bars over heads.
     */
    public static int[] observe(int id, DrHudText.Plate pl) {
        if (MAX_HP.size() > 512) MAX_HP.clear();
        boolean full = pl.over == 0 && pl.overHp == 0 && pl.filled + pl.guard == pl.cells;
        int[] rec = MAX_HP.get(id); // {max seen, exact}
        if (rec == null) MAX_HP.put(id, rec = new int[] {pl.hp, full ? 1 : 0});
        else if (pl.hp > rec[0]) {
            rec[0] = pl.hp;
            if (full) rec[1] = 1;
        } else if (full && rec[1] == 0) rec[1] = 1; // a full bar again: the max seen is the max
        if (rec[1] == 1) return new int[] {rec[0], 1};
        // With overhealth the bar covers health + overhealth: no estimate from it (keep the highest HP seen).
        float cellFrac = (pl.filled + pl.guard) / (float) pl.cells;
        int est = pl.over == 0 && pl.overHp == 0 && cellFrac > 0 ? Math.round(pl.hp / cellFrac) : 0;
        return new int[] {Math.max(rec[0], est), 0};
    }

    /** Overhealth as a share of max HP: DR's printed "+N" when there is one, else the plate's gold cells. */
    public static float overShare(DrHudText.Plate pl, int max) {
        if (pl.overHp > 0 && max > 0) return pl.overHp / (float) max;
        return pl.cells > 0 ? pl.over / (float) pl.cells : 0F;
    }

    /** " +N" in gold: DR's printed overhealth, else estimated from the gold cells. */
    public static String overLabel(DrHudText.Plate pl, int max) {
        return pl.overHp > 0 ? String.format(" \u00a76+%,d", pl.overHp) : UnitFrame.overText(overShare(pl, max), max);
    }

    /** "§c§lName" — DR's own colour for the name (players: their alignment), bold only where DR draws it bold (elites). */
    public static String styledName(DrHudText.Plate pl) {
        String titan = RiftTitan.colour(pl.name);
        String colour = (titan != null ? titan : pl.nameColour) + (pl.bold ? "§l" : "");
        int sp = pl.name.indexOf(' ');
        if (pl.markColour != null && sp > 0 && !Character.isLetterOrDigit(pl.name.charAt(0)))
            return pl.markColour + pl.name.substring(0, sp + 1) + colour + pl.name.substring(sp + 1);
        return colour + pl.name;
    }

    /**
     * DR's element charge bar (fills as hits apply an element; the debuff lands when it is full) as a thin strip:
     * each element's share in its colour over a dark track. Nothing when the nameplate has no charge bar or it is empty.
     */
    public static void chargeStrip(Painter g, int x, int y, int w, int h, DrHudText.Plate pl) {
        if (pl.chargeSlots <= 0 || pl.charge.isEmpty()) return;
        g.fill(x, y, w, h, CoreTokens.HUD_PANEL_DARK);
        float total = pl.chargeSlots * 3F, at = 0;
        for (int[] c : pl.charge) {
            int x0 = x + Math.round(w * at / total);
            at += c[1];
            int x1 = x + Math.round(w * Math.min(total, at) / total);
            g.fill(x0, y, x1 - x0, h, DataPalettes.element(c[0]));
        }
    }

    private static boolean valid(Entity e) {
        return e instanceof LivingEntity le && !(e instanceof Player) && le.isAlive() && !e.isRemoved();
    }

    /** The DR nameplate riding this mob, parsed; null when it has none with a health line. */
    public static DrHudText.Plate plate(Entity mob) {
        for (Entity p : mob.getPassengers()) {
            if (!(p instanceof Display.TextDisplay td)) continue;
            DrHudText.Plate pl = DrHudText.plate(Displays.text(td));
            if (pl != null && pl.hasHealth()) return pl;
        }
        return null;
    }

    private static int frame(Painter g, int x, int top, DrHudText.Plate pl, float frac, int max, boolean exact) {
        if (ICON == null) ICON = new ItemStack(Items.SKELETON_SKULL);
        ScaledText.icon(g, ICON, x, top - 1, 0.5F);
        int tier = Tier.fromLevel(pl.level).number();
        String head = styledName(pl) + " §r§7Lv " + pl.level
                + (tier > 0 ? " §" + Theme.tierCode(Tier.of(tier)) + "T" + tier : "");
        int headW = (int) Math.ceil(g.width(Component.literal(head)) * 0.65F);
        HudDraw.label(g, head, x + 10, top, 0.65F, false);
        int ex = x + 12 + headW;
        for (DrHudText.Effect e : pl.effects) ex += StatusHud.drawEffect(g, e, ex, top - 3) + 1;
        int w = Math.max(UnitFrame.FRAME_W, ex - x);
        int pct = Math.round(frac * 100);
        float over = overShare(pl, max);
        String right = (max > 0
                        ? String.format(Locale.ROOT, "%,d / %s%,d HP", pl.hp, exact ? "" : "~", max)
                        : String.format(Locale.ROOT, "%,d HP", pl.hp))
                + overLabel(pl, max);
        ColourToken light = frac > 0.5F ? HudTokens.HP_GREEN : frac > 0.2F ? HudTokens.BAR_YELLOW : HudTokens.HP_RED;
        ColourToken dark =
                frac > 0.5F ? HudTokens.BAR_GREEN_DARK : frac > 0.2F ? HudTokens.BAR_YELLOW_DARK : CoreTokens.RED_DARK;
        HudDraw.bar(g, x, top + 7, w, 11, frac, HudDraw.alpha(dark), HudDraw.alpha(light), pct + "%", right);
        UnitFrame.overhealth(g, x, top + 7, w, 11, frac, over);
        chargeStrip(g, x, top + 18, w, 2, pl);
        return w;
    }

    private MobHealthHud() {}
}
