package com.drtheory.companion.feature.hud;

import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.core.domain.Tier;
import com.drtheory.companion.feature.hud.parse.PlateRules;
import com.drtheory.companion.platform.Displays;
import com.drtheory.companion.ui.Theme;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/**
 * Health cards over mobs and players, drawn on the HUD at each one's head (projected with the camera):
 *   "Friendly Bandit  Lv 15  T1" (players: guild tag, name in their alignment colour, class) + DR's debuff icons
 *   [ 58%                    130 / 224 ]  — coloured by HP (green > 50 %, yellow > 20 %, red)
 *   [■■■■■■■         ]                    — DR's element charge bar, when it has one (the debuff lands when full)
 * Names keep DR's colour; only names DR draws bold (elites) are bold. Shown within 16 blocks and in sight, or for 15 s
 * after you last hit that entity (through walls and from further away, while it is alive and loaded); DR's own nameplate is hidden meanwhile (TextDisplayMixin).
 * A fixed size on screen (Settings → Enemy health card size), so the HP stays readable at range; nearest drawn last.
 * Party members' names are purple and guild members' cyan when lawful ({@link PartyNames}); while DR's "PvP Combat" timer runs they get no card,
 * only their name in that colour (a neutral or chaotic one keeps its alignment colour).
 */
public final class NameplateBars {

    private static final double RANGE = 16;
    /** How long after your last hit on an entity its card stays, through walls and beyond {@link #RANGE}, while it is alive and loaded. */
    static final long HIT_SHOW_MS = 15_000L;

    private static final int W = 110, BAR_H = 10;

    /** A card (plate set) or, when {@code light} is not null, only that name (a party or guild member in PvP combat). */
    private record Item(
            LivingEntity e,
            DrHudText.Plate plate,
            String light,
            float sx,
            float sy,
            double dist,
            PlateSpread.Box body,
            float shift) {
        Item shifted(float up) {
            return new Item(e, plate, light, sx, sy, dist, body, up);
        }
    }

    /** A card sits this many px above the point over the head it is anchored to, so it never touches the head. */
    private static final float HEAD_GAP = 4F;

    /**
     * Whether DR's nameplate on this entity is replaced by DRT's bar. No distance check: the plate is laid out once and
     * cached until its text changes, so a plate first seen far away (or before it is attached to its entity, vehicle
     * null) would otherwise keep DR's bar when the player walks closer.
     */
    public static boolean covers(Entity vehicle) {
        Minecraft mc = Minecraft.getInstance();
        return MobHealthHud.enabled() && (vehicle == null || (vehicle instanceof LivingEntity && vehicle != mc.player));
    }

    public static void render(GuiGraphicsExtractor g, DeltaTracker dt) {
        Minecraft mc = Minecraft.getInstance();
        if (!MobHealthHud.enabled() || mc.player == null || mc.level == null || HudPos.hiddenByScreen(mc)) return;
        Camera cam = mc.gameRenderer.mainCamera();
        if (cam == null || !cam.isInitialized()) return;
        Matrix4f m = cam.getViewRotationProjectionMatrix(new Matrix4f());
        Vec3 cp = cam.position();
        float pt = dt.getGameTimeDeltaPartialTick(true);
        List<Item> items = new ArrayList<>();
        boolean lightOn = PartyNames.lightInPvp();
        for (Entity e : mc.level.entitiesForRendering()) {
            if (!(e instanceof LivingEntity le) || e == mc.player || !le.isAlive() || e.isInvisible()) continue;
            double d = e.distanceTo(mc.player);
            boolean recentHit = RecentHits.within(e, HIT_SHOW_MS);
            if (!inRange(d, recentHit)) continue;
            String light = e instanceof Player && lightOn ? lightName(e) : null;
            DrHudText.Plate pl = light != null ? null : MobHealthHud.plate(e);
            if (pl == null && light == null) continue;
            if (needsSight(recentHit) && !mc.player.hasLineOfSight(e)) continue;
            Vec3 feet = e.getPosition(pt);
            float[] head = project(m, cp, feet.add(0, e.getBbHeight() + 0.55, 0), g);
            if (head == null || Math.abs(head[0]) > 1.2F || Math.abs(head[1]) > 1.2F) continue;
            float[] foot = project(m, cp, feet, g);
            float sx = (head[0] + 1F) * 0.5F * g.guiWidth(), sy = (1F - head[1]) * 0.5F * g.guiHeight();
            PlateSpread.Box body = null;
            if (foot != null) {
                float footY = (1F - foot[1]) * 0.5F * g.guiHeight();
                float h = Math.max(0F, footY - sy);
                body = new PlateSpread.Box(sx, footY, h * (e.getBbWidth() / Math.max(0.1F, e.getBbHeight())), h);
            }
            items.add(new Item(le, pl, light, sx, sy, d, body, 0F));
        }
        items.sort((a, b) -> Double.compare(a.dist(), b.dist())); // nearest first: it keeps its place
        spread(g, mc.font, items);
        for (int i = items.size() - 1; i >= 0; i--) draw(g, mc.font, items.get(i)); // nearest drawn last
    }

