package com.drtheory.companion.feature.hud.nameplates;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.api.v0.HudPhase;
import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.api.v0.ui.UiAnchor;
import com.drtheory.companion.api.v0.ui.UiContribution;
import com.drtheory.companion.api.v0.ui.UiNode;
import com.drtheory.companion.api.v0.ui.UiSurface;
import com.drtheory.companion.core.domain.Tier;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.feature.hud.HudDraw;
import com.drtheory.companion.feature.hud.HudSettings;
import com.drtheory.companion.feature.hud.HudTokens;
import com.drtheory.companion.feature.hud.MobHealthHud;
import com.drtheory.companion.feature.hud.UnitFrame;
import com.drtheory.companion.feature.hud.status.api.StatusHud;
import com.drtheory.companion.hud.RecentHits;
import com.drtheory.companion.platform.Displays;
import com.drtheory.companion.platform.hudtext.DrBarsState;
import com.drtheory.companion.platform.hudtext.DrHudText;
import com.drtheory.companion.platform.hudtext.parse.PlateRules;
import com.drtheory.companion.ui.CoreTokens;
import com.drtheory.companion.ui.Theme;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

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

    /** The contribution id: one full-frame canvas in the world layer, not a Move HUD element. */
    static final Id NAMEPLATES = Id.of("hud", "nameplates");

    /** Draw position in the world layer: after the waypoints and shop markers, before the target frame. */
    static final int ORDER = 30;

    /** The cards over the entities: a fixed full-frame canvas, its entities projected by the host. */
    public static UiContribution contribution() {
        return UiContribution.of(
                        NAMEPLATES,
                        UiSurface.OVERLAY,
                        UiAnchor.fill(),
                        ORDER,
                        () -> MobHealthHud.enabled()
                                ? new UiNode.Canvas(
                                        "nameplates", UiNode.Canvas.FRAME, UiNode.Canvas.FRAME, NameplateBars::render)
                                : null)
                .asFixed()
                .inPhase(HudPhase.WORLD_OVERLAY);
    }

    /** Draws a card over every entity in range, projecting each head with {@link Painter#project}; {@code fw x fh} is the frame. */
    static void render(Painter g, int fw, int fh, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        if (!MobHealthHud.enabled() || mc.player == null || mc.level == null) return;
        float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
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
            double[] head = g.project(feet.x, feet.y + e.getBbHeight() + 0.55, feet.z);
            // Within a tenth of the frame's size round it: nearer the edge a card would only be clipped.
            if (head == null || head[0] < -0.1 * fw || head[0] > 1.1 * fw || head[1] < -0.1 * fh || head[1] > 1.1 * fh)
                continue;
            double[] foot = g.project(feet.x, feet.y, feet.z);
            float sx = (float) head[0], sy = (float) head[1];
            PlateSpread.Box body = null;
            if (foot != null) {
                float footY = (float) foot[1];
                float h = Math.max(0F, footY - sy);
                body = new PlateSpread.Box(sx, footY, h * (e.getBbWidth() / Math.max(0.1F, e.getBbHeight())), h);
            }
            items.add(new Item(le, pl, light, sx, sy, d, body, 0F));
        }
        items.sort((a, b) -> Double.compare(a.dist(), b.dist())); // nearest first: it keeps its place
        spread(mc.font, items);
        for (int i = items.size() - 1; i >= 0; i--) draw(g, mc.font, items.get(i)); // nearest drawn last
    }

    /** Moves every card after the first up until it overlaps no card before it and no nearer entity's body ({@link PlateSpread}). */
    private static void spread(Font font, List<Item> items) {
        List<PlateSpread.Box> cards = new ArrayList<>(), bodies = new ArrayList<>();
        for (Item it : items) {
            cards.add(cardBox(font, it));
            bodies.add(it.body());
        }
        float[] up = PlateSpread.shifts(cards, bodies);
        for (int i = 0; i < items.size(); i++) items.set(i, items.get(i).shifted(up[i]));
    }

    /** The scale a card is drawn at: the setting, shrinking a little with distance. */
    private static float scaleOf(Item it) {
        return HudSettings.PLATE_SCALE.get() / 100F * (float) Math.max(0.85, 1.0 - it.dist() / 160.0);
    }

    private static int iconsWidth(Font font, Item it) {
        return it.light() != null ? 0 : iconsWidth(font, PlateIcons.cardIcons(it.e(), it.plate()));
    }

    private static int iconsWidth(Font font, List<Component> icons) {
        int w = 0;
        for (Component c : icons) w += font.width(c) + 1;
        return w;
    }

    /** The class icons of {@link PlateIcons} from {@code x}, 1 px apart; the x after them. */
    private static int drawIcons(Painter g, Font font, List<Component> icons, int x, int y) {
        for (Component c : icons) {
            g.text(c, x, y, CoreTokens.WHITE, true);
            x += font.width(c) + 1;
        }
        return x;
    }

    /** Where a card covers on the screen, its bottom edge at the anchor (before the shift). */
    private static PlateSpread.Box cardBox(Font font, Item it) {
        float sc = scaleOf(it);
        if (it.light() != null)
            return new PlateSpread.Box(it.sx(), it.sy() - HEAD_GAP + 1, font.width(it.light()) * sc, 12 * sc);
        DrHudText.Plate pl = it.plate();
        boolean charge = pl.chargeSlots > 0 && !pl.charge.isEmpty();
        float w = Math.max(W, font.width(head(it)) + 10 * pl.effects.size() + iconsWidth(font, it)) + 4;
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

    private static void drawLight(Painter g, Item it) {
        float sc = scaleOf(it);
        g.pushPose();
        g.translate(it.sx(), it.sy() - HEAD_GAP - it.shift());
        g.scale(sc, sc);
        Component light = Component.literal(it.light());
        g.text(light, -g.width(light) / 2, -9, CoreTokens.WHITE, true);
        g.popPose();
    }

    private static void draw(Painter g, Font font, Item it) {
        if (it.light() != null) {
            drawLight(g, it);
            return;
        }
        DrHudText.Plate pl = it.plate();
        int[] mx = MobHealthHud.observe(it.e().getId(), pl);
        int max = mx[0];
        boolean exact = mx[1] == 1;
        float frac = max > 0 ? Math.min(1F, pl.hp / (float) max) : pl.filled / (float) pl.cells;
        // An enemy DR draws a bar for (a boss, an elite) shows the bar's share and the maximum it makes, as the bar
        // does.
        DrBarsState.BarReading bar = DrBarsState.targetBar(pl.name);
        if (bar != null) {
            max = bar.max();
            exact = false;
            frac = bar.fraction();
        }
        // Fixed on-screen size (x the user's setting); only a slight shrink with distance so overlapping cards
        // separate.
        float sc = scaleOf(it);
        boolean charge = pl.chargeSlots > 0 && !pl.charge.isEmpty();
        g.pushPose();
        g.translate(it.sx(), it.sy() - HEAD_GAP - it.shift());
        g.scale(sc, sc);
        int x = -W / 2, barY = -BAR_H - (charge ? 4 : 0), headY = barY - 10;
        String head = head(it);
        int hw = font.width(head);
        List<Component> classIcons = PlateIcons.cardIcons(it.e(), pl);
        int iw = iconsWidth(font, classIcons);
        int ex = 10 * pl.effects.size() + iw;
        int left = -(hw + ex) / 2;
        int boxL = Math.min(x, left) - 2, boxR = Math.max(x + W, left + hw + ex) + 2;
        g.fill(boxL, headY - 2, boxR - boxL, -1 + 2 - (headY - 2), HudTokens.PLATE_HEAD_BACK);
        g.text(Component.literal(head), left, headY, CoreTokens.WHITE, true);
        int ix = left + hw + 2;
        if (PlateIcons.first()) ix = drawIcons(g, font, classIcons, ix, headY);
        for (DrHudText.Effect e : pl.effects) {
            g.pushPose();
            g.translate(ix, headY - 2);
            g.scale(0.85F, 0.85F);
            StatusHud.drawEffect(g, e, 0, 0);
            g.popPose();
            ix += 10;
        }
        if (!PlateIcons.first()) drawIcons(g, font, classIcons, ix, headY);
        ColourToken light = frac > 0.5F ? HudTokens.HP_GREEN : frac > 0.2F ? HudTokens.BAR_YELLOW : HudTokens.HP_RED;
        ColourToken dark =
                frac > 0.5F ? HudTokens.BAR_GREEN_DARK : frac > 0.2F ? HudTokens.BAR_YELLOW_DARK : CoreTokens.RED_DARK;
        g.fill(x - 1, barY - 1, W + 2, BAR_H + 2, CoreTokens.SCRIM_75);
        g.fill(x, barY, W, BAR_H, HudTokens.PLATE_BAR_BACK);
        int fw = Math.round(W * Math.max(0, Math.min(1, frac)));
        g.fill(x, barY, fw, BAR_H / 2, light);
        g.fill(x, barY + BAR_H / 2, fw, BAR_H - BAR_H / 2, dark);
        // DR's overhealth (gold, after the health) and guard (white, from the left), as their share of the bar's cells.
        UnitFrame.overhealth(g, x, barY, W, BAR_H, frac, MobHealthHud.overShare(pl, max));
        if (pl.guard > 0 && pl.cells > 0)
            g.fill(x, barY, Math.max(1, Math.round(W * pl.guard / (float) pl.cells)), 2, CoreTokens.WHITE);
        String right = (max > 0
                        ? String.format(Locale.ROOT, "%,d / %s%,d", pl.hp, exact ? "" : "~", max)
                        : String.format(Locale.ROOT, "%,d", pl.hp))
                + MobHealthHud.overLabel(pl, max);
        // HP in the full-size font (the part that must read at range); the % smaller on the left.
        HudDraw.label(g, Math.round(frac * 100) + "%", x + 2, barY + 2, 0.75F, false);
        g.text(Component.literal(right), x + W - 2 - font.width(right), barY + 1, CoreTokens.WHITE, true);
        if (charge) MobHealthHud.chargeStrip(g, x, barY + BAR_H + 1, W, 3, pl);
        g.popPose();
    }

    private NameplateBars() {}
}
