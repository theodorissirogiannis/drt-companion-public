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
import com.drtheory.companion.core.combat.AbilityState;
import com.drtheory.companion.core.config.Setting;
import com.drtheory.companion.core.domain.ItemKind;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.core.skills.Ailments;
import com.drtheory.companion.core.skills.EffectSources;
import com.drtheory.companion.core.skills.Effects;
import com.drtheory.companion.core.skills.PassiveGroups;
import com.drtheory.companion.core.skills.PassiveTags;
import com.drtheory.companion.core.skills.Passives;
import com.drtheory.companion.feature.hud.skills.PassiveWatch;
import com.drtheory.companion.hud.ProfessionXp;
import com.drtheory.companion.platform.hudtext.DrBarsState;
import com.drtheory.companion.platform.hudtext.DrHudText;
import com.drtheory.companion.platform.item.DrItem;
import com.drtheory.companion.platform.item.DrTags;
import com.drtheory.companion.platform.session.PlayerState;
import com.drtheory.companion.platform.session.SharedAbilities;
import com.drtheory.companion.platform.text.Legacy;
import com.drtheory.companion.ui.CoreTokens;
import com.drtheory.companion.ui.PanelDraw;
import com.drtheory.companion.ui.ScaledText;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import org.jspecify.annotations.Nullable;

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

    /** On disconnect: the mana maximum and the profession progress seen so far are forgotten. */
    public static void reset() {
        maxMana = 100;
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
    static final Id PROFESSION_ID = Id.of("hud", "profession");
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
        // The default anchor, for a host that does not ask the sources below.
        UiAnchor frame = frameAnchor(0);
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
                        .withAnchor(() -> frameAnchor(frameGrowth))
                        .inPhase(HudPhase.PANELS),
                UiContribution.of(BUFFS_ID, UiSurface.OVERLAY, frame, 55, EnergyHud::buffsModel)
                        .withAnchor(() -> frameAnchor(buffsGrowth))
                        .inPhase(HudPhase.PANELS),
                UiContribution.of(FOOD_ID, UiSurface.OVERLAY, food, 56, EnergyHud::foodModel)
                        .inPhase(HudPhase.PANELS),
                UiContribution.of(RING, UiSurface.OVERLAY, ring, 57, EnergyHud::ringModel)
                        .visibleWhen(HudSettings.ENERGY_HUD)
                        .asFixed()
                        .inPhase(HudPhase.PANELS),
                UiContribution.of(PROFESSION_ID, UiSurface.OVERLAY, frame, 58, EnergyHud::professionModel)
                        .withAnchor(() -> frameAnchor(frameGrowth))
                        .inPhase(HudPhase.PANELS));
    }

    /**
     * How far the frame's rows reach below its own room, and how far a moved buffs element's rows reach below its first row,
     * as the last model build measured them. The anchors move down by that much, so the rows grow downward and the HP / XP
     * bars (and a moved element's first row) stay where they are.
     */
    private static volatile int frameGrowth, buffsGrowth;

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

    /** Whether the buff-row settings let {@code l} show (tests). */
    static boolean passiveRowShown(Passives.Line l) {
        return Stack.passiveShown(l);
    }

    /** The frame's growth below its own room for a frame {@code height} tall. */
    static int growth(int height) {
        return Math.max(0, height - FRAME_H);
    }

    /** A passive row or merged line, with the one or two lines of text a merged line is drawn on. */
    private record PassiveRow(PassiveGroups.Entry entry, List<String> lines) {}

    /**
     * What stacks under the HP / XP bars, top down (owner, 2026-12-26): hunger, the profession bar, the icon line (status effects,
     * ailments, and the buffs that are icons), then the full-width rows (fish, beacon and bakery buffs, passives, ailments, status
     * effects). Hunger and the profession bar are always full size and never icons.
     *
     * @param fbbIcons the fish, beacon and bakery buffs are icons, not rows
     * @param passives the passives that show, one per node (the icon form)
     * @param passiveRows the passive rows, merged lines among them (empty when every row is an icon)
     * @param allIcons every row is an icon ({@link RowColumns#ICONS_FROM} rows or more)
     */
    private record Stack(
            boolean hunger,
            boolean fish,
            boolean beacon,
            boolean bakery,
            boolean fbbIcons,
            List<Passives.Line> passives,
            List<PassiveRow> passiveRows,
            List<DrHudText.Effect> iconEffs,
            List<Passives.Line> iconDebuffs,
            boolean allIcons,
            boolean prof,
            boolean buffsIn,
            boolean profIn) {

        /** The Move HUD ids of the frame, the buffs and the profession bar. */
        static final String PLAYER = "player", BUFFS = "buffs", PROFESSION = "profession";

        static Stack of(Player p) {
            boolean ed = HudView.editing();
            List<Passives.Line> debuffs = debuffs(p, ed);
            List<DrHudText.Effect> effs = BossBars.statusHidden() ? shownEffects(DrBarsState.effects()) : List.of();
            List<Passives.Line> passives = passives(p, ed);
            boolean fish = BuffBar.active(System.currentTimeMillis()) || ed;
            boolean beacon = !PlayerState.activeBeacons().isEmpty() || ed;
            boolean bakery = !PlayerState.activeBakery().isEmpty() || ed;
            List<PassiveRow> passiveRows = EnergyHud.passiveRows(passives);
            int lines = 0;
            for (PassiveRow r : passiveRows) lines += r.lines().size();
            int buffs = (fish ? 1 : 0) + (beacon ? 1 : 0) + (bakery ? 1 : 0) + lines;
            boolean all = RowColumns.of(buffs).icons();
            boolean fbbIcons = all || RowColumns.buffsAsIcons(buffs);
            return new Stack(
                    HudSettings.HIDE_VANILLA_STATUS.get() && HudSettings.FRAME_FOOD.get() && centreFoodHeight(p) == 0,
                    fish,
                    beacon,
                    bakery,
                    fbbIcons,
                    passives,
                    all ? List.of() : passiveRows,
                    withoutAilments(effs, debuffs),
                    debuffs,
                    all,
                    professionType(p) != null,
                    HudSettings.BUFFS_IN_FRAME.get() || HudView.stackedWith(BUFFS, PLAYER, BUFFS_PIVOT),
                    HudView.stackedWith(PROFESSION, PLAYER, PROFESSION_PIVOT));
        }

        /** The status effects left after the ones whose source already has a row: {@link EffectSources} hides only speed, strength,
         * resistance and saturation while their class ability or beacon runs; every other effect shows. */
        private static List<DrHudText.Effect> shownEffects(List<DrHudText.Effect> effs) {
            long now = System.currentTimeMillis();
            EffectSources.Active active = new EffectSources.Active() {
                @Override
                public boolean ability(String name) {
                    AbilityState st = SharedAbilities.get();
                    long ended = st.endedAt(name);
                    return st.isActive(name, now) || (ended >= 0 && now - ended < ABILITY_EFFECT_GRACE_MS);
                }

                @Override
                public boolean beacon(String title) {
                    for (PlayerState.Buff b : PlayerState.activeBeacons())
                        if (b.text.toLowerCase(Locale.ROOT).startsWith(title)) return true;
                    return false;
                }
            };
            List<DrHudText.Effect> out = new ArrayList<>();
            for (DrHudText.Effect e : effs) if (!EffectSources.hidden(e.name, active)) out.add(e);
            return out;
        }

        /** The status effects not already shown as an ailment: the ailment's entry carries the mod's timing, so DR's icon is dropped. */
        private static List<DrHudText.Effect> withoutAilments(
                List<DrHudText.Effect> effs, List<Passives.Line> debuffs) {
            List<DrHudText.Effect> out = new ArrayList<>();
            List<String> shown = debuffs.stream().map(Passives.Line::name).toList();
            for (DrHudText.Effect e : effs) if (!EffectSources.shownAsAilment(e.name, shown)) out.add(e);
            return out;
        }

        /** The icons of the fish, beacon and bakery buffs (when they are icons) and of the passives (when every row is an icon). */
        int buffIcons() {
            int n = allIcons ? passives.size() : 0;
            if (fbbIcons) n += (fish ? 1 : 0) + (beacon ? 1 : 0) + (bakery ? 1 : 0);
            return n;
        }

        /** The icons on the frame's icon line: status effects, ailments, and the buffs' icons while they stack in the frame. */
        int iconCount() {
            return iconEffs.size() + iconDebuffs.size() + (buffsIn ? buffIcons() : 0);
        }

        /** The height the icon line takes under the hunger and profession rows. */
        int iconHeight() {
            return IconLayout.iconsHeight(iconCount());
        }

        /** The rows the buffs take: fish, beacon and bakery as rows and the passive rows. */
        int buffRowCount() {
            return (fish && !fbbIcons ? 1 : 0)
                    + (beacon && !fbbIcons ? 1 : 0)
                    + (bakery && !fbbIcons ? 1 : 0)
                    + passiveRows.size();
        }

        /** The height in px of the buff rows: {@link #ROW} each, plus {@link #LINE} for each extra line of a tall row. */
        int buffRowsHeight() {
            int h = buffRowCount() * ROW;
            for (PassiveRow r : passiveRows) h += (r.lines().size() - 1) * LINE;
            return h;
        }

        /** Whether the frame keeps the profession bar's row: only while it is stacked there. */
        boolean frameProf() {
            return prof && profIn;
        }

        /** The skill-tree passives working now (one sample row in the Move HUD editor). */
        private static List<Passives.Line> passives(Player p, boolean editing) {
            if (!HudSettings.PASSIVE_HUD.get()) return List.of();
            int[] allies = PartyNames.alliesNear(p, 15);
            List<Passives.Line> live = PassiveWatch.lines(
                            p, hpShare(p), AbilityTimers.rogue(), allies[0], allies[1], PartyNames.enemiesNear(p, 25))
                    .stream()
                    .filter(Stack::passiveShown)
                    .toList();
            if (!live.isEmpty() || !editing) return live;
            long now = System.currentTimeMillis();
            return List.of(new Passives.Line("Adrenaline", "+6/s energy regen", now - 3000L, now + 5000L, 0, 0));
        }

        /** The ailments on the player (one sample row in the Move HUD editor), each with its time left. */
        private static List<Passives.Line> debuffs(Player p, boolean editing) {
            if (!HudSettings.DEBUFF_HUD.get()) return List.of();
            long now = System.currentTimeMillis();
            List<Passives.Line> out = new ArrayList<>();
            for (MobEffectInstance e : p.getActiveEffects()) {
                Ailments.Ailment a = Ailments.byEffect(e.getEffect().getRegisteredName());
                if (a == null || !debuffShown(a)) continue;
                long end = now + e.getDuration() * 50L;
                out.add(new Passives.Line(a.name(), a.text(), end - a.ticks() * 50L, end, 0, 0));
            }
            if (out.isEmpty() && editing)
                out.add(new Passives.Line("Scorched", "taking 15% more damage", now - 2000L, now + 6000L, 0, 0));
            return out;
        }

        private static boolean debuffShown(Ailments.Ailment a) {
            return switch (a.key()) {
                case "scorch" -> HudSettings.DEBUFF_SCORCH.get();
                case "shock" -> HudSettings.DEBUFF_SHOCK.get();
                case "chill" -> HudSettings.DEBUFF_CHILL.get();
                case "purify" -> HudSettings.DEBUFF_PURIFY.get();
                case "poison" -> HudSettings.DEBUFF_POISON.get();
                case "glow" -> HudSettings.DEBUFF_GLOW.get();
                default -> HudSettings.DEBUFF_SLOW.get();
            };
        }

        /** Whether the buff-row settings let this row show: its group, and the player's class. */
        private static boolean passiveShown(Passives.Line l) {
            boolean group = switch (Passives.group(l.name())) {
                case KILL -> HudSettings.PASSIVE_KILL.get();
                case FIGHT_START -> HudSettings.PASSIVE_FIGHT.get();
                case LOW_HP -> HudSettings.PASSIVE_LOW_HP.get();
                case STACKING -> HudSettings.PASSIVE_STACKING.get();
                case NEARBY -> HudSettings.PASSIVE_NEARBY.get();
                case MODIFIER -> HudSettings.PASSIVE_MODIFIER.get();
                case OTHER -> HudSettings.PASSIVE_OTHER.get();
            };
            DrBarsState.Player pl = DrBarsState.player();
            String cls = pl == null || pl.cls == null ? "" : pl.cls;
            boolean mine = switch (cls) {
                case "Rogue" -> HudSettings.PASSIVE_ROGUE.get();
                case "Reaver" -> HudSettings.PASSIVE_REAVER.get();
                case "Warrior" -> HudSettings.PASSIVE_WARRIOR.get();
                case "Paladin" -> HudSettings.PASSIVE_PALADIN.get();
                default -> true;
            };
            Setting<Boolean> node = HudSettings.passiveNode(l.name());
            return group && mine && (node == null || node.get());
        }

        /** How far under the frame's top the profession bar starts: right under the hunger row. */
        int profTop() {
            return HUNGER_Y + (hunger ? ROW : 0);
        }

        /** How far under the frame's top the first row of the buffs starts: under hunger, the profession bar and the icon line. */
        int rowsTop() {
            return profTop() + (frameProf() ? ROW : 0) + iconHeight();
        }

        /** The height of everything under the HP / XP bars. */
        int content() {
            return rowsTop() - HUNGER_Y + (buffsIn ? buffRowsHeight() : 0);
        }

        /**
         * The frame's height down to its last row: at least the frame's own, taller when more rows than its room stack
         * (the anchors move down by the difference, so it grows downward).
         */
        int height() {
            return frameHeightPx(content());
        }
    }

    /** How far under the frame's top the buff rows and the profession bar start (the scale pivot of their elements). */
    private static final int BUFFS_PIVOT = 54, PROFESSION_PIVOT = 44;

    /** How long after a class ability ends its status effects still count as its (they outlast its "worn off" line a moment). */
    private static final long ABILITY_EFFECT_GRACE_MS = 1500L;

    /** The frame's height with {@code rows} full rows under its HP / XP bars. */
    static int frameHeight(int rows) {
        return frameHeightPx(rows * ROW);
    }

    /** The frame's height with {@code content} px of rows under its HP / XP bars. */
    static int frameHeightPx(int content) {
        return Math.max(FRAME_H, HUNGER_Y + content);
    }

    /**
     * DRT's HP / XP frame follows the Player bar switch: it is drawn exactly while DRT hides DR's own player bar, so one of
     * the two is on screen, never both.
     */
    static boolean frameShown() {
        return HudSettings.OBJ_PLAYER_BAR.get();
    }

    private static boolean shown(Minecraft mc) {
        return mc.player != null && !mc.player.isSpectator();
    }

    private static UiNode playerModel() {
        Minecraft mc = Minecraft.getInstance();
        if (!shown(mc)) return null;
        Player p = mc.player;
        Stack s = Stack.of(p);
        frameGrowth = growth(s.height());
        return new UiNode.Canvas(
                "player", FRAME_W + 2 * PAD, s.height() + 2 * PAD, (g, w, h, pt) -> drawPlayer(g, p, s));
    }

    /**
     * The frame, the hunger row, the icon line under its bars (status effects, ailments, and the buffs that are icons) and the
     * full-width rows below it: the buff rows (when they stack here) and the status effects. The profession bar, its own element,
     * keeps the row under the hunger row.
     */
    private static void drawPlayer(Painter g, Player p, Stack s) {
        DrBarsState.Player pl = framePlayer();
        int frameTop = PAD;
        if (pl != null) playerFrame(g, pl, PAD, frameTop);
        int y = frameTop + HUNGER_Y;
        if (s.hunger()) {
            hungerBar(g, p, PAD, y, FRAME_W);
            y += ROW;
        }
        if (s.frameProf()) y += ROW;
        drawIcons(g, iconCells(s), PAD, y);
        y += s.iconHeight();
        if (HudSettings.BUFFS_IN_FRAME.get()) drawBuffRows(g, s, y); // the frame draws them: no element of their own
        if (s.buffsIn()) y += s.buffRowsHeight();
    }

    /**
     * The profession bar, its own Move HUD element: by default on the row under the hunger row. The canvas runs from that row down
     * to the frame's bottom edge, so the frame's bottom anchor puts it where it stacked; the frame keeps the row's room.
     */
    private static UiNode professionModel() {
        Minecraft mc = Minecraft.getInstance();
        if (!shown(mc)) return null;
        Player p = mc.player;
        Stack s = Stack.of(p);
        if (!s.prof()) {
            // Without a tool in hand there is no bar; the Move HUD editor shows a sample so the element can be found
            // and moved.
            if (!HudView.editing()) return null;
            return new UiNode.Canvas(
                    "profession", FRAME_W + 2 * PAD, ROW + 2 * PAD, (g, w, h, pt) -> professionSample(g, PAD, PAD));
        }
        if (!s.profIn()) // moved on its own: just its row
        return new UiNode.Canvas(
                    "profession", FRAME_W + 2 * PAD, ROW + 2 * PAD, (g, w, h, pt) -> professionBar(g, p, PAD, PAD));
        return new UiNode.Canvas(
                "profession",
                FRAME_W + 2 * PAD,
                s.height() - s.profTop() + 2 * PAD,
                (g, w, h, pt) -> professionBar(g, p, PAD, PAD));
    }

    /**
     * The timed buffs, their own Move HUD element: where they stack under the icon line by default. The canvas runs from the first
     * buff row down to the frame's bottom edge (the status effects below the buffs take that room), so the same bottom
     * anchor as the frame's puts the rows where they stacked. Moved on its own, it holds its own icon line (the buffs that are
     * icons) above its rows.
     */
    private static UiNode buffsModel() {
        Minecraft mc = Minecraft.getInstance();
        if (!shown(mc)) return null;
        Stack s = Stack.of(mc.player);
        int n = s.buffRowCount();
        int ownIcons = s.buffsIn() ? 0 : s.buffIcons();
        int ownH = IconLayout.iconsHeight(ownIcons) + s.buffRowsHeight();
        buffsGrowth = s.buffsIn() ? growth(s.height()) : Math.max(0, ownH - ROW);
        if ((n == 0 && ownIcons == 0) || HudSettings.BUFFS_IN_FRAME.get()) return null;
        int h = s.buffsIn() ? s.height() - s.rowsTop() : ownH;
        return new UiNode.Canvas("buffs", FRAME_W + 2 * PAD, h + 2 * PAD, (g, w, ch, pt) -> {
            int y = PAD;
            if (ownIcons > 0) {
                drawIcons(g, buffCells(s), PAD, y);
                y += IconLayout.iconsHeight(ownIcons);
            }
            drawBuffRows(g, s, y);
        });
    }

    /** The buff and passive rows (full size, one column) from {@code y} down; the buffs that are icons are not rows. */
    private static void drawBuffRows(Painter g, Stack s, int y) {
        int[] at = {y};
        // double-height rows (wrapped merged passives) head the stack, the single rows follow in their usual order
        for (PassiveRow r : s.passiveRows())
            if (r.lines().size() > 1) buffRow(g, at, r.lines().size(), (pg, x, py) -> passiveRow(pg, x, py, r));
        if (s.fish() && !s.fbbIcons()) buffRow(g, at, 1, EnergyHud::buffBar);
        if (s.beacon() && !s.fbbIcons()) buffRow(g, at, 1, EnergyHud::beaconBar);
        if (s.bakery() && !s.fbbIcons()) buffRow(g, at, 1, EnergyHud::bakeryBar);
        for (PassiveRow r : s.passiveRows())
            if (r.lines().size() == 1) buffRow(g, at, 1, (pg, x, py) -> passiveRow(pg, x, py, r));
    }

    /** One entry of {@code lines} text lines at {@code at[0]}, then the next entry's top. */
    private static void buffRow(Painter g, int[] at, int lines, RowDraw draw) {
        draw.draw(g, PAD, at[0]);
        at[0] += ROW + (lines - 1) * LINE;
    }

    /** Draws one row with its left edge at {@code x} and top at {@code y}. */
    @FunctionalInterface
    private interface RowDraw {
        void draw(Painter g, int x, int y);
    }

    private static ItemStack PASSIVE_ICON;

    /** The class's icon from DR's skill tree at {@code (x, y)}, scaled; returns its width, 0 when the class has none. */
    static int classIcon(Painter g, @Nullable String cls, int x, int y, float scale) {
        Component icon = DrHudText.classIcon(cls);
        if (icon == null) return 0;
        g.pushScale(x, y, scale);
        g.text(icon, x, y, CoreTokens.WHITE, false);
        g.popScale();
        return (int) Math.ceil(g.width(icon) * scale);
    }

    /** What a passive row's bar shows: how full, its colour and the text on its right (time left, stacks or the held marker). */
    private record PassiveBar(float frac, ColourToken colour, String value) {}

    private static PassiveBar passiveBar(Passives.Line l) {
        long now = System.currentTimeMillis();
        if (l.end() > 0) {
            float frac = Math.max(0, Math.min(1, (l.end() - now) / (float) Math.max(1L, l.end() - l.start())));
            String left = HudSettings.PASSIVE_TIME.get()
                    ? String.format(Locale.ROOT, "%.1fs", Math.max(0, l.end() - now) / 1000F)
                    : "";
            return new PassiveBar(frac, CoreTokens.AMBER, left);
        }
        if (l.max() > 0)
            return new PassiveBar(
                    l.stacks() / (float) l.max(),
                    CoreTokens.ON,
                    HudSettings.PASSIVE_TIME.get() ? l.stacks() + "/" + l.max() : "");
        boolean low = Passives.LOW_HP.equals(l.held());
        return new PassiveBar(1F, low ? CoreTokens.RED : CoreTokens.ON, HudSettings.PASSIVE_HELD.get() ? l.held() : "");
    }

    /**
     * One skill-tree passive: the class's skill-tree icon (a book before the class is known), "Name · text" and its time left (amber, draining), its stacks (green, filling) or the
     * HP condition it holds under (red, full). A merged line shows its label and its members' texts on the one or two lines
     * {@code r} holds, the timer, stacks or held marker of its {@link PassiveGroups.Entry#timer()} on the first.
     */
    private static void passiveRow(Painter g, int x, int y, PassiveRow r) {
        DrBarsState.Player pl = DrBarsState.player();
        int iy = y + (r.lines().size() - 1) * LINE / 2; // the icon sits at the middle of a tall row
        if (classIcon(g, pl == null ? null : pl.cls, x + 2, iy - 1, 0.75F) == 0) {
            if (PASSIVE_ICON == null) PASSIVE_ICON = new ItemStack(Items.ENCHANTED_BOOK);
            ScaledText.icon(g, PASSIVE_ICON, x + 2, iy - 2, 0.5F);
        }
        Passives.Line l = r.entry().timer();
        PassiveBar bar = passiveBar(l);
        if (!r.entry().grouped()) {
            String desc = HudSettings.PASSIVE_DESC.get() ? l.name() + " · " + l.text() : l.name();
            row(g, x, y, bar.frac(), bar.colour(), desc, bar.value());
            return;
        }
        tallRow(g, x, y, bar.frac(), bar.colour(), r.lines(), bar.value());
    }

    /** The text width in px at normal size; render thread only. */
    private static int textWidth(String s) {
        return Minecraft.getInstance().font.width(s);
    }

    /** What a row's text is drawn at, relative to the font's size. */
    private static final float ROW_TEXT = 0.5F;

    /**
     * The passive rows as drawn: merged lines (setting "Group passives") with their wrapped text, the rest single. A merged
     * line's text fills the row beside its value without shrinking, so it wraps onto a second line (two at most).
     */
    private static List<PassiveRow> passiveRows(List<Passives.Line> passives) {
        List<PassiveGroups.Entry> entries = new ArrayList<>();
        if (HudSettings.PASSIVE_GROUP.get()) entries = PassiveGroups.merge(passives);
        else for (Passives.Line l : passives) entries.add(new PassiveGroups.Entry(null, List.of(l)));
        List<PassiveRow> out = new ArrayList<>();
        for (PassiveGroups.Entry e : entries) {
            if (!e.grouped()) {
                out.add(new PassiveRow(e, List.of("")));
                continue;
            }
            int value = (int) Math.ceil(textWidth(valueReserve(e.timer())) * ROW_TEXT);
            int maxW = (int) ((FRAME_W - 14 - value - 8) / ROW_TEXT);
            List<String> tokens = e.tokens();
            if (!HudSettings.PASSIVE_DESC.get())
                tokens = e.members().stream().map(Passives.Line::name).toList();
            out.add(new PassiveRow(e, PassiveGroups.wrap(e.label(), tokens, maxW, EnergyHud::textWidth)));
        }
        return out;
    }

    /** The widest value a merged line's right side can show, so its wrap does not change as the seconds run down. */
    private static String valueReserve(Passives.Line l) {
        if (l.end() > 0) return HudSettings.PASSIVE_TIME.get() ? "00.0s" : "";
        if (l.max() > 0) return HudSettings.PASSIVE_TIME.get() ? "00/00" : "";
        return HudSettings.PASSIVE_HELD.get() ? l.held() : "";
    }

    /** The player's HP share: DR's Lv / HP bar (x / X HP), vanilla health as a fallback. */
    static float hpShare(Player p) {
        DrBarsState.Player pl = DrBarsState.player();
        return pl != null && pl.hpMax > 0 ? pl.hp / (float) pl.hpMax : p.getHealth() / Math.max(1F, p.getMaxHealth());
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

    /** One more line of a tall row: half-size text is 4.5 px high, so its lines sit right under each other. */
    static final int LINE = 5;

    /** Frame rows: class 7 + HP 11 + 2 + XP 9 + 3 + hunger 5 + 3 + fish buff 5 + 3 + profession bar 7. */
    static final int HUNGER_Y = 34, HUNGER_H = 5, PROF_H = 7, FRAME_H = 73;

    private static ItemStack GLOW_ICON, FOOD_ICON;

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

    /** A slim row bar right of a 14 px icon column: text left (shrunk to fit), value right. */
    private static void row(Painter g, int x, int y, float frac, ColourToken colour, String text, String value) {
        tallRow(g, x, y, frac, colour, List.of(text), value);
    }

    /**
     * A row bar of {@code lines.size()} text lines: one bar as tall as those rows (a wrapped merged passive is one double-height
     * bar, not two), each line {@link #LINE} below the last, the value right of the first.
     */
    private static void tallRow(
            Painter g, int x, int y, float frac, ColourToken colour, List<String> lines, String value) {
        int bx = x + 14, w = FRAME_W - 14, h = HUNGER_H + (Math.max(1, lines.size()) - 1) * LINE;
        g.fill(bx - 1, y - 1, w + 2, h + 2, CoreTokens.SCRIM_50);
        g.fill(bx, y, w, h, HudTokens.BAR_BACK);
        g.fill(bx, y, Math.round(w * Math.max(0, Math.min(1, frac))), h, alpha(colour));
        int vw = (int) Math.ceil(g.width(Component.literal(value)) * 0.5F);
        label(g, "\u00a7f" + value, bx + w - 2 - vw, y, 0.5F, false);
        for (int i = 0; i < lines.size(); i++)
            PanelDraw.fitLabel(g, "\u00a7f" + lines.get(i), bx + 2, y + i * LINE, w - vw - 8, 0.5F);
    }

    // ------------------------------------------------------------------ profession bar

    /**
     * Held pickaxe / spear: a mini XP bar like the player's. % = the tooltip's XP bar (green segments out of the total,
     * exact to 2 %); x = the item's dr:xp; X = the level's total from a profession EXP line read at that level (none is saved).
     */
    /** "mining" / "fishing" when a pickaxe / rod / spear is in hand, else null. */
    private static String professionType(Player p) {
        String type = DrItem.str(p.getMainHandItem(), DrTags.TYPE);
        return switch (ItemKind.of(type)) {
            case PICKAXE -> "mining";
            case FISHING_TOOL -> "fishing";
            default -> null;
        };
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
                maxed
                        ? ""
                        : max > 0
                                ? String.format(Locale.ROOT, "%,d / %,d", cur, max)
                                : String.format(Locale.ROOT, "%,d XP", cur));
    }

    /** The Move HUD editor's profession bar when no tool is in hand. */
    private static void professionSample(Painter g, int x, int y) {
        int badge = 12;
        g.fill(x + badge - 1, y - 1, 13, PROF_H + 2, CoreTokens.SCRIM_50);
        label(g, "\u00a7e7", x + badge + 4, y + 1, 0.55F, false);
        bar(
                g,
                x + badge + 14,
                y,
                FRAME_W - badge - 14,
                PROF_H,
                0.6F,
                alpha(HudTokens.PROF_BAR_DARK),
                alpha(HudTokens.PROF_BAR_LIGHT),
                "60%",
                "Profession XP");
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
        float hp = hpShare(p);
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

    private static final String BAKERY_SAMPLE = "30% DEX MULTIPLIER, +3% EXECUTE";

    /** DR's bakery text as a short row: "30% DEX MULTIPLIER, +3% EXECUTE" as "+30% Dex, +3% Execute". */
    static String bakeryText(String text) {
        StringBuilder out = new StringBuilder();
        for (String part : text.replaceAll("(?i)\\s*MULTIPLIER", "").split(",")) {
            String t = part.trim();
            if (t.isEmpty()) continue;
            if (out.length() > 0) out.append(", ");
            if (Character.isDigit(t.charAt(0))) out.append('+');
            StringBuilder word = new StringBuilder();
            for (String w : t.split(" ")) {
                if (word.length() > 0) word.append(' ');
                word.append(
                        w.isEmpty() || !Character.isLetter(w.charAt(0))
                                ? w
                                : w.charAt(0) + w.substring(1).toLowerCase(Locale.ROOT));
            }
            out.append(word);
        }
        return out.toString();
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
        String desc = b != null ? (food ? bakeryText(b.text) : b.text) : food ? bakeryText(BAKERY_SAMPLE) : previewText;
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
                "+12% MOVEMENT SPEED");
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

    /** "Rogue · Neutral": class and PvP alignment (from chat). The region, sub-region and coordinates are the minimap's caption now. */
    private static String headerText(DrBarsState.Player pl) {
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
    private static DrBarsState.@Nullable Player framePlayer() {
        DrBarsState.Player pl =
                DrBarsState.player() != null ? DrBarsState.player() : HudView.editing() ? sample() : null;
        return pl != null && frameShown() ? pl : null;
    }

    /**
     * The icon line under the hunger and profession rows, {@link IconLayout#PER_ROW} to a row, the first row at {@code top} and the
     * next rows stacked downward ({@link IconLayout#rowY}).
     */
    private static void drawIcons(Painter g, List<FrameIcons.Cell> cells, int x, int top) {
        for (int i = 0; i < cells.size(); i++) {
            IconLayout.Slot sl = IconLayout.slot(i);
            FrameIcons.draw(
                    g,
                    cells.get(i),
                    x + sl.col() * IconLayout.CELL_W,
                    IconLayout.rowY(top, sl.row()),
                    IconLayout.CELL_W);
        }
    }

    // ------------------------------------------------------------------ icon form

    /** The status effects, then the ailments, as icons. */
    private static List<FrameIcons.Cell> iconCells(Stack s) {
        List<FrameIcons.Cell> out = new ArrayList<>();
        for (DrHudText.Effect e : s.iconEffs()) out.add(effectCell(e));
        for (Passives.Line l : s.iconDebuffs()) out.add(debuffCell(l));
        if (s.buffsIn()) out.addAll(buffCells(s));
        return out;
    }

    /** The fish, beacon and bakery buffs (when they are icons), then every passive (when every row is an icon), as icons. */
    private static List<FrameIcons.Cell> buffCells(Stack s) {
        List<FrameIcons.Cell> out = new ArrayList<>();
        if (s.fbbIcons()) {
            if (s.fish()) out.add(fishCell());
            if (s.beacon()) out.add(beaconCell());
            if (s.bakery()) out.add(bakeryCell());
        }
        if (s.allIcons()) for (Passives.Line l : s.passives()) out.add(passiveCell(l));
        return out;
    }

    /** The seconds left to {@code end} (epoch ms), rounded up. */
    private static long secsLeft(long end) {
        return Math.max(0, (end - System.currentTimeMillis() + 999) / 1000);
    }

    /** DR's icon for the effect, its seconds beside it (the value as DR shows it when not a plain number), green or red by kind. */
    private static FrameIcons.Cell effectCell(DrHudText.Effect e) {
        String v = e.value();
        String text = DIGITS.matcher(v).matches() ? IconLayout.seconds(Long.parseLong(v)) : v;
        ColourToken colour = Effects.kind(e.name) == Effects.Kind.DEBUFF ? CoreTokens.RED : CoreTokens.GREEN;
        return FrameIcons.Cell.of((g, x, y) -> g.text(e.glyph(), x, y, CoreTokens.WHITE, false), text, colour);
    }

    /**
     * An ailment: the DR glyph of the status effect it rides on (the one the status-effect rows draw), its seconds left beside it;
     * Glowing, which DR has no glyph for, shows a glowstone.
     */
    private static FrameIcons.Cell debuffCell(Passives.Line l) {
        Ailments.Ailment a = Ailments.byName(l.name());
        DrHudText.Effect glyph = a == null ? null : DrHudText.glyph("effect_" + a.effect());
        return FrameIcons.Cell.of(
                (g, x, y) -> {
                    if (glyph != null) g.text(glyph.glyph(), x, y, CoreTokens.WHITE, false);
                    else {
                        if (GLOW_ICON == null) GLOW_ICON = new ItemStack(Items.GLOWSTONE);
                        ScaledText.icon(g, GLOW_ICON, x, y, 0.55F);
                    }
                },
                IconLayout.seconds(secsLeft(l.end())),
                CoreTokens.RED);
    }

    /** A skill-tree passive: its class's icon with the node's tag over the corner; its seconds, or its stacks. */
    private static FrameIcons.Cell passiveCell(Passives.Line l) {
        DrBarsState.Player pl = DrBarsState.player();
        String cls = pl == null ? null : pl.cls;
        String text;
        ColourToken colour = CoreTokens.AMBER;
        if (l.end() > 0) text = IconLayout.seconds(secsLeft(l.end()));
        else if (l.max() > 0) {
            text = l.stacks() + "/" + l.max();
            colour = CoreTokens.ON;
        } else text = "";
        return new FrameIcons.Cell(
                (g, x, y) -> {
                    if (classIcon(g, cls, x, y, 0.95F) == 0) {
                        if (PASSIVE_ICON == null) PASSIVE_ICON = new ItemStack(Items.ENCHANTED_BOOK);
                        ScaledText.icon(g, PASSIVE_ICON, x, y, 0.55F);
                    }
                },
                text,
                colour,
                PassiveTags.of(l.name()));
    }

    /** The fish buff: its fish with the time left. */
    private static FrameIcons.Cell fishCell() {
        long now = System.currentTimeMillis();
        boolean active = BuffBar.active(now);
        ItemStack icon = BuffBar.icon(active ? BuffBar.kind() : "Agility");
        return FrameIcons.Cell.of(
                (g, x, y) -> ScaledText.icon(g, icon, x, y, 0.55F),
                active ? IconLayout.seconds(secsLeft(BuffBar.endsAt())) : "95",
                CoreTokens.AMBER);
    }

    private static FrameIcons.Cell beaconCell() {
        if (BEACON_ICON == null) BEACON_ICON = new ItemStack(Items.BEACON);
        return timedCell(PlayerState.activeBeacons(), BEACON_ICON, false);
    }

    private static FrameIcons.Cell bakeryCell() {
        if (BAKERY_ICON == null) BAKERY_ICON = new ItemStack(Items.BREAD);
        return timedCell(PlayerState.activeBakery(), BAKERY_ICON, true);
    }

    /** The newest-ending buff of a list (the bakery's as its food) with its time left. */
    private static FrameIcons.Cell timedCell(List<PlayerState.Buff> active, ItemStack icon, boolean food) {
        PlayerState.Buff b = active.isEmpty() ? null : active.get(0);
        ItemStack shown = food ? FoodIcons.of(b != null ? b.text : "30% DEX MULTIPLIER") : icon;
        return FrameIcons.Cell.of(
                (g, x, y) -> ScaledText.icon(g, shown, x, y, 0.55F),
                b != null ? IconLayout.seconds(secsLeft(b.end)) : "95",
                CoreTokens.AMBER);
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