    /** Moves every card after the first up until it overlaps no card before it and no nearer entity's body ({@link PlateSpread}). */
    private static void spread(GuiGraphicsExtractor g, Font font, List<Item> items) {
        List<PlateSpread.Box> cards = new ArrayList<>(), bodies = new ArrayList<>();
        for (Item it : items) {
            cards.add(cardBox(font, it));
            bodies.add(it.body());
        }
        float[] up = PlateSpread.shifts(cards, bodies);
        for (int i = 0; i < items.size(); i++) items.set(i, items.get(i).shifted(up[i]));
    }

    /** The point's x and y on the screen (-1..1) or null when it is behind the camera. */
    private static float[] project(Matrix4f m, Vec3 cp, Vec3 pos, GuiGraphicsExtractor g) {
        Vector4f v = new Vector4f((float) (pos.x - cp.x), (float) (pos.y - cp.y), (float) (pos.z - cp.z), 1F);
        m.transform(v);
        return v.w <= 0.05F ? null : new float[] {v.x / v.w, v.y / v.w};
    }

    /** The scale a card is drawn at: the setting, shrinking a little with distance. */
    private static float scaleOf(Item it) {
        return Settings.PLATE_SCALE.get() / 100F * (float) Math.max(0.85, 1.0 - it.dist() / 160.0);
    }

    /** Where a card covers on the screen, its bottom edge at the anchor (before the shift). */
    private static PlateSpread.Box cardBox(Font font, Item it) {
        float sc = scaleOf(it);
        if (it.light() != null)
            return new PlateSpread.Box(it.sx(), it.sy() - HEAD_GAP + 1, font.width(it.light()) * sc, 12 * sc);
        DrHudText.Plate pl = it.plate();
        boolean charge = pl.chargeSlots > 0 && !pl.charge.isEmpty();
        float w = Math.max(W, font.width(head(it)) + 10 * pl.effects.size()) + 4;
        float h = BAR_H + 10 + 4 + (charge ? 8 : 0);
        return new PlateSpread.Box(it.sx(), it.sy() - HEAD_GAP + 2, w * sc, h * sc);
    }

    /** The head line of a card: guild tag, name, level and tag or class. */
    private static String head(Item it) {
        DrHudText.Plate pl = it.plate();
        boolean player = it.e() instanceof Player;
        int tier = Tier.fromLevel(pl.level).number();
        String guild = player && pl.guild != null ? "§7[" + pl.guild + "] " : "";
        String tag = player
                ? (pl.cls != null ? " §b" + pl.cls : "")
                : tier > 0 ? " §" + Theme.tierCode(Tier.of(tier)) + "T" + tier : "";
        return guild + cardName(pl, player) + " §r§7Lv " + pl.level + tag;
    }

    /** Whether an entity {@code dist} blocks away gets a card: within {@link #RANGE}, or hit lately (the fight goes on). */
    static boolean inRange(double dist, boolean recentHit) {
        return dist <= RANGE || recentHit;
    }

    /** Whether the card needs line of sight: not for an entity hit lately. */
    static boolean needsSight(boolean recentHit) {
        return !recentHit;
    }

    /** The name text (colour code included) of a player who is a party or guild member, null for anyone else (they keep their card). */
    private static String lightName(Entity e) {
        for (Entity p : e.getPassengers()) {
            if (!(p instanceof Display.TextDisplay td)) continue;
            PartyNames.Identity id = PartyNames.identity(Displays.text(td));
            if (id == null) continue;
            PartyNames.Kind kind = PartyNames.kindOf(id);
            if (kind == PartyNames.Kind.NONE) return null;
            return nameCode(kind, id.nameRgb()) + id.name();
        }
        return null;
    }

    /** The colour code of a name: the member's colour when it is a lawful one, else DR's own (white without one). */
    static String nameCode(PartyNames.Kind kind, int drRgb) {
        if (PartyNames.recolour(kind, drRgb) >= 0) return PartyNames.code(kind);
        return drRgb >= 0 ? "\u00a7" + PlateRules.nearestLegacy(drRgb) : "\u00a7f";
    }

