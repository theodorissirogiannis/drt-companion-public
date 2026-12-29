package com.drtheory.companion.feature.hud;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.api.v0.HudPhase;
import com.drtheory.companion.api.v0.ServiceRef;
import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.api.v0.ui.UiAnchor;
import com.drtheory.companion.api.v0.ui.UiContribution;
import com.drtheory.companion.api.v0.ui.UiNode;
import com.drtheory.companion.api.v0.ui.UiSurface;
import com.drtheory.companion.api.v0.ui.VanillaPart;
import com.drtheory.companion.core.config.MiniMapConfig;
import com.drtheory.companion.core.config.MiniMapLayout;
import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.core.domain.DrWorlds;
import com.drtheory.companion.core.domain.DungeonInfo;
import com.drtheory.companion.core.domain.party.PartyDirection;
import com.drtheory.companion.core.domain.worldevent.Conquest;
import com.drtheory.companion.core.domain.worldevent.HotZone;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.core.text.Strip;
import com.drtheory.companion.feature.hud.guild.api.GuildTracker;
import com.drtheory.companion.feature.hud.nameplates.api.Nameplates;
import com.drtheory.companion.feature.hud.objectives.api.Headhunter;
import com.drtheory.companion.feature.hud.objectives.api.ObjectiveBars;
import com.drtheory.companion.feature.hud.objectives.api.Quests;
import com.drtheory.companion.feature.hud.status.api.StatusHud;
import com.drtheory.companion.feature.hud.tierlock.api.TierLockHud;
import com.drtheory.companion.platform.hudtext.DrBarsState;
import com.drtheory.companion.platform.hudtext.DrHudText;
import com.drtheory.companion.platform.hudtext.ObjectivesEntry;
import com.drtheory.companion.platform.hudtext.RunHud;
import com.drtheory.companion.platform.hudtext.parse.DrPanels;
import com.drtheory.companion.platform.map.PlaceNames;
import com.drtheory.companion.platform.session.PlayerState;
import com.drtheory.companion.platform.session.SharedDry;
import com.drtheory.companion.ui.CoreTokens;
import com.drtheory.companion.ui.PanelDraw;
import com.drtheory.companion.ui.ScaledText;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.ToIntFunction;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;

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

    /** The module-provided block at the end of the objectives stack (the refinery's); empty while no module provides it. */
    private static @Nullable ServiceRef<ObjectivesEntry> objectivesEntry;

    /** The run side's dungeon notes and gateway timer. */
    private static @Nullable ServiceRef<RunHud> runHud;

    /** Where the end-of-stack block comes from; the HUD module hands it over at registration. */
    static void bind(ServiceRef<ObjectivesEntry> ref, ServiceRef<RunHud> run, ServiceRef<PlaceNames> places) {
        objectivesEntry = ref;
        runHud = run;
        Nameplates.bindPlaces(places);
    }

    /** The elements' layout keys and contribution ids. */
    static final Id PARTY_ID = Id.of("hud", "party");

    static final Id OBJECTIVES_ID = Id.of("hud", "objectives");

    /** Draw positions among the panels: the party frames, then the objectives under them. */
    static final int PARTY_ORDER = 80, OBJECTIVES_ORDER = 81;

    /**
     * The party frames and the objectives stack, both on the screen's left edge with their top at a fixed distance from its
     * middle, whatever they show ({@link PanelsLayout}): the party's slot just above the objectives', and extra bars only
     * extend downward.
     */
    static List<UiContribution> contributions() {
        return List.of(
                UiContribution.of(
                                PARTY_ID,
                                UiSurface.OVERLAY,
                                UiAnchor.to(
                                        VanillaPart.SCREEN,
                                        UiAnchor.Edge.LEFT,
                                        UiAnchor.Edge.TOP_LEFT,
                                        PanelsLayout.LEFT,
                                        PanelsLayout.PARTY_DY),
                                PARTY_ORDER,
                                PanelsHud::partyModel)
                        .inPhase(HudPhase.PANELS),
                UiContribution.of(
                                OBJECTIVES_ID,
                                UiSurface.OVERLAY,
                                UiAnchor.to(
                                        VanillaPart.SCREEN,
                                        UiAnchor.Edge.LEFT,
                                        UiAnchor.Edge.TOP_LEFT,
                                        PanelsLayout.LEFT,
                                        PanelsLayout.OBJECTIVES_DY),
                                OBJECTIVES_ORDER,
                                PanelsHud::objectivesModel)
                        .inPhase(HudPhase.PANELS));
    }

    private static UiNode partyModel() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return null;
        DrPanels.Panel pn = DrBarsState.panel();
        // Off: DR draws its own panels.
        if (!BossBars.restyled() || !HudSettings.PARTY_HUD.get()) return null;
        boolean preview = HudView.preview("party");
        if (!(preview || (pn != null && pn.party) || HudView.editing())) return null;
        DrPanels.Panel shown = preview || pn == null || !pn.party ? HudPreview.party() : pn;
        boolean place = HudSettings.PARTY_PLACE.get();
        boolean sample = shown != pn;
        int w = partyWidth(), h = PanelsLayout.partyHeight(shown.members.size(), place);
        return new UiNode.Canvas("party", w, h, (g, cw, ch, pt) -> party(g, mc.font, shown, 0, 0, place, sample));
    }

    private static UiNode objectivesModel() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return null;
        boolean restyled = BossBars.restyled(); // off: DR draws its own panels, only the refinery block is left
        long now = System.currentTimeMillis();
        DrPanels.Panel pn = DrBarsState.panel();
        boolean objectivesOn = restyled && HudSettings.OBJECTIVES_HUD.get();
        boolean sample = HudView.editing() || HudView.preview("objectives");
        List<ObjectiveBars.Bar> bars = !objectivesOn
                ? List.of()
                : HudView.preview("objectives") ? preview(now) : ObjectiveBars.filter(bars(mc, pn, now));
        if (bars.isEmpty() && objectivesOn && HudView.editing()) bars = preview(now);
        // The refinery's block closes the stack, in the objectives' style.
        ObjectivesEntry provider = objectivesEntry == null ? null : objectivesEntry.find();
        DrPanels.Objective refinery = provider == null || !refineryShown(sample, inDungeon(mc), inConquest(mc))
                ? null
                : provider.entry(sample, now);
        if (refinery != null) {
            bars = new ArrayList<>(bars);
            bars.add(new ObjectiveBars.Bar(DrPanels.Kind.REFINERY, refinery));
        }
        DrPanels.Objective bakery = provider == null || !refineryShown(sample, inDungeon(mc), inConquest(mc))
                ? null
                : GuildTracker.bakeryEntry(sample, now);
        if (bakery != null) {
            bars = new ArrayList<>(bars);
            bars.add(new ObjectiveBars.Bar(DrPanels.Kind.REFINERY, bakery));
        }
        if (Quests.underObjectives() && !Quests.hiddenHere(mc)) {
            // The parchments as one window below the lead bar, its rows trimmed to the room under the others (the
            // screen's bottom).
            int others = 0;
            for (ObjectiveBars.Bar b : bars) others += barHeight(b, notes(b, mc.font)) + GAP;
            int used = others + HEAD_H + 2; // the window's own heading and padding come first, its rows after
            ObjectiveBars.Bar window = Quests.window(PanelsLayout.cardsThatFit(
                    Quests.rowHeights(), used, 0, mc.getWindow().getGuiScaledHeight()));
            if (window != null) bars = ObjectiveBars.withParchments(bars, List.of(window));
        }
        if (bars.isEmpty()) return null;
        List<ObjectiveBars.Bar> all = bars;
        int total = 0;
        for (ObjectiveBars.Bar b : all) total += barHeight(b, notes(b, mc.font)) + GAP;
        int height = Math.max(0, total - GAP);
        return new UiNode.Canvas(
                "objectives",
                W,
                height,
                (g, cw, ch, pt) -> objectives(g, mc.font, all, 0, 0, System.currentTimeMillis()));
    }

    private static List<ObjectiveBars.Bar> preview(long now) {
        return ObjectiveBars.withHeadhunter(
                ObjectiveBars.layout(
                        new ObjectiveBars.Input(
                                HudPreview.objectives(now), false, null, null, 0, null, 0, TierLockHud.preview(now)),
                        now),
                HudSettings.HEADHUNTER_COINS.get() ? Headhunter.sample() : null);
    }

    /** Whether the refinery block closes the stack: not inside a dungeon or a conquest, except in the Move HUD editor and Preview. */
    public static boolean refineryShown(boolean sample, boolean inDungeon, boolean inConquest) {
        return sample || !(inDungeon || inConquest);
    }

    /** Whether the player is in a conquest: the stack then shows the conquest bar alone. */
    private static boolean inConquest(Minecraft mc) {
        return mc.level != null
                && DrWorlds.isConquestDimension(
                        mc.level.dimension().identifier().toString());
    }

    /** Whether the player is in a dungeon instance: the stack then shows the dungeon's objective alone. */
    private static boolean inDungeon(Minecraft mc) {
        return mc.level != null
                && ObjectiveBars.isDungeonDimension(
                        mc.level.dimension().identifier().toString());
    }

    /** The bars for the real game state: DR's panel, the hot zone / conquest trackers and the dimension. */
    private static List<ObjectiveBars.Bar> bars(Minecraft mc, DrPanels.Panel pn, long now) {
        boolean dungeon = inDungeon(mc);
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
                                TierLockHud.bar(now)),
                        now),
                HudSettings.HEADHUNTER_COINS.get() ? Headhunter.coins() : null);
    }

    /**
     * The bar for being inside a conquest ({@code minecraft:conquest_*}), or null elsewhere. Built from the
     * conquest tracker's name and DR's panel entry (time left, points, see {@link ConquestPanel}) and the player's own points; ObjectiveBars then
     * shows it in place of Headhunter, Hot Zone and the outside Conquest bar. The top-10 board goes under it as small print ({@link #notes}).
     */
    private static DrPanels.Objective insideConquest(Minecraft mc, DrPanels.Panel pn, long now) {
        if (mc.level == null
                || !DrWorlds.isConquestDimension(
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
        boolean on = MiniMapLayout.wanted(Settings.MODULE_HUD.get(), MiniMapConfig.on(MiniMapConfig.Flag.ON));
        return PanelsLayout.partyWidth(
                on,
                MiniMapLayout.frameSize(MiniMapLayout.sizes()[MiniMapConfig.size()]),
                HudView.pct("minimap"),
                HudView.pct("party"));
    }

    private static int party(Painter g, Font font, DrPanels.Panel pn, int x, int y, boolean place, boolean sample) {
        final int W = partyWidth();
        Minecraft mc = Minecraft.getInstance();
        long now = System.currentTimeMillis();
        int rowH = PanelsLayout.rowHeight(place), h = PanelsLayout.partyHeight(pn.members.size(), place);
        g.fill(x, y, W, h, HudTokens.PANEL);
        String head = "§d§lPARTY §r§7" + (pn.size >= 0 ? pn.size + "/" + pn.max : "")
                + (pn.bonus != null ? " §8· §a" + pn.bonus : "");
        HudDraw.label(g, head, x + 3, y + 2, 0.6F, false);
        int ry = y + 11;
        for (DrPanels.Member m : pn.members) {
            int ix = x + 3;
            DrHudText.Effect w = m.weapon != null ? DrHudText.glyph(m.weapon) : null;
            if (w != null) ix += StatusHud.drawEffect(g, w, ix, ry - 1) + 1;
            String name = (m.leader ? "§6★ " : "") + "§f" + m.name + (m.level > 0 ? " §7" + m.level : "")
                    + (m.combat ? " §c⚔" : "");
            int ex = x + W - 3;
            for (int k = m.effects.size() - 1; k >= 0; k--) {
                DrHudText.Effect e = DrHudText.glyph("effect_" + m.effects.get(k));
                if (e == null) continue;
                ex -= 10;
                StatusHud.drawEffect(g, e, ex, ry - 1);
            }
            PanelDraw.fitLabel(g, name, ix, ry + 1, ex - ix - 2, 0.6F); // shrinks to the room left of the effect icons
            int by = ry + 9; // the bar's top
            if (place) {
                String where = sample ? Nameplates.PREVIEW_PLACE_LINE : Nameplates.placeLine(mc, m, now);
                if (where != null) PanelDraw.fitLabel(g, "§7" + where, x + 3, by, W - 6, 0.5F);
                by += PanelsLayout.PLACE_H;
            }
            float f = m.fraction();
            ColourToken light = f < 0
                    ? HudTokens.PARTY_UNKNOWN_LIGHT
                    : f > 0.5F ? HudTokens.HP_GREEN : f > 0.2F ? HudTokens.BAR_YELLOW : HudTokens.HP_RED;
            ColourToken dark = f < 0
                    ? HudTokens.PARTY_UNKNOWN_DARK
                    : f > 0.5F ? HudTokens.BAR_GREEN_DARK : f > 0.2F ? HudTokens.BAR_YELLOW_DARK : CoreTokens.RED_DARK;
            String right = memberRight(m);
            HudDraw.bar(
                    g,
                    x + 3,
                    by,
                    W - 6,
                    BAR_H,
                    f < 0 ? 1F : f,
                    HudDraw.alpha(dark),
                    HudDraw.alpha(light),
                    f < 0 ? "" : Math.round(f * 100) + "%",
                    right);
            // after the bar: drawn before it, the bar covered the arrow
            if (m.arrow >= 0 && m.distance >= 0) {
                double angle = sample ? PartyDirection.glyphAngle(m.arrow) : Nameplates.placeAngle(mc, m);
                if (!Double.isNaN(angle)) {
                    int tx = x + W - 3 - 2 - (int) Math.ceil(font.width(right) * 0.6F);
                    drawArrow(g, tx - ARROW_SIZE / 2 - 1, arrowCentreY(by), angle); // just left of the distance
                }
            }
            ry += rowH;
        }
        return h;
    }

    /** The party HP bar's height in pixels. */
    static final int BAR_H = 9;

    /** Side of the arrow PNG in texels: four per pixel of the {@link #ARROW_SIZE} box, so the game's linear sampling averages them cleanly. */
    static final int ARROW_TEX = 52;

    /**
     * Side of the square the arrow sprite is drawn in: the white arrow (without its black rim) spans 44/64 of the PNG, so it is as long
     * as the HP bar is high ({@link #BAR_H}) and turns inside the bar's row; the 1 px rim lies around it.
     */
    static final int ARROW_SIZE = Math.round(BAR_H * 64F / 44F);

    /** Pixels the arrow is moved down from the bar's middle: the owner's p30 test saw it poke above the bar. */
    static final int ARROW_DROP = 2;

    /** The y the arrow turns about for a bar whose top is {@code barTop}: the bar's middle ({@link #BAR_H} / 2) and {@link #ARROW_DROP}. */
    static int arrowCentreY(int barTop) {
        return barTop + BAR_H / 2 + ARROW_DROP;
    }

    /** The arrow sprite pointing {@code angle} degrees clockwise from straight up, centred on ({@code cx}, {@code cy}). */
    private static void drawArrow(Painter g, int cx, int cy, double angle) {
        g.pushPose();
        g.rotate(cx, cy, PartyDirection.spriteRadians(angle));
        g.texture(
                ARROW_TEXTURE,
                cx - ARROW_SIZE / 2,
                cy - ARROW_SIZE / 2,
                ARROW_SIZE,
                ARROW_SIZE,
                0,
                0,
                ARROW_TEX,
                ARROW_TEX,
                ARROW_TEX,
                ARROW_TEX,
                null);
        g.popPose();
    }

    static final Id ARROW_TEXTURE = Id.parse("drtcompanion:textures/hud/arrow_right");

    /** The text at the right of a member's bar: the HP, and DR's distance ("115m") when it printed one (it replaces the HP number; nothing when DR shows neither). */
    static String memberRight(DrPanels.Member m) {
        String hp = m.hp >= 0 ? String.format(Locale.ROOT, "%,d HP", m.hp) : "";
        if (m.distance < 0) return hp;
        return hp.isEmpty() ? m.distanceLabel() : hp + " · " + m.distanceLabel();
    }

    private static final int GAP = 3, HEAD_H = 11, TITLE_H = 12;

    private static ColourToken heading(DrPanels.Kind k) {
        switch (k) {
            case HEADHUNTER:
                return HudTokens.HEAD_HEADHUNTER;
            case HOT_ZONE:
                return HudTokens.HEAD_HOT_ZONE;
            case DUNGEON:
                return HudTokens.HEAD_DUNGEON;
            case NAMED_ELITE:
                return CoreTokens.RED_SOFT;
            case RIFT_TEAR:
                return HudTokens.HEAD_RIFT_TEAR;
            case GATEWAY:
                return CoreTokens.RED;
            case CONQUEST:
                return CoreTokens.YELLOW;
            case TIERLOCK:
                return HudTokens.HEAD_TIERLOCK;
            case QUEST:
                return HudTokens.HEAD_QUEST;
            case PARCHMENT:
                return CoreTokens.GREEN;
            case REFINERY:
                return HudTokens.HEAD_REFINERY;
            default:
                return HudTokens.HEAD_DEFAULT;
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
            String right = (isNew ? "NEW" : "")
                    + (max > 0 ? (isNew ? " " : "") + String.format(Locale.ROOT, "%,d / %,d", cur, max) : "");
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
                || !DrWorlds.isConquestDimension(
                        mc.level.dimension().identifier().toString())) return List.of();
        Conquest.State st = Conquest.live().state(System.currentTimeMillis());
        List<Conquest.Entry> board = st == null ? List.of() : st.board();
        String guild = PlayerState.guild();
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
        RunHud run = runHud == null ? null : runHud.find();
        DungeonInfo info = run == null ? null : run.dungeon();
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
    private static void objectives(Painter g, Font font, List<ObjectiveBars.Bar> bars, int x, int y, long now) {
        int by = y;
        for (ObjectiveBars.Bar b : bars) {
            List<String> n = notes(b, font);
            int h = barHeight(b, n);
            bar(g, font, b, x, by, h, now, n);
            by += h + GAP;
        }
    }

    /** A named elite's dry count in the card's top-right corner (nothing else on the card moves); nothing while it is unknown or off. */
    private static void eliteDry(Painter g, Font font, ObjectiveBars.Bar b, int x, int y) {
        if (b.kind() != DrPanels.Kind.NAMED_ELITE || !HudSettings.ELITE_CARD_DRY.get()) return;
        long dry = HudView.editing() ? 37 : SharedDry.eliteDry(b.goal().title);
        if (dry < 0) return;
        String v = "Dry: " + String.format(Locale.ROOT, "%,d", dry);
        int vw = (int) Math.ceil(font.width(v) * 0.5F);
        HudDraw.label(g, "\u00a77" + v, x + W - 3 - vw, y + 3, 0.5F, false);
    }

    private static void bar(
            Painter g, Font font, ObjectiveBars.Bar b, int x, int y, int h, long now, List<String> notes) {
        DrPanels.Objective o = b.goal();
        g.fill(x, y, W, h, HudTokens.PANEL);
        g.fill(x, y, 2, h, heading(b.kind()));
        DrHudText.Effect hi = o.icon != null && b.subtitle() == null ? DrHudText.glyph(o.icon) : null;
        int hx = x + 5;
        if (hi != null) hx += StatusHud.drawEffect(g, hi, hx, y - 1) + 2;
        if (b.kind() == DrPanels.Kind.PARCHMENT) {
            ScaledText.icon(g, new ItemStack(Items.FILLED_MAP), hx, y + 1, 0.55F);
            hx += 11;
        }
        PanelDraw.fitLabel(
                g,
                "§l"
                        + (b.kind() == DrPanels.Kind.QUEST
                                ? b.heading()
                                : b.heading().toUpperCase(Locale.ROOT)),
                hx,
                y + 2,
                x + W - 3 - hx,
                0.6F);
        eliteDry(g, font, b, x, y);
        int ry = y + HEAD_H;
        if (b.kind() == DrPanels.Kind.QUEST) {
            for (QuestLine l : questLines(o, font::width)) {
                HudDraw.label(g, l.text(), x + 6, ry, QUEST_SCALE, false);
                if (l.first()) {
                    String right = (l.max() > 0
                            ? (l.cur() >= l.max() ? "§a" : "§f")
                                    + String.format(Locale.ROOT, "%,d §8/ §7%,d", l.cur(), l.max())
                            : "");
                    String tag = l.isNew() ? "§e§lNEW" : "";
                    String both = tag + (!tag.isEmpty() && !right.isEmpty() ? " " : "") + right;
                    int bw = (int) Math.ceil(font.width(Strip.strip(both)) * QUEST_SCALE);
                    if (!both.isEmpty()) HudDraw.label(g, both, x + W - 4 - bw, ry, QUEST_SCALE, false);
                }
                ry += 8;
                if (l.lastOfStep() && l.max() > 0) {
                    float f = Math.min(1F, l.cur() / (float) l.max());
                    g.fill(x + 6, ry, W - 10, 2, HudTokens.TRACK);
                    g.fill(
                            x + 6,
                            ry,
                            Math.round((W - 10) * f),
                            2,
                            l.cur() >= l.max() ? CoreTokens.GREEN : HudTokens.PROGRESS_BLUE);
                    ry += 4;
                }
            }
            return;
        }
        if (b.subtitle() != null) {
            int ix = x + 5;
            DrHudText.Effect icon = o.icon != null ? DrHudText.glyph(o.icon) : null;
            if (icon != null) ix += StatusHud.drawEffect(g, icon, ix, ry - 2) + 2;
            // Whole name, shrunk to fit (named elites were clipped).
            PanelDraw.fitLabel(g, "§f§l" + b.subtitle(), ix, ry + 1, x + W - 3 - ix, 0.6F);
            ry += TITLE_H;
        }
        // DR's gateway entry has no timer: the time left from the gateway broadcasts (WorldEvents).
        long[] ge = gatewayEnd(o);
        if (ge != null) {
            // DR's own bar in the entry (its fill) when present; minutes from the broadcasts / the 15 min estimate.
            float bf = o.barFraction();
            long left = Math.max(0, (ge[0] - now) / 1000L);
            if (ge[1] == 0 && bf >= 0) left = Math.round(bf * 15 * 60);
            String v = (ge[1] == 1 ? "" : "~") + left / 60 + ":" + String.format(Locale.ROOT, "%02d", left % 60);
            HudDraw.label(g, "§7Time left", x + 6, ry, 0.55F, false);
            HudDraw.label(
                    g,
                    (left <= 60 ? "§c" : "§e") + v,
                    x + W - 4 - (int) Math.ceil(font.width(v) * 0.55F),
                    ry,
                    0.55F,
                    false);
            float f = bf >= 0 ? bf : Math.min(1F, left / 900F);
            g.fill(x + 6, ry + 7, W - 10, 1, HudTokens.TRACK);
            g.fill(x + 6, ry + 7, Math.round((W - 10) * f), 1, left <= 60 ? CoreTokens.RED : CoreTokens.AMBER);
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
                            : (done ? "§a" : "§f") + String.format(Locale.ROOT, "%,d", cur) + " §8/ §7"
                                    + String.format(Locale.ROOT, "%,d", max);
                    int vw = (int) Math.ceil(font.width(Strip.strip(v)) * 0.55F);
                    PanelDraw.fitLabel(g, "§7" + r[1], x + 6, ry, W - 14 - vw, 0.55F);
                    HudDraw.label(g, v, x + W - 4 - vw, ry, 0.55F, false);
                    g.fill(x + 6, ry + 7, W - 10, 2, HudTokens.TRACK);
                    g.fill(
                            x + 6,
                            ry + 7,
                            Math.round((W - 10) * f),
                            2,
                            done ? CoreTokens.GREEN : HudTokens.PROGRESS_BLUE);
                    ry += 12;
                    break;
                }
                case "timer": {
                    // A dungeon's timer counts up from DR's last reading ("Elapsed"); the others count down.
                    boolean up = o.countsUp();
                    long t = DrPanels.shownSeconds(r, up, now);
                    String v = (t >= 3600
                                    ? t / 3600 + ":" + String.format(Locale.ROOT, "%02d", t / 60 % 60)
                                    : String.valueOf(t / 60))
                            + ":" + String.format(Locale.ROOT, "%02d", t % 60);
                    int vw = (int) Math.ceil(font.width(v) * 0.55F);
                    String label = r.length > 4
                            ? (String) r[4]
                            : up ? "Elapsed" : "Time left"; // a conquest's timer carries its name
                    PanelDraw.fitLabel(g, "§7" + label, x + 6, ry, W - 14 - vw, 0.55F);
                    HudDraw.label(g, (up ? "§f" : t <= 60 ? "§c" : "§e") + v, x + W - 4 - vw, ry, 0.55F, false);
                    ry += 8;
                    break;
                }
                case "section":
                    PanelDraw.fitLabel(g, "§3§l" + r[1], x + 6, ry, W - 10, 0.5F);
                    ry += 8;
                    break;
                case "coins": {
                    String v = "§e" + String.format(Locale.ROOT, "%,d", (Long) r[1]) + " §7yours §8\u00b7 §b"
                            + String.format(Locale.ROOT, "%,d", (Long) r[2]) + " §7guild";
                    int vw = (int) Math.ceil(font.width(Strip.strip(v)) * 0.55F);
                    HudDraw.label(g, "§7Coins", x + 6, ry, 0.55F, false);
                    HudDraw.label(g, v, x + W - 4 - vw, ry, 0.55F, false);
                    ry += 8;
                    break;
                }
                default:
                    PanelDraw.fitLabel(g, "§7" + r[1], x + 6, ry, W - 10, 0.55F);
                    ry += 8;
            }
        }
        if (!notes.isEmpty()) {
            ry += 2;
            for (String n : notes) {
                HudDraw.label(g, n, x + 6, ry, NOTE_SCALE, false);
                ry += NOTE_H;
            }
        }
    }

    /** {end, exact} for a gateway objective without its own timer row, else null. */
    private static long[] gatewayEnd(DrPanels.Objective o) {
        if (!o.title.contains("Gateway")) return null;
        for (Object[] r : o.rows) if ("timer".equals(r[0])) return null;
        RunHud run = runHud == null ? null : runHud.find();
        return run == null ? null : run.gatewayEnd();
    }

    private PanelsHud() {}
}
