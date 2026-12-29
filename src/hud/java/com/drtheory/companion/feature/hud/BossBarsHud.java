package com.drtheory.companion.feature.hud;

import static com.drtheory.companion.platform.hudtext.parse.BarRules.ELITE;
import static com.drtheory.companion.platform.hudtext.parse.BarRules.QUEST;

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
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.feature.hud.objectives.api.ObjectiveToggles;
import com.drtheory.companion.feature.hud.status.api.StatusHud;
import com.drtheory.companion.platform.hudtext.DrBarsState;
import com.drtheory.companion.platform.hudtext.DrHudText;
import com.drtheory.companion.ui.CoreTokens;
import com.drtheory.companion.ui.MeasurePainter;
import com.drtheory.companion.ui.ScaledText;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.world.BossEvent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Draws DR's boss bars, restyled: the elite frames and quest cards {@link BossBars} collected in its tick. The parse, the
 * player / energy / effects state and the classification stay in {@link BossBars} (they work with the HUD module off).
 */
public final class BossBarsHud {

    private static final Pattern HP_NUMBER = Pattern.compile("^([\\d,]+) HP$");
    private static ItemStack[] ICONS;

    /** The elite frames' and quest cards' contribution ids; the frames are a Move HUD element, the cards are fixed. */
    static final Id ELITES_ID = Id.of("hud", "elites");

    static final Id QUEST_CARDS = Id.of("hud", "quest_cards");

    /** Draw positions among the panels: the quest cards, then the elite frames. */
    static final int QUEST_CARDS_ORDER = 10, ELITES_ORDER = 11;

    /** The room a frame's canvas keeps round its content: the icons and effects overhang the bar by up to 3 px. */
    static final int PAD = 3;

    /** The widest a quest card gets (the old limit was the frame's width less 16). */
    private static final int MAX_CARD_W = 320;

    /** Elite frames: 18 px tall, one every 24 px upward. */
    private static final int ELITE_H = 18, ELITE_STEP = 24;

    /**
     * The elite frames: right of the screen's centre, above the target frame's own spot ({@link MobHealthHud#aboveTarget}); each is
     * moved on its own in Move HUD. More frames stack upward.
     */
    static UiContribution elites() {
        return UiContribution.of(
                        ELITES_ID,
                        UiSurface.OVERLAY,
                        MobHealthHud.aboveTarget(),
                        ELITES_ORDER,
                        BossBarsHud::elitesModel)
                .underScreens()
                .inPhase(HudPhase.PANELS);
    }

    /** The quest cards: centred right above the 1-9 slots, stacking upward. Not a Move HUD element. */
    static UiContribution questCards() {
        return UiContribution.of(
                        QUEST_CARDS,
                        UiSurface.OVERLAY,
                        UiAnchor.to(VanillaPart.HOTBAR, UiAnchor.Edge.TOP, UiAnchor.Edge.BOTTOM, 0, -2),
                        QUEST_CARDS_ORDER,
                        BossBarsHud::questModel)
                .asFixed()
                .underScreens()
                .inPhase(HudPhase.PANELS);
    }

    private static void icons() {
        if (ICONS == null)
            ICONS = new ItemStack[] {new ItemStack(Items.WRITABLE_BOOK), new ItemStack(Items.WITHER_SKELETON_SKULL)};
    }

