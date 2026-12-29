package com.drtheory.companion.feature.hud.status;

import static com.drtheory.companion.feature.hud.EnergyHud.centreFoodHeight;
import static com.drtheory.companion.feature.hud.EnergyHud.shown;
import static com.drtheory.companion.feature.hud.HudDraw.PAD;
import static com.drtheory.companion.feature.hud.HudDraw.alpha;
import static com.drtheory.companion.feature.hud.HudDraw.bar;
import static com.drtheory.companion.feature.hud.HudDraw.label;
import static com.drtheory.companion.feature.hud.UnitFrame.FRAME_W;
import static com.drtheory.companion.feature.hud.UnitFrame.HUNGER_H;
import static com.drtheory.companion.feature.hud.UnitFrame.HUNGER_Y;
import static com.drtheory.companion.feature.hud.UnitFrame.LINE;
import static com.drtheory.companion.feature.hud.UnitFrame.PROF_H;
import static com.drtheory.companion.feature.hud.UnitFrame.ROW;
import static com.drtheory.companion.feature.hud.UnitFrame.classIcon;
import static com.drtheory.companion.feature.hud.UnitFrame.frameHeightPx;
import static com.drtheory.companion.feature.hud.UnitFrame.framePlayer;
import static com.drtheory.companion.feature.hud.UnitFrame.growth;
import static com.drtheory.companion.feature.hud.UnitFrame.hpShare;
import static com.drtheory.companion.feature.hud.UnitFrame.hungerBar;
import static com.drtheory.companion.feature.hud.UnitFrame.playerFrame;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.api.v0.ui.DataPalettes;
import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.api.v0.ui.UiNode;
import com.drtheory.companion.core.combat.AbilityState;
import com.drtheory.companion.core.config.Setting;
import com.drtheory.companion.core.domain.ItemKind;
import com.drtheory.companion.core.skills.Ailments;
import com.drtheory.companion.core.skills.EffectSources;
import com.drtheory.companion.core.skills.Effects;
import com.drtheory.companion.core.skills.PassiveGroups;
import com.drtheory.companion.core.skills.PassiveTags;
import com.drtheory.companion.core.skills.Passives;
import com.drtheory.companion.feature.hud.BossBars;
import com.drtheory.companion.feature.hud.HudSettings;
import com.drtheory.companion.feature.hud.HudTokens;
import com.drtheory.companion.feature.hud.HudView;
import com.drtheory.companion.feature.hud.IconLayout;
import com.drtheory.companion.feature.hud.UnitFrame;
import com.drtheory.companion.feature.hud.nameplates.api.Nameplates;
import com.drtheory.companion.feature.hud.status.skills.PassiveWatch;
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

/** The class status rows under the unit frame: passives, buffs, ailments, status effects and the profession bar, as rows or icons. */
public final class StatusRows {

    static final Pattern DIGITS = Pattern.compile("\\d+");

    /** Whether the buff-row settings let {@code l} show (tests). */
    static boolean passiveRowShown(Passives.Line l) {
        return Stack.passiveShown(l);
    }

