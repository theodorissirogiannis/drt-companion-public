package com.drtheory.companion.app.hud;

import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.core.text.Strip;
import com.drtheory.companion.feature.event.Conquest;
import com.drtheory.companion.feature.event.HotZone;
import com.drtheory.companion.feature.hud.BossBars;
import com.drtheory.companion.feature.hud.ConquestPanel;
import com.drtheory.companion.feature.hud.DrHudText;
import com.drtheory.companion.feature.hud.EnergyHud;
import com.drtheory.companion.feature.hud.EventWatch;
import com.drtheory.companion.feature.hud.HeadhunterCoins;
import com.drtheory.companion.feature.hud.HudPos;
import com.drtheory.companion.feature.hud.HudPreview;
import com.drtheory.companion.feature.hud.ObjectiveBars;
import com.drtheory.companion.feature.hud.ObjectiveToggles;
import com.drtheory.companion.feature.hud.PanelsLayout;
import com.drtheory.companion.feature.hud.TextWrap;
import com.drtheory.companion.feature.hud.TierLock;
import com.drtheory.companion.feature.hud.TierLockLive;
import com.drtheory.companion.feature.hud.parse.DrPanels;
import com.drtheory.companion.feature.map.MapWorld;
import com.drtheory.companion.feature.map.view.MiniMapConfig;
import com.drtheory.companion.feature.map.view.MiniMapLayout;
import com.drtheory.companion.feature.refinery.RefineryHud;
import com.drtheory.companion.feature.run.DungeonInfo;
import com.drtheory.companion.feature.run.DungeonTracker;
import com.drtheory.companion.feature.run.WorldEvents;
import com.drtheory.companion.ui.PanelDraw;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.ToIntFunction;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * DRT's party frames and objectives panel, from DR's own (DrPanels; DR's are hidden while these are on).
 *  - Party (left, middle): "PARTY 2/15 · +6% loot", then per member: class weapon icon, ★ leader, name, level, ⚔ in
 *    combat, DR's effect icons, an HP bar coloured by % with DR's HP number.
 *  - Objectives (left, under the party): a stack of separate bars (ObjectiveBars picks and orders them: Headhunter + Hot Zone, or the
 *    Dungeon bar inside a dungeon, then Conquest, named elite, Rift, Infernal Gateway when active). Each bar is its own block with a coloured
 *    title, then its rows: progress ("Resources 0 / 750", "Wave 1 / 5", "Spawn 0 / 100") over a blue bar (green when done), "Time left 14:39"
 *    counting down ("Elapsed" counting up in a dungeon), text lines ("Minions Left: 5", "Total score: 0").
 * The hot zone and conquest bars come from the trackers when DR's panel lacks them (EventObjectives).
 * Both movable ("Party frames", "Objectives"), switchable in the settings and Always / Only chat / Preview (HudVisibility).
 */
public final class PanelsHud {

    static final int W = PanelsLayout.OBJECTIVE_W;

    public static void render(GuiGraphicsExtractor g, DeltaTracker dt) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || HudPos.hiddenByScreen(mc)) return;
        boolean restyled = BossBars.restyled(); // off: DR draws its own panels, only the refinery block is left
        long now = System.currentTimeMillis();
        DrPanels.Panel pn = BossBars.panel();
        int x = 4, y = PanelsLayout.partyTop(g.guiHeight());
        if (restyled && Settings.PARTY_HUD.get() && !HudPos.hiddenNow("party")) {
            boolean preview = HudPos.preview("party");
            if (preview || (pn != null && pn.party) || HudPos.editing())
                party(g, mc.font, preview || pn == null || !pn.party ? HudPreview.party() : pn, x, y);
        }
        if (!HudPos.hiddenNow("objectives")) {
            int ytop = PanelsLayout.objectivesTop(
                    g.guiHeight()); // fixed: never follows the party's height (see PanelsLayout)
            boolean objectivesOn = restyled && Settings.OBJECTIVES_HUD.get();
            boolean sample = HudPos.editing() || HudPos.preview("objectives");
            List<ObjectiveBars.Bar> bars = !objectivesOn
                    ? List.of()
                    : HudPos.preview("objectives") ? preview(now) : ObjectiveToggles.filter(bars(mc, pn, now));
            if (bars.isEmpty() && objectivesOn && HudPos.editing()) bars = preview(now);
            // The refinery's block closes the stack, in the objectives' style.
            DrPanels.Objective refinery = RefineryHud.entry(sample, now);
            if (refinery != null) {
                bars = new ArrayList<>(bars);
                bars.add(new ObjectiveBars.Bar(DrPanels.Kind.REFINERY, refinery));
            }
            if (!bars.isEmpty()) objectives(g, mc.font, bars, x, ytop, now);
        }
    }

    private static List<ObjectiveBars.Bar> preview(long now) {
        return ObjectiveBars.withHeadhunter(
                ObjectiveBars.layout(
                        new ObjectiveBars.Input(
                                HudPreview.objectives(now), false, null, null, 0, null, 0, TierLock.preview(now)),
                        now),
                Settings.HEADHUNTER_COINS.get() ? HeadhunterCoins.sample() : null);
    }

    /** The bars for the real game state: DR's panel, the hot zone / conquest trackers and the dimension. */
    private static List<ObjectiveBars.Bar> bars(Minecraft mc, DrPanels.Panel pn, long now) {
        boolean dungeon = mc.level != null
                && ObjectiveBars.isDungeonDimension(
                        mc.level.dimension().identifier().toString());
        Conquest c = Conquest.live();
        return ObjectiveBars.withHeadhunter(
                ObjectiveBars.layout(
                        new ObjectiveBars.Input(
                                pn,
                                dungeon,
                                insideConquest(mc, pn, now),
                                HotZone.region(now),
                                HotZone.secondsLeft(now),
                                c.state(now),
                                c.nextAt(now),
                                TierLockLive.bar(now)),
                        now),
                Settings.HEADHUNTER_COINS.get() ? HeadhunterCoins.coins() : null);
    }

    /**
     * The bar for being inside a conquest ({@code minecraft:conquest_*}), or null elsewhere. Built from the
     * conquest tracker's name and DR's panel entry (time left, points, see {@link ConquestPanel}) and the player's own points; ObjectiveBars then
     * shows it in place of Headhunter, Hot Zone and the outside Conquest bar. The top-10 board goes under it as small print ({@link #notes}).
     */
    private static DrPanels.Objective insideConquest(Minecraft mc, DrPanels.Panel pn, long now) {
        if (mc.level == null
                || !MapWorld.isConquestDimension(
                        mc.level.dimension().identifier().toString())) return null;
        Conquest c = Conquest.live();
        Conquest.State st = c.state(now);
        ConquestPanel.Reading r = ConquestPanel.read(pn);
        if (r.seconds() < 0 && st != null && st.endsAt() > 0 && !st.estimated())
            r = new ConquestPanel.Reading(Math.max(0, (st.endsAt() - now + 999L) / 1000L), r.points());
        return ConquestPanel.bar(st == null ? null : st.name(), r, c.myPoints(), now);
    }

    /** The party frame's width: the minimap's on-screen width (each element's own HUD scale), the objectives' width when the minimap is off. */
    private static int partyWidth() {
        HudPos.El mm = HudPos.get("minimap"), pa = HudPos.get("party");
        boolean on = MiniMapLayout.wanted(Settings.MODULE_HUD.get(), MiniMapConfig.on(MiniMapConfig.Flag.ON));
        return PanelsLayout.partyWidth(
                on,
                MiniMapLayout.frameSize(MiniMapLayout.sizes()[MiniMapConfig.size()]),
                mm == null ? 100 : mm.pct(),
                pa == null ? 100 : pa.pct());
    }

    private static int party(GuiGraphicsExtractor g, Font font, DrPanels.Panel pn, int x, int y) {
        final int W = partyWidth();
        int rowH = 22, h = 11 + pn.members.size() * rowH;
        HudPos.push(g, "party");
        g.fill(x, y, x + W, y + h, 0x70101318);
        String head = "§d§lPARTY §r§7" + (pn.size >= 0 ? pn.size + "/" + pn.max : "")
                + (pn.bonus != null ? " §8· §a" + pn.bonus : "");
        EnergyHud.label(g, font, head, x + 3, y + 2, 0.6F, false);
        int ry = y + 11;
        for (DrPanels.Member m : pn.members) {
            int ix = x + 3;
            DrHudText.Effect w = m.weapon != null ? DrHudText.glyph(m.weapon) : null;
            if (w != null) ix += DrHudText.drawEffect(g, font, w, ix, ry - 1) + 1;
            String name = (m.leader ? "§6★ " : "") + "§f" + m.name + (m.level > 0 ? " §7" + m.level : "")
                    + (m.combat ? " §c⚔" : "");
            int ex = x + W - 3;
            for (int k = m.effects.size() - 1; k >= 0; k--) {
                DrHudText.Effect e = DrHudText.glyph("effect_" + m.effects.get(k));
                if (e == null) continue;
                ex -= 10;
                DrHudText.drawEffect(g, font, e, ex, ry - 1);
            }
            PanelDraw.fitLabel(
                    g, font, name, ix, ry + 1, ex - ix - 2, 0.6F); // shrinks to the room left of the effect icons
            float f = m.fraction();
            int light = f < 0 ? 0xFF888888 : f > 0.5F ? 0xFF22C55E : f > 0.2F ? 0xFFEAB308 : 0xFFEF4444;
            int dark = f < 0 ? 0xFF555555 : f > 0.5F ? 0xFF16A34A : f > 0.2F ? 0xFFCA8A04 : 0xFFB91C1C;
            String right = memberRight(m);
            EnergyHud.bar(
                    g,
                    font,
                    x + 3,
                    ry + 9,
                    W - 6,
                    9,
                    f < 0 ? 1F : f,
                    EnergyHud.alpha(dark),
                    EnergyHud.alpha(light),
                    f < 0 ? "" : Math.round(f * 100) + "%",
                    right);
            // after the bar: drawn before it, the bar covered the arrow
            if (m.arrow >= 0 && m.distance >= 0) {
                DrHudText.Effect ar = DrHudText.glyph("arrow_" + m.arrow);
                if (ar != null) {
                    int tx = x + W - 3 - 2 - (int) Math.ceil(font.width(right) * 0.6F);
                    DrHudText.drawArrow(g, font, ar, tx - 11, ry + 9 + 4); // just left of the distance, as before
                }
            }
            ry += rowH;
        }
        HudPos.pop(g);
        HudPos.bounds("party", x, y, W, h);
        return h;
    }

    /** The text at the right of a member's bar: the HP, and DR's distance ("115m") when it printed one (it replaces the HP number; nothing when DR shows neither). */
    static String memberRight(DrPanels.Member m) {
        String hp = m.hp >= 0 ? String.format("%,d HP", m.hp) : "";
        if (m.distance < 0) return hp;
        return hp.isEmpty() ? m.distanceLabel() : hp + " · " + m.distanceLabel();
    }

    private static final int GAP = 3, HEAD_H = 11, TITLE_H = 12;

    private static int heading(DrPanels.Kind k) {
        switch (k) {
            case HEADHUNTER:
                return 0xFF5EEAD4;
            case HOT_ZONE:
                return 0xFFFB923C;
            case DUNGEON:
                return 0xFFC084FC;
            case NAMED_ELITE:
                return 0xFFF87171;
            case RIFT_TEAR:
                return 0xFFA78BFA;
            case GATEWAY:
                return 0xFFEF4444;
            case CONQUEST:
                return 0xFFFACC15;
            case TIERLOCK:
                return 0xFF67E8F9;
            case QUEST:
                return 0xFFFDE68A;
            case REFINERY:
                return 0xFFFDBA74;
            default:
                return 0xFF93C5FD;
        }
    }

    /** One drawn line of a quest step: the text (colour codes included), whether it opens its step, the step's tag / progress. */
    record QuestLine(
            String text, boolean first, boolean isNew, boolean current, long cur, long max, boolean lastOfStep) {}

    private static DrPanels.Objective questOf;
    private static List<QuestLine> questLines = List.of();

    /** The quest's steps wrapped to the bar's width (so nothing clips), cached for the entry. */
    static List<QuestLine> questLines(DrPanels.Objective o, ToIntFunction<String> width) {
        if (o == questOf) return questLines;
        List<QuestLine> out = new ArrayList<>();
        for (Object[] r : o.rows) {
            if (!"step".equals(r[0])) continue;
            boolean current = (Integer) r[2] == 1, isNew = (Boolean) r[3];
            long cur = (Long) r[4], max = (Long) r[5];
            String right =
                    (isNew ? "NEW" : "") + (max > 0 ? (isNew ? " " : "") + String.format("%,d / %,d", cur, max) : "");
            int rightW = right.isEmpty() ? 0 : (int) Math.ceil(width.applyAsInt(right) + 6 / QUEST_SCALE);
            int maxW = (int) Math.floor((W - 12) / QUEST_SCALE) - rightW;
            String mark = current ? "§f" : "§8\u2713 §7";
            List<String> lines = TextWrap.wrap(mark + (String) r[1], maxW, "  ", width);
            for (int k = 0; k < lines.size(); k++)
                out.add(new QuestLine(lines.get(k), k == 0, isNew, current, cur, max, k == lines.size() - 1));
        }
        questOf = o;
        questLines = out;
        return out;
    }

    static final float QUEST_SCALE = 0.55F;

    private static int questHeight(DrPanels.Objective o, ToIntFunction<String> width) {
        int h = 0;
        for (QuestLine l : questLines(o, width)) h += 8 + (l.lastOfStep() && l.max() > 0 ? 4 : 0);
        return h;
    }

    private static int barHeight(ObjectiveBars.Bar b, List<String> notes) {
        int h = HEAD_H + (b.subtitle() != null ? TITLE_H : 0);
        if (b.kind() == DrPanels.Kind.QUEST)
            return h + questHeight(b.goal(), s -> Minecraft.getInstance().font.width(s)) + 2;
        for (Object[] r : b.goal().rows) h += "frac".equals(r[0]) ? 12 : 8;
        if (gatewayEnd(b.goal()) != null) h += 10;
        if (!notes.isEmpty()) h += 2 + notes.size() * NOTE_H;
        return h + 2;
    }

    /** The small print under the Dungeon bar: what DR said on entry (key modifiers, loot, mob health), wrapped so it is never clipped. */
    static final float NOTE_SCALE = 0.5F;

    static final int NOTE_H = 6;
    private static DungeonInfo notesOf;
    private static List<String> notes = List.of();

    private static List<Conquest.Entry> boardOf;
    private static String boardGuild;
    private static List<String> boardNotes = List.of();

    /** The top-10 board under the inside-conquest bar, wrapped (rebuilt only when the board or the player's guild changes). */
    private static List<String> conquestNotes(Font font) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null
                || !MapWorld.isConquestDimension(
                        mc.level.dimension().identifier().toString())) return List.of();
        Conquest.State st = Conquest.live().state(System.currentTimeMillis());
        List<Conquest.Entry> board = st == null ? List.of() : st.board();
        String guild = EventWatch.guild();
        if (board != boardOf || !Objects.equals(guild, boardGuild)) {
            int maxW = (int) Math.floor((W - 10) / NOTE_SCALE);
            boardNotes = ConquestPanel.wrappedBoard(board, guild, maxW, font::width);
            boardOf = board;
            boardGuild = guild;
        }
        return boardNotes;
    }

    private static List<String> notes(ObjectiveBars.Bar b, Font font) {
        if (b.kind() == DrPanels.Kind.CONQUEST) return conquestNotes(font);
        if (b.kind() != DrPanels.Kind.DUNGEON) return List.of();
        DungeonInfo info = DungeonTracker.info();
        if (info == null) return List.of();
        if (info != notesOf) {
            int maxW = (int) Math.floor((W - 10) / NOTE_SCALE);
            List<String> out = new ArrayList<>();
            for (String[] l : info.lines())
                out.addAll(TextWrap.wrap(("mod".equals(l[0]) ? "§c" : "§7") + l[1], maxW, font::width));
            notes = out;
            notesOf = info;
        }
        return notes;
    }

    /** The stack: one block per bar (own fill, coloured title), GAP px between them; moves and scales as the "objectives" element. */
    private static void objectives(
            GuiGraphicsExtractor g, Font font, List<ObjectiveBars.Bar> bars, int x, int y, long now) {
        int total = 0;
        for (ObjectiveBars.Bar b : bars) total += barHeight(b, notes(b, font)) + GAP;
        total -= GAP;
        HudPos.push(g, "objectives");
        int by = y;
        for (ObjectiveBars.Bar b : bars) {
            List<String> n = notes(b, font);
            int h = barHeight(b, n);
            bar(g, font, b, x, by, h, now, n);
            by += h + GAP;
        }
        HudPos.pop(g);
        HudPos.bounds("objectives", x, y, W, total);
    }

    private static void bar(
            GuiGraphicsExtractor g, Font font, ObjectiveBars.Bar b, int x, int y, int h, long now, List<String> notes) {
        DrPanels.Objective o = b.goal();
        g.fill(x, y, x + W, y + h, 0x70101318);
        g.fill(x, y, x + 2, y + h, heading(b.kind()));
        DrHudText.Effect hi = o.icon != null && b.subtitle() == null ? DrHudText.glyph(o.icon) : null;
        int hx = x + 5;
        if (hi != null) hx += DrHudText.drawEffect(g, font, hi, hx, y - 1) + 2;
        PanelDraw.fitLabel(
                g,
                font,
                "§l"
                        + (b.kind() == DrPanels.Kind.QUEST
                                ? b.heading()
                                : b.heading().toUpperCase(Locale.ROOT)),
                hx,
                y + 2,
                x + W - 3 - hx,
                0.6F);
        int ry = y + HEAD_H;
        if (b.kind() == DrPanels.Kind.QUEST) {
            for (QuestLine l : questLines(o, font::width)) {
                EnergyHud.label(g, font, l.text(), x + 6, ry, QUEST_SCALE, false);
                if (l.first()) {
                    String right = (l.max() > 0
                            ? (l.cur() >= l.max() ? "§a" : "§f") + String.format("%,d §8/ §7%,d", l.cur(), l.max())
                            : "");
                    String tag = l.isNew() ? "§e§lNEW" : "";
                    String both = tag + (!tag.isEmpty() && !right.isEmpty() ? " " : "") + right;
                    int bw = (int) Math.ceil(font.width(Strip.strip(both)) * QUEST_SCALE);
                    if (!both.isEmpty()) EnergyHud.label(g, font, both, x + W - 4 - bw, ry, QUEST_SCALE, false);
                }
                ry += 8;
                if (l.lastOfStep() && l.max() > 0) {
                    float f = Math.min(1F, l.cur() / (float) l.max());
                    g.fill(x + 6, ry, x + W - 4, ry + 2, 0x80151821);
                    g.fill(
                            x + 6,
                            ry,
                            x + 6 + Math.round((W - 10) * f),
                            ry + 2,
                            l.cur() >= l.max() ? 0xFF22C55E : 0xFF4F6BFF);
                    ry += 4;
                }
            }
            return;
        }
        if (b.subtitle() != null) {
            int ix = x + 5;
            DrHudText.Effect icon = o.icon != null ? DrHudText.glyph(o.icon) : null;
            if (icon != null) ix += DrHudText.drawEffect(g, font, icon, ix, ry - 2) + 2;
            // Whole name, shrunk to fit (named elites were clipped).
            PanelDraw.fitLabel(g, font, "§f§l" + b.subtitle(), ix, ry + 1, x + W - 3 - ix, 0.6F);
            ry += TITLE_H;
        }
        // DR's gateway entry has no timer: the time left from the gateway broadcasts (WorldEvents).
        long[] ge = gatewayEnd(o);
        if (ge != null) {
            // DR's own bar in the entry (its fill) when present; minutes from the broadcasts / the 15 min estimate.
            float bf = o.barFraction();
            long left = Math.max(0, (ge[0] - now) / 1000L);
            if (ge[1] == 0 && bf >= 0) left = Math.round(bf * 15 * 60);
            String v = (ge[1] == 1 ? "" : "~") + left / 60 + ":" + String.format("%02d", left % 60);
            EnergyHud.label(g, font, "§7Time left", x + 6, ry, 0.55F, false);
            EnergyHud.label(
                    g,
                    font,
                    (left <= 60 ? "§c" : "§e") + v,
                    x + W - 4 - (int) Math.ceil(font.width(v) * 0.55F),
                    ry,
                    0.55F,
                    false);
            float f = bf >= 0 ? bf : Math.min(1F, left / 900F);
            g.fill(x + 6, ry + 7, x + W - 4, ry + 8, 0x80151821);
            g.fill(x + 6, ry + 7, x + 6 + Math.round((W - 10) * f), ry + 8, left <= 60 ? 0xFFEF4444 : 0xFFF59E0B);
            ry += 10;
        }
        for (Object[] r : o.rows) {
            switch ((String) r[0]) {
                case "frac": {
                    long cur = (Long) r[2], max = (Long) r[3];
                    boolean done = max > 0 && cur >= max;
                    float f = max > 0 ? Math.min(1F, cur / (float) max) : 0F;
                    // A named elite's spawn is a percentage ("1/100" read as 1 %).
                    String v = b.kind() == DrPanels.Kind.NAMED_ELITE
                            ? (done ? "§a" : "§f") + Math.round(f * 100) + "%"
                            : (done ? "§a" : "§f") + String.format("%,d", cur) + " §8/ §7" + String.format("%,d", max);
                    int vw = (int) Math.ceil(font.width(Strip.strip(v)) * 0.55F);
                    PanelDraw.fitLabel(g, font, "§7" + r[1], x + 6, ry, W - 14 - vw, 0.55F);
                    EnergyHud.label(g, font, v, x + W - 4 - vw, ry, 0.55F, false);
                    g.fill(x + 6, ry + 7, x + W - 4, ry + 9, 0x80151821);
                    g.fill(x + 6, ry + 7, x + 6 + Math.round((W - 10) * f), ry + 9, done ? 0xFF22C55E : 0xFF4F6BFF);
                    ry += 12;
                    break;
                }
                case "timer": {
                    // A dungeon's timer counts up from DR's last reading ("Elapsed"); the others count down.
                    boolean up = o.countsUp();
                    long t = DrPanels.shownSeconds(r, up, now);
                    String v =
                            (t >= 3600 ? t / 3600 + ":" + String.format("%02d", t / 60 % 60) : String.valueOf(t / 60))
                                    + ":" + String.format("%02d", t % 60);
                    int vw = (int) Math.ceil(font.width(v) * 0.55F);
                    String label = r.length > 4
                            ? (String) r[4]
                            : up ? "Elapsed" : "Time left"; // a conquest's timer carries its name
                    PanelDraw.fitLabel(g, font, "§7" + label, x + 6, ry, W - 14 - vw, 0.55F);
                    EnergyHud.label(g, font, (up ? "§f" : t <= 60 ? "§c" : "§e") + v, x + W - 4 - vw, ry, 0.55F, false);
                    ry += 8;
                    break;
                }
                case "section":
                    PanelDraw.fitLabel(g, font, "§3§l" + r[1], x + 6, ry, W - 10, 0.5F);
                    ry += 8;
                    break;
                case "coins": {
                    String v = "§e" + String.format("%,d", (Long) r[1]) + " §7yours §8\u00b7 §b"
                            + String.format("%,d", (Long) r[2]) + " §7guild";
                    int vw = (int) Math.ceil(font.width(Strip.strip(v)) * 0.55F);
                    EnergyHud.label(g, font, "§7Coins", x + 6, ry, 0.55F, false);
                    EnergyHud.label(g, font, v, x + W - 4 - vw, ry, 0.55F, false);
                    ry += 8;
                    break;
                }
                default:
                    PanelDraw.fitLabel(g, font, "§7" + r[1], x + 6, ry, W - 10, 0.55F);
                    ry += 8;
            }
        }
        if (!notes.isEmpty()) {
            ry += 2;
            for (String n : notes) {
                EnergyHud.label(g, font, n, x + 6, ry, NOTE_SCALE, false);
                ry += NOTE_H;
            }
        }
    }

    /** {end, exact} for a gateway objective without its own timer row, else null. */
    private static long[] gatewayEnd(DrPanels.Objective o) {
        if (!o.title.contains("Gateway")) return null;
        for (Object[] r : o.rows) if ("timer".equals(r[0])) return null;
        return WorldEvents.expiry("Infernal Gateway");
    }

    private PanelsHud() {}
}