    /** The cards {@link #tick} collected, restyled and ordered; null when none draws (the restyle is off, nothing to show). */
    private static List<Object[]> cards() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !BossBars.restyled()) return null;
        boolean previewElite = HudView.preview("elites");
        if (DrBarsState.cards().isEmpty() && !HudView.editing() && !previewElite) return null;
        List<Object[]> cards = new ArrayList<>(DrBarsState.cards());
        // DR's 2026-11 objectives panel lists named elite spawns, rifts and gateways (PanelsHud): no separate frames
        // for
        // them. The fight itself (DR's enemy card: name, Lv, HP bar, "693 HP") still gets its elite frame — dropping
        // every non-quest card here hid the named elite's health bar (DR's own card is suppressed by the mixin).
        // Rift / gateway / conquest bars are not drawn at all any more: they stay vanilla's (see handles).
        if (DrBarsState.drHud())
            cards.removeIf(
                    c -> (Integer) c[0] != QUEST && !((Integer) c[0] == ELITE && ((String) c[5]).endsWith(" HP")));
        // A bar whose Objectives switch is off is DR's own again (handles() lets vanilla draw it): no DRT card for it.
        ObjectiveToggles.Switches sw = ObjectiveToggles.Switches.current();
        cards.removeIf(c -> !ObjectiveToggles.drtDraws((Integer) c[0], (String) c[5], sw));
        Collections.sort(cards, Comparator.comparingInt(o -> (Integer) o[0]));
        // Preview mode shows the sample elite instead of the real ones; the editor adds one when there is none.
        if (previewElite) cards.removeIf(c -> (Integer) c[0] == ELITE);
        if (previewElite || HudView.editing()) {
            boolean hasElite = false;
            for (Object[] c : cards) hasElite |= (Integer) c[0] == ELITE;
            if (!hasElite) {
                HudPreview.Boss bo = HudPreview.boss();
                cards.add(new Object[] {
                    ELITE,
                    "",
                    bo.name() + " \u00a77Lv " + bo.level(),
                    bo.fraction(),
                    BossEvent.BossBarColor.RED,
                    String.format(Locale.ROOT, "%,d HP", bo.hp()),
                    List.of(),
                    bo.name(),
                    0F,
                    0,
                    null
                });
            }
        }
        return cards;
    }

    private static UiNode elitesModel() {
        List<Object[]> cards = cards();
        List<Object[]> elites = new ArrayList<>();
        if (cards != null) for (Object[] c : cards) if ((Integer) c[0] == ELITE) elites.add(c);
        Set<String> names = new HashSet<>();
        for (Object[] c : elites) names.add((String) c[7]);
        DrBarsState.setEliteNames(names);
        if (elites.isEmpty()) return null;
        icons();
        int w = 0;
        for (Object[] c : elites) w = Math.max(w, eliteFrame(MeasurePainter.INSTANCE, 0, 0, c));
        int h = ELITE_H + ELITE_STEP * (elites.size() - 1);
        return new UiNode.Canvas(
                "elites", w + 2 * PAD, h + 2 * PAD, (g, cw, ch, pt) -> drawElites(g, elites, ch - PAD - ELITE_H));
    }

    /** The frames from the lowest up, the first one with its top at {@code top}. */
    private static void drawElites(Painter g, List<Object[]> elites, int top) {
        int y = top;
        for (Object[] c : elites) {
            eliteFrame(g, PAD, y, c);
            y -= ELITE_STEP;
        }
    }

    private static UiNode questModel() {
        List<Object[]> cards = cards();
        List<Object[]> quests = new ArrayList<>();
        if (cards != null) for (Object[] c : cards) if ((Integer) c[0] == QUEST) quests.add(c);
        if (quests.isEmpty()) return null;
        icons();
        int w = 0;
        for (Object[] c : quests) w = Math.max(w, cardWidth((String) c[2]));
        int cw = w;
        return new UiNode.Canvas(
                "quest_cards", cw, 20 + 24 * (quests.size() - 1), (g, pw, ph, pt) -> drawQuests(g, quests, cw, ph));
    }

    private static void drawQuests(Painter g, List<Object[]> quests, int cw, int ph) {
        int y = ph - 20;
        for (Object[] c : quests) {
            questCard(
                    g,
                    cw / 2,
                    y,
                    (String) c[2],
                    DrBarsState.liveProgress((UUID) c[10], (Float) c[3]),
                    (BossEvent.BossBarColor) c[4]);
            y -= 24;
        }
    }

    /** One elite card of {@link #cards}: its frame at {@code (x, top)}; returns the frame's width. */
    private static int eliteFrame(Painter g, int x, int top, Object[] c) {
        @SuppressWarnings("unchecked")
        List<DrHudText.Effect> efx = (List<DrHudText.Effect>) c[6];
        float over = c.length > 8 ? (Float) c[8] : 0F;
        int overHp = c.length > 9 ? (Integer) c[9] : 0;
        return eliteFrame(
                g,
                x,
                top,
                (String) c[2],
                DrBarsState.liveProgress((UUID) c[10], (Float) c[3]),
                (String) c[5],
                efx,
                over,
                overHp,
                RiftTitan.colour((String) c[7]));
    }

    /** Named elite frame: skull + name, then a red HP bar with % (and DR's HP number / spawn count right). Left edge at x. */
    private static int eliteFrame(
            Painter g,
            int x,
            int top,
            String clean,
            float progress,
            String right,
            List<DrHudText.Effect> efx,
            float over,
            int overHp,
            String rarityColour) {
        ScaledText.icon(g, ICONS[ELITE], x, top - 1, 0.5F);
        String name = (rarityColour != null ? rarityColour : "\u00a76") + "\u00a7l" + clean;
        int nameW = (int) Math.ceil(g.width(Component.literal(name)) * 0.65F);
        int w = Math.max(UnitFrame.FRAME_W, nameW + 12);
        HudDraw.label(g, name, x + 10, top, 0.65F, false);
        // DR's debuff icons on the enemy (e.g. trial omen), after the name.
        int ex = x + 12 + nameW;
        for (DrHudText.Effect e : efx) ex += StatusHud.drawEffect(g, e, ex, top - 3) + 1;
        int pct = Math.round(Math.max(0, Math.min(1, progress)) * 100);
        // "693 HP" → "693 HP +70": the bar's overhealth share of the HP number DR prints (its max isn't printed).
        int hp = 0;
        Matcher hm = HP_NUMBER.matcher(right);
        if (hm.matches() && progress > 0)
            hp = Math.round(Integer.parseInt(hm.group(1).replace(",", "")) / progress);
        if (overHp > 0 && hp > 0) over = overHp / (float) hp; // DR printed it: exact
        String overStr = overHp > 0 ? String.format(" \u00a76+%,d", overHp) : UnitFrame.overText(over, hp);
        HudDraw.bar(
                g,
                x,
                top + 7,
                w,
                11,
                progress,
                HudDraw.alpha(CoreTokens.RED_DARK),
                HudDraw.alpha(CoreTokens.RED),
                pct + "%",
                right + overStr);
        UnitFrame.overhealth(g, x, top + 7, w, 11, progress, over);
        return w;
    }

    /** A quest card's width: as wide as its text, up to {@link #MAX_CARD_W}. */
    private static int cardWidth(String clean) {
        float sc = 0.75F;
        return Math.min(
                MAX_CARD_W, 24 + (int) Math.ceil(Minecraft.getInstance().font.width(clean) * sc) + 6);
    }

    /** Horizontal quest card centred on cx, 20 px tall, as wide as its text: book icon, text, progress strip. */
    private static void questCard(
            Painter g, int cx, int y, String clean, float progress, BossEvent.BossBarColor colour) {
        float sc = 0.75F;
        Font font = Minecraft.getInstance().font;
        int textW = (int) Math.ceil(font.width(clean) * sc);
        int w = cardWidth(clean);
        int x = cx - w / 2, right = x + w;
        g.fill(x, y, right - x, 20, HudTokens.PANEL);
        g.fill(x, y, 2, 20, CoreTokens.YELLOW);
        ScaledText.icon(g, ICONS[QUEST], x + 4, y + 2, 1F);
        String t = textW > w - 30 ? font.plainSubstrByWidth(clean, (int) ((w - 34) / sc)) + "\u2026" : clean;
        g.pushPose();
        g.translate(x + 24, y + 3);
        g.scale(sc, sc);
        g.text(Component.literal("\u00a7e\u00a7lQUEST"), 0, 0, CoreTokens.WHITE, true);
        g.text(Component.literal(t), 0, 11, CoreTokens.WHITE, true);
        g.popPose();
        int stripW = Math.round((w - 4) * Math.max(0, Math.min(1, progress)));
        g.fill(x + 2, y + 18, right - x - 2, 2, HudTokens.TRACK);
        g.fill(x + 2, y + 18, stripW, 2, HudDraw.alpha(barColour(colour)));
    }

    /** The strip colour of DR's boss-bar colour {@code c}: a named palette entry per colour. */
    static ColourToken barColour(BossEvent.BossBarColor c) {
        return DataPalettes.effect(
                Id.of("hud", "boss_bar", c == null ? "default" : c.name().toLowerCase(Locale.ROOT)),
                CoreTokens.BLACK.argb() | rgb(c));
    }

    static int rgb(BossEvent.BossBarColor c) {
        if (c == null) return 0xFFFFFF;
        switch (c) {
            case PINK:
                return 0xEC4899;
            case BLUE:
                return 0x3B82F6;
            case RED:
                return 0xEF4444;
            case GREEN:
                return 0x22C55E;
            case YELLOW:
                return 0xEAB308;
            case PURPLE:
                return 0xA855F7;
            default:
                return 0xE5E7EB;
        }
    }

    private BossBarsHud() {}
}