    /** A passive row or merged line, with the one or two lines of text a merged line is drawn on. */
    record PassiveRow(PassiveGroups.Entry entry, List<String> lines) {}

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
    record Stack(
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
            List<PassiveRow> passiveRows = StatusRows.passiveRows(passives);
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
            int[] allies = Nameplates.alliesNear(p, 15);
            List<Passives.Line> live = PassiveWatch.lines(
                            p, hpShare(p), AbilityTimers.rogue(), allies[0], allies[1], Nameplates.enemiesNear(p, 25))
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
    static final int BUFFS_PIVOT = 54, PROFESSION_PIVOT = 44;

    /** How long after a class ability ends its status effects still count as its (they outlast its "worn off" line a moment). */
    static final long ABILITY_EFFECT_GRACE_MS = 1500L;

    /**
     * The profession bar, its own Move HUD element: by default on the row under the hunger row. The canvas runs from that row down
     * to the frame's bottom edge, so the frame's bottom anchor puts it where it stacked; the frame keeps the row's room.
     */
    public static UiNode professionModel() {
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
    public static UiNode buffsModel() {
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
    static void drawBuffRows(Painter g, Stack s, int y) {
        int[] at = {y};
        // double-height rows (wrapped merged passives) head the stack, the single rows follow in their usual order
        for (PassiveRow r : s.passiveRows())
            if (r.lines().size() > 1) buffRow(g, at, r.lines().size(), (pg, x, py) -> passiveRow(pg, x, py, r));
        if (s.fish() && !s.fbbIcons()) buffRow(g, at, 1, StatusRows::buffBar);
        if (s.beacon() && !s.fbbIcons()) buffRow(g, at, 1, StatusRows::beaconBar);
        if (s.bakery() && !s.fbbIcons()) buffRow(g, at, 1, StatusRows::bakeryBar);
        for (PassiveRow r : s.passiveRows())
            if (r.lines().size() == 1) buffRow(g, at, 1, (pg, x, py) -> passiveRow(pg, x, py, r));
    }

    /** One entry of {@code lines} text lines at {@code at[0]}, then the next entry's top. */
    static void buffRow(Painter g, int[] at, int lines, RowDraw draw) {
        draw.draw(g, PAD, at[0]);
        at[0] += ROW + (lines - 1) * LINE;
    }

    /** Draws one row with its left edge at {@code x} and top at {@code y}. */
    @FunctionalInterface
    interface RowDraw {
        void draw(Painter g, int x, int y);
    }

    private static ItemStack PASSIVE_ICON;

    public static UiNode playerModel() {
        Minecraft mc = Minecraft.getInstance();
        if (!shown(mc)) return null;
        Player p = mc.player;
        Stack s = Stack.of(p);
        UnitFrame.measureGrowth(UnitFrame.growth(s.height()));
        return new UiNode.Canvas(
                "player", FRAME_W + 2 * PAD, s.height() + 2 * PAD, (g, w, h, pt) -> drawPlayer(g, p, s));
    }

    /**
     * The frame, the hunger row, the icon line under its bars (status effects, ailments, and the buffs that are icons) and the
     * full-width rows below it: the buff rows (when they stack here) and the status effects. The profession bar, its own element,
     * keeps the row under the hunger row.
     */
    static void drawPlayer(Painter g, Player p, Stack s) {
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

    /** What a passive row's bar shows: how full, its colour and the text on its right (time left, stacks or the held marker). */
    record PassiveBar(float frac, ColourToken colour, String value) {}

    static PassiveBar passiveBar(Passives.Line l) {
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
    static void passiveRow(Painter g, int x, int y, PassiveRow r) {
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
    static int textWidth(String s) {
        return Minecraft.getInstance().font.width(s);
    }

    /** What a row's text is drawn at, relative to the font's size. */
    static final float ROW_TEXT = 0.5F;

    /**
     * The passive rows as drawn: merged lines (setting "Group passives") with their wrapped text, the rest single. A merged
     * line's text fills the row beside its value without shrinking, so it wraps onto a second line (two at most).
     */
    static List<PassiveRow> passiveRows(List<Passives.Line> passives) {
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
            out.add(new PassiveRow(e, PassiveGroups.wrap(e.label(), tokens, maxW, StatusRows::textWidth)));
        }
        return out;
    }

    /** The widest value a merged line's right side can show, so its wrap does not change as the seconds run down. */
    static String valueReserve(Passives.Line l) {
        if (l.end() > 0) return HudSettings.PASSIVE_TIME.get() ? "00.0s" : "";
        if (l.max() > 0) return HudSettings.PASSIVE_TIME.get() ? "00/00" : "";
        return HudSettings.PASSIVE_HELD.get() ? l.held() : "";
    }

    // ------------------------------------------------------------------ status effects

    /** An effect icon and value; returns its width. */
    public static int drawEffect(Painter g, DrHudText.Effect e, int x, int y) {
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
    static void row(Painter g, int x, int y, float frac, ColourToken colour, String text, String value) {
        tallRow(g, x, y, frac, colour, List.of(text), value);
    }

    /**
     * A row bar of {@code lines.size()} text lines: one bar as tall as those rows (a wrapped merged passive is one double-height
     * bar, not two), each line {@link #LINE} below the last, the value right of the first.
     */
    static void tallRow(Painter g, int x, int y, float frac, ColourToken colour, List<String> lines, String value) {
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
    static String professionType(Player p) {
        String type = DrItem.str(p.getMainHandItem(), DrTags.TYPE);
        return switch (ItemKind.of(type)) {
            case PICKAXE -> "mining";
            case FISHING_TOOL -> "fishing";
            default -> null;
        };
    }

    static void professionBar(Painter g, Player p, int x, int y) {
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
    static void professionSample(Painter g, int x, int y) {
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
    static float loreXpFraction(ItemStack st) {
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

    private static ItemStack BEACON_ICON, BAKERY_ICON;

    /** Beacon buffs ("Beacon Buff: +16% vs. MONSTERS (2m)"): cyan row under the fish buff. */
    static void beaconBar(Painter g, int x, int y) {
        if (BEACON_ICON == null) BEACON_ICON = new ItemStack(Items.BEACON);
        timedBuffBar(g, x, y, PlayerState.activeBeacons(), BEACON_ICON, HudTokens.BEACON_BAR, "+16% vs. MONSTERS");
    }

    static final String BAKERY_SAMPLE = "30% DEX MULTIPLIER, +3% EXECUTE";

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
    static void bakeryBar(Painter g, int x, int y) {
        if (BAKERY_ICON == null) BAKERY_ICON = new ItemStack(Items.BREAD);
        timedBuffBar(g, x, y, PlayerState.activeBakery(), BAKERY_ICON, HudTokens.BAKERY_BAR, "Bakery buff");
    }

    /** Newest-ending buff of a list as a slim bar (icon, buff text, time left; "+N" when several are active). */
    static void timedBuffBar(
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
    static void buffBar(Painter g, int x, int y) {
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
     * The icon line under the hunger and profession rows, {@link IconLayout#PER_ROW} to a row, the first row at {@code top} and the
     * next rows stacked downward ({@link IconLayout#rowY}).
     */
    static void drawIcons(Painter g, List<FrameIcons.Cell> cells, int x, int top) {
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
    static List<FrameIcons.Cell> iconCells(Stack s) {
        List<FrameIcons.Cell> out = new ArrayList<>();
        for (DrHudText.Effect e : s.iconEffs()) out.add(effectCell(e));
        for (Passives.Line l : s.iconDebuffs()) out.add(debuffCell(l));
        if (s.buffsIn()) out.addAll(buffCells(s));
        return out;
    }

    /** The fish, beacon and bakery buffs (when they are icons), then every passive (when every row is an icon), as icons. */
    static List<FrameIcons.Cell> buffCells(Stack s) {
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
    static long secsLeft(long end) {
        return Math.max(0, (end - System.currentTimeMillis() + 999) / 1000);
    }

    /** DR's icon for the effect, its seconds beside it (the value as DR shows it when not a plain number), green or red by kind. */
    static FrameIcons.Cell effectCell(DrHudText.Effect e) {
        String v = e.value();
        String text = DIGITS.matcher(v).matches() ? IconLayout.seconds(Long.parseLong(v)) : v;
        ColourToken colour = Effects.kind(e.name) == Effects.Kind.DEBUFF ? CoreTokens.RED : CoreTokens.GREEN;
        return FrameIcons.Cell.of((g, x, y) -> g.text(e.glyph(), x, y, CoreTokens.WHITE, false), text, colour);
    }

    /**
     * An ailment: the DR glyph of the status effect it rides on (the one the status-effect rows draw), its seconds left beside it;
     * Glowing, which DR has no glyph for, shows a glowstone.
     */
    static FrameIcons.Cell debuffCell(Passives.Line l) {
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
    static FrameIcons.Cell passiveCell(Passives.Line l) {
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
    static FrameIcons.Cell fishCell() {
        long now = System.currentTimeMillis();
        boolean active = BuffBar.active(now);
        ItemStack icon = BuffBar.icon(active ? BuffBar.kind() : "Agility");
        return FrameIcons.Cell.of(
                (g, x, y) -> ScaledText.icon(g, icon, x, y, 0.55F),
                active ? IconLayout.seconds(secsLeft(BuffBar.endsAt())) : "95",
                CoreTokens.AMBER);
    }

    static FrameIcons.Cell beaconCell() {
        if (BEACON_ICON == null) BEACON_ICON = new ItemStack(Items.BEACON);
        return timedCell(PlayerState.activeBeacons(), BEACON_ICON, false);
    }

    static FrameIcons.Cell bakeryCell() {
        if (BAKERY_ICON == null) BAKERY_ICON = new ItemStack(Items.BREAD);
        return timedCell(PlayerState.activeBakery(), BAKERY_ICON, true);
    }

    /** The newest-ending buff of a list (the bakery's as its food) with its time left. */
    static FrameIcons.Cell timedCell(List<PlayerState.Buff> active, ItemStack icon, boolean food) {
        PlayerState.Buff b = active.isEmpty() ? null : active.get(0);
        ItemStack shown = food ? FoodIcons.of(b != null ? b.text : "30% DEX MULTIPLIER") : icon;
        return FrameIcons.Cell.of(
                (g, x, y) -> ScaledText.icon(g, shown, x, y, 0.55F),
                b != null ? IconLayout.seconds(secsLeft(b.end)) : "95",
                CoreTokens.AMBER);
    }

    /**
     * How far a moved buffs element's rows reach below its first row, as the last model build measured them. The anchor moves
     * down by that much, so the rows grow downward and the element's first row stays where it is.
     */
    private static volatile int buffsGrowth;

    /** The buffs element's growth as the last model build measured it. */
    public static int measuredGrowth() {
        return buffsGrowth;
    }

    private static ItemStack GLOW_ICON;

    private StatusRows() {}
}