    /** The head line's name: DR's styling, with a party / guild member's colour when {@code coloured} (H2). */
    static String cardName(DrHudText.Plate pl, boolean player) {
        if (player && PartyNames.coloursOn()) {
            PartyNames.Kind kind = PartyNames.kind(pl.name, pl.guild, PartyNames.party(), PartyNames.guild());
            if (PartyNames.recolour(kind, pl.nameRgb) >= 0)
                return PartyNames.code(kind) + (pl.bold ? "§l" : "") + pl.name;
        }
        return MobHealthHud.styledName(pl);
    }

    private static void drawLight(GuiGraphicsExtractor g, Font font, Item it) {
        float sc = scaleOf(it);
        g.pose().pushMatrix();
        g.pose().translate(it.sx(), it.sy() - HEAD_GAP - it.shift());
        g.pose().scale(sc, sc);
        g.text(font, it.light(), -font.width(it.light()) / 2, -9, 0xFFFFFFFF, true);
        g.pose().popMatrix();
    }

    private static void draw(GuiGraphicsExtractor g, Font font, Item it) {
        if (it.light() != null) {
            drawLight(g, font, it);
            return;
        }
        DrHudText.Plate pl = it.plate();
        int[] mx = MobHealthHud.observe(it.e().getId(), pl);
        int max = mx[0];
        boolean exact = mx[1] == 1;
        float frac = max > 0 ? Math.min(1F, pl.hp / (float) max) : pl.filled / (float) pl.cells;
        // An enemy DR draws a bar for (a boss, an elite) shows the bar's share and the maximum it makes, as the bar
        // does.
        BossBars.BarReading bar = BossBars.targetBar(pl.name);
        if (bar != null) {
            max = bar.max();
            exact = false;
            frac = bar.fraction();
        }
        // Fixed on-screen size (× the user's setting); only a slight shrink with distance so overlapping cards
        // separate.
        float sc = scaleOf(it);
        boolean charge = pl.chargeSlots > 0 && !pl.charge.isEmpty();
        g.pose().pushMatrix();
        g.pose().translate(it.sx(), it.sy() - HEAD_GAP - it.shift());
        g.pose().scale(sc, sc);
        int x = -W / 2, barY = -BAR_H - (charge ? 4 : 0), headY = barY - 10;
        String head = head(it);
        int hw = font.width(head);
        int ex = 10 * pl.effects.size();
        int left = -(hw + ex) / 2;
        g.fill(Math.min(x, left) - 2, headY - 2, Math.max(x + W, left + hw + ex) + 2, -1 + 2, 0x80101318);
        g.text(font, head, left, headY, 0xFFFFFFFF, true);
        int ix = left + hw + 2;
        for (DrHudText.Effect e : pl.effects) {
            g.pose().pushMatrix();
            g.pose().translate(ix, headY - 2);
            g.pose().scale(0.85F, 0.85F);
            DrHudText.drawEffect(g, font, e, 0, 0);
            g.pose().popMatrix();
            ix += 10;
        }
        int light = frac > 0.5F ? 0xFF22C55E : frac > 0.2F ? 0xFFEAB308 : 0xFFEF4444;
        int dark = frac > 0.5F ? 0xFF16A34A : frac > 0.2F ? 0xFFCA8A04 : 0xFFB91C1C;
        g.fill(x - 1, barY - 1, x + W + 1, barY + BAR_H + 1, 0xC0000000);
        g.fill(x, barY, x + W, barY + BAR_H, 0x90151821);
        int fw = Math.round(W * Math.max(0, Math.min(1, frac)));
        g.fill(x, barY, x + fw, barY + BAR_H / 2, light);
        g.fill(x, barY + BAR_H / 2, x + fw, barY + BAR_H, dark);
        // DR's overhealth (gold, after the health) and guard (white, from the left), as their share of the bar's cells.
        EnergyHud.overhealth(g, x, barY, W, BAR_H, frac, MobHealthHud.overShare(pl, max));
        if (pl.guard > 0 && pl.cells > 0)
            g.fill(x, barY, x + Math.max(1, Math.round(W * pl.guard / (float) pl.cells)), barY + 2, 0xFFFFFFFF);
        String right =
                (max > 0 ? String.format("%,d / %s%,d", pl.hp, exact ? "" : "~", max) : String.format("%,d", pl.hp))
                        + MobHealthHud.overLabel(pl, max);
        // HP in the full-size font (the part that must read at range); the % smaller on the left.
        EnergyHud.label(g, font, Math.round(frac * 100) + "%", x + 2, barY + 2, 0.75F, false);
        g.text(font, right, x + W - 2 - font.width(right), barY + 1, 0xFFFFFFFF, true);
        if (charge) MobHealthHud.chargeStrip(g, x, barY + BAR_H + 1, W, 3, pl);
        g.pose().popMatrix();
    }

    private NameplateBars() {}
}
