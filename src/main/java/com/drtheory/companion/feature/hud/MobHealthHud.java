package com.drtheory.companion.feature.hud;

import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.core.domain.Tier;
import com.drtheory.companion.platform.Displays;
import com.drtheory.companion.ui.Theme;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Mob health frame. While it is on, DR's cell bar under mob nameplates is replaced by DRT's own health bar drawn at the
 * mob's head (TextDisplayMixin hides DR's plate, NameplateBars draws the bar). The frame shows
 * the mob under the crosshair, else the one you looked at in the last 3 s, else the one you hit in the last 6 s.
 * Right of centre in the bottom frame row (named elite frames stack above it), mirroring the player frame:
 *   ☣ Friendly Bandit  Lv 15  T1   [debuff icons]
 *   [ 58%                    130 / 224 HP ]
 * HP comes from the nameplate (DrHudText.plate): the number DR prints and its 30-cell bar. The max is the HP seen while
 * the bar was full (exact), else estimated from the cells (± 3 %), shown with "~".
 * A named elite that already has DR's enemy card (BossBars) is not repeated here.
 */
public final class MobHealthHud {

    /** Height the frame took this frame (BossBars stacks the elite frames above it). */
    private static int height = 0;

    /** Height the frame took this frame. */
    public static int height() {
        return height;
    }

    private static Entity current;
    private static long currentSeen;
    /** entity id → {highest HP seen (the first reading, usually full), 1 once a full bar confirmed it}. */
    private static final Map<Integer, int[]> MAX_HP = new HashMap<>();

    private static ItemStack ICON;

    /** On disconnect: forgets the mob in view and the max HP seen per entity id (ids are reused in the next world). */
    public static void reset() {
        current = null;
        currentSeen = 0;
        height = 0;
        MAX_HP.clear();
    }

    public static boolean enabled() {
        return Settings.MOB_HEALTH_HUD.get();
    }

    public static void render(GuiGraphicsExtractor g, DeltaTracker dt) {
        height = 0;
        Minecraft mc = Minecraft.getInstance();
        if (!enabled() || mc.player == null || HudPos.hiddenByScreen(mc)) return;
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
        if (tgt != null) EffectLog.seen("mob:" + tgt.getId(), pl.name, pl.effects);
        if (tgt != null)
            for (String n : BossBars.eliteNames())
                if (!n.isEmpty() && pl.name.endsWith(n)) return; // DR's card shows it
        boolean real = tgt != null;
        if (tgt == null) {
            if (!HudPos.editing()) return;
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
        int x = g.guiWidth() / 2 + EnergyHud.FRAME_OFFSET, top = ActionBar.frameTop(g);
        HudPos.push(g, "target");
        int w = frame(g, mc.font, x, top, pl, frac, max, exact);
        HudPos.pop(g);
        HudPos.bounds("target", x, top - 1, w, 20);
        height = real ? 24 : 0; // the editor's sample card must not push the elite frames up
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
    static float overShare(DrHudText.Plate pl, int max) {
        if (pl.overHp > 0 && max > 0) return pl.overHp / (float) max;
        return pl.cells > 0 ? pl.over / (float) pl.cells : 0F;
    }

    /** " +N" in gold: DR's printed overhealth, else estimated from the gold cells. */
    static String overLabel(DrHudText.Plate pl, int max) {
        return pl.overHp > 0 ? String.format(" \u00a76+%,d", pl.overHp) : EnergyHud.overText(overShare(pl, max), max);
    }

    /** "§c§lName" — DR's own colour for the name (players: their alignment), bold only where DR draws it bold (elites). */
    public static String styledName(DrHudText.Plate pl) {
        String titan = RiftTitan.colour(pl.name);
        return (titan != null ? titan : pl.nameColour) + (pl.bold ? "§l" : "") + pl.name;
    }

    /**
     * DR's element charge bar (fills as hits apply an element; the debuff lands when it is full) as a thin strip:
     * each element's share in its colour over a dark track. Nothing when the nameplate has no charge bar or it is empty.
     */
    public static void chargeStrip(GuiGraphicsExtractor g, int x, int y, int w, int h, DrHudText.Plate pl) {
        if (pl.chargeSlots <= 0 || pl.charge.isEmpty()) return;
        g.fill(x, y, x + w, y + h, 0xC0101318);
        float total = pl.chargeSlots * 3F, at = 0;
        for (int[] c : pl.charge) {
            int x0 = x + Math.round(w * at / total);
            at += c[1];
            int x1 = x + Math.round(w * Math.min(total, at) / total);
            g.fill(x0, y, x1, y + h, 0xFF000000 | c[0]);
        }
    }

    private static boolean valid(Entity e) {
        return e instanceof LivingEntity le && !(e instanceof Player) && le.isAlive() && !e.isRemoved();
    }

    /** The DR nameplate riding this mob, parsed; null when it has none with a health line. */
    static DrHudText.Plate plate(Entity mob) {
        for (Entity p : mob.getPassengers()) {
            if (!(p instanceof Display.TextDisplay td)) continue;
            DrHudText.Plate pl = DrHudText.plate(Displays.text(td));
            if (pl != null && pl.hasHealth()) return pl;
        }
        return null;
    }

    private static int frame(
            GuiGraphicsExtractor g, Font font, int x, int top, DrHudText.Plate pl, float frac, int max, boolean exact) {
        if (ICON == null) ICON = new ItemStack(Items.SKELETON_SKULL);
        StatPanel.icon(g, ICON, x, top - 1, 0.5F);
        int tier = Tier.fromLevel(pl.level).number();
        String head = styledName(pl) + " §r§7Lv " + pl.level
                + (tier > 0 ? " §" + Theme.tierCode(Tier.of(tier)) + "T" + tier : "");
        int headW = (int) Math.ceil(font.width(head) * 0.65F);
        EnergyHud.label(g, font, head, x + 10, top, 0.65F, false);
        int ex = x + 12 + headW;
        for (DrHudText.Effect e : pl.effects) ex += DrHudText.drawEffect(g, font, e, ex, top - 3) + 1;
        int w = Math.max(EnergyHud.FRAME_W, ex - x);
        int pct = Math.round(frac * 100);
        float over = overShare(pl, max);
        String right = (max > 0
                        ? String.format("%,d / %s%,d HP", pl.hp, exact ? "" : "~", max)
                        : String.format("%,d HP", pl.hp))
                + overLabel(pl, max);
        int light = frac > 0.5F ? 0xFF22C55E : frac > 0.2F ? 0xFFEAB308 : 0xFFEF4444;
        int dark = frac > 0.5F ? 0xFF16A34A : frac > 0.2F ? 0xFFCA8A04 : 0xFFB91C1C;
        EnergyHud.bar(
                g, font, x, top + 7, w, 11, frac, EnergyHud.alpha(dark), EnergyHud.alpha(light), pct + "%", right);
        EnergyHud.overhealth(g, x, top + 7, w, 11, frac, over);
        chargeStrip(g, x, top + 18, w, 2, pl);
        return w;
    }

    private MobHealthHud() {}
}
