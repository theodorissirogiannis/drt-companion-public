package com.drtheory.companion.feature.hud.objectives;

import com.drtheory.companion.api.v0.HudPhase;
import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.api.v0.ui.UiAnchor;
import com.drtheory.companion.api.v0.ui.UiContribution;
import com.drtheory.companion.api.v0.ui.UiNode;
import com.drtheory.companion.api.v0.ui.UiSurface;
import com.drtheory.companion.api.v0.ui.VanillaPart;
import com.drtheory.companion.core.domain.DrWorlds;
import com.drtheory.companion.core.domain.Tier;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.core.text.Strip;
import com.drtheory.companion.feature.hud.HudDraw;
import com.drtheory.companion.feature.hud.HudSettings;
import com.drtheory.companion.feature.hud.HudTokens;
import com.drtheory.companion.feature.hud.HudView;
import com.drtheory.companion.feature.hud.objectives.api.ObjectiveBars;
import com.drtheory.companion.platform.hudtext.parse.DrPanels;
import com.drtheory.companion.platform.item.DrItem;
import com.drtheory.companion.platform.item.DrTags;
import com.drtheory.companion.platform.session.PlayerState;
import com.drtheory.companion.platform.session.Session;
import com.drtheory.companion.platform.text.Legacy;
import com.drtheory.companion.ui.CoreTokens;
import com.drtheory.companion.ui.ScaledText;
import com.drtheory.companion.ui.Theme;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

/**
 * Parchments in the inventory as "mini quests": by default under the objectives bars ({@code miniQuestsUnderObjectives}, drawn by
 * {@code PanelsHud} as bars under the Headhunter bar), otherwise in the bottom-right (above the DRT chat section). Generic for every
 * CLUE_SCROLL (mob, mining, fishing, …): a translated one ("Treasure Scroll", dr:translated 1) shows its objective
 * line from the tooltip ("Objective: Activate 'gem find' while mining 6 times.") and a progress bar from dr:progress /
 * dr:goal; an untranslated "Tattered Parchment" shows who can translate it ("Maybe the miner can translate this?").
 * The same inventory pass remembers trinket buffs for the trinket HUD (PlayerState).
 */
public final class MiniQuests {

    static final class Quest {
        ItemStack icon;
        String title, objective;
        int tier, progress, goal;
        boolean translated;
    }

    private static final List<Quest> QUESTS = new ArrayList<>();
    private static int tick = 0;
    private static final int W = 170;

    /** On disconnect: the quests of the inventory that was left are forgotten (the next scan refills them). */
    public static void reset() {
        QUESTS.clear();
        tick = 0;
        PlayerState.forgetAccountCheck();
    }

    /** Client tick: rescan the inventory twice a second. */
    public static void tick(Minecraft mc) {
        Player p = mc.player;
        if (p == null || (++tick % 10) != 0) return;
        if (PlayerState.checkAccount(p.getUUID()))
            Session.chat("§eAnother account: trinkets cleared. " + PlayerState.REFRESH_HINT);
        PlayerState.syncTrinketBox(mc);
        QUESTS.clear();
        Inventory inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack st = inv.getItem(i);
            if (st.isEmpty()) continue;
            String type = DrItem.str(st, DrTags.TYPE);
            if ("TRINKET".equals(type))
                PlayerState.seenTrinket(Strip.strip(st.getHoverName().getString()), st, lore(st));
            if (!"CLUE_SCROLL".equals(type)) continue;
            Quest q = new Quest();
            q.icon = st.copyWithCount(1);
            q.title = Legacy.of(st.getHoverName());
            q.tier = DrItem.num(st, DrTags.TIER, 0);
            q.translated = DrItem.num(st, DrTags.TRANSLATED, 0) > 0;
            q.progress = DrItem.num(st, DrTags.PROGRESS, 0);
            q.goal = DrItem.num(st, DrTags.GOAL, 0);
            for (String l : lore(st)) {
                if (l.startsWith("Objective:"))
                    q.objective = l.substring("Objective:".length()).trim();
                else if (!q.translated && l.contains("translate")) q.objective = l.trim();
            }
            if (q.objective == null) q.objective = pretty(DrItem.str(st, DrTags.OBJECTIVE));
            QUESTS.add(q);
        }
    }

    private static List<String> lore(ItemStack st) {
        List<String> out = new ArrayList<>();
        ItemLore lore = st.get(DataComponents.LORE);
        if (lore != null) for (Component c : lore.lines()) out.add(c.getString().trim());
        return out;
    }

    private static String pretty(String s) {
        if (s == null) return "";
        StringBuilder b = new StringBuilder();
        for (String w : s.toLowerCase(Locale.ROOT).split("_"))
            if (!w.isEmpty())
                b.append(b.length() > 0 ? " " : "")
                        .append(Character.toUpperCase(w.charAt(0)))
                        .append(w.substring(1));
        return b.toString();
    }

    /** The element's layout key and contribution id. */
    static final Id ID = Id.of("hud", "quests");

    /** The cards as a contribution: the bottom-right corner, {@link #LIFT} above it, stacked upward. */
    public static UiContribution contribution() {
        return UiContribution.of(
                        ID,
                        UiSurface.OVERLAY,
                        UiAnchor.to(
                                VanillaPart.SCREEN, UiAnchor.Edge.BOTTOM_RIGHT, UiAnchor.Edge.BOTTOM_RIGHT, -4, -LIFT),
                        QUESTS_ORDER,
                        MiniQuests::model)
                .visibleWhen(HudSettings.MINI_QUESTS)
                .inPhase(HudPhase.PANELS);
    }

    /** Draw position among the panels: after the party and objectives, before the proc title. */
    static final int QUESTS_ORDER = 110;

    /** The room under the cards: 4 px of margin and the DRT chat section's idle height. */
    private static final int LIFT = 4 + 64;

    /** One card: its quest, the objective lines and its height. */
    record Card(Quest q, List<String> obj, int h) {}

    /** The cards' vertical gap. */
    static final int GAP = 3;

    /** Whether the cards hang under the objectives (the {@code miniQuestsUnderObjectives} setting) instead of the bottom-right corner. */
    public static boolean underObjectives() {
        return HudSettings.MINI_QUESTS.get() && HudSettings.MINI_QUESTS_UNDER_OBJECTIVES.get();
    }

    /** The parchments held, or the sample in Move HUD / Preview when none is. */
    private static List<Quest> quests() {
        List<Quest> list = QUESTS;
        if (list.isEmpty() && (HudView.editing() || HudView.preview("quests"))) {
            Quest q = new Quest();
            q.icon = new ItemStack(Items.FILLED_MAP);
            q.title = "Treasure Scroll";
            q.tier = 5;
            q.translated = true;
            q.progress = 1;
            q.goal = 6;
            q.objective = "Activate 'gem find' while mining 6 times.";
            list = List.of(q);
        }
        return list;
    }

    /**
     * The parchments as ONE objective window for the objectives' column, drawn by {@code PanelsHud} like the Headhunter bar: the title is
     * "Treasure Scrolls" ("Treasure Scroll" for one), each parchment is a row. A translated one is a "frac" row (label = its objective,
     * dr:progress / dr:goal, fill bar); an untranslated one is a text row with its hint and no fill. At most {@code maxRows} rows; null
     * when there is no parchment or no room for a row.
     */
    public static ObjectiveBars.Bar window(int maxRows) {
        List<Quest> list = quests();
        int n = Math.min(list.size(), maxRows);
        if (n <= 0) return null;
        DrPanels.Objective o = new DrPanels.Objective();
        o.kind = DrPanels.Kind.PARCHMENT;
        o.title = list.size() == 1 ? "Treasure Scroll" : "Treasure Scrolls";
        for (Quest q : list.subList(0, n)) o.rows.add(row(q));
        return new ObjectiveBars.Bar(DrPanels.Kind.PARCHMENT, o);
    }

    /** The row heights of every parchment (the window's trimming), in order. */
    public static int[] rowHeights() {
        return quests().stream()
                .mapToInt(q -> row(q)[0].equals("frac") ? 12 : 8)
                .toArray();
    }

    static Object[] row(Quest q) {
        String text = q.objective == null || q.objective.isEmpty() ? q.title : q.objective;
        if (q.translated && q.goal > 0)
            return new Object[] {"frac", text, (long) Math.max(0, q.progress), (long) q.goal};
        return new Object[] {"text", text};
    }

    /** Whether the player is in a dungeon or a conquest, where the cards are hidden. */
    public static boolean hiddenHere(Minecraft mc) {
        return mc.level != null && hiddenIn(mc.level.dimension().identifier().toString());
    }

    /** Whether the parchments are hidden in a dimension (a dungeon instance or a conquest). */
    static boolean hiddenIn(String dimension) {
        return ObjectiveBars.isDungeonDimension(dimension) || DrWorlds.isConquestDimension(dimension);
    }

    /** The cards to show, in width {@code w} (the bottom-right style), empty for none. */
    static List<Card> cards(Minecraft mc, int w) {
        List<Quest> list = quests();
        List<Card> cards = new ArrayList<>();
        for (Quest q : list) {
            List<String> obj = ScaledText.wrap(mc.font, "§7" + q.objective, (int) ((w - 26) / 0.6F));
            if (obj.size() > 2) obj = obj.subList(0, 2);
            cards.add(new Card(q, obj, 12 + obj.size() * 6 + (q.translated && q.goal > 0 ? 9 : 2)));
        }
        return cards;
    }

    private static UiNode model() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || underObjectives() || hiddenHere(mc)) return null;
        List<Card> cards = cards(mc, W);
        if (cards.isEmpty()) return null;
        int total = 0;
        for (Card c : cards) total += c.h() + GAP;
        int height = total;
        return new UiNode.Canvas("quests", W, height, (g, w, ch, pt) -> draw(g, cards, height));
    }

    /** The cards from the canvas's bottom up: the first is the lowest. */
    private static void draw(Painter g, List<Card> cards, int bottom) {
        int y = bottom;
        for (Card c : cards) {
            y -= c.h() + GAP;
            card(g, c, y);
        }
    }

    private static void card(Painter g, Card c, int y) {
        int x = 0, w = W;
        Quest q = c.q();
        List<String> obj = c.obj();
        int h = c.h();
        g.fill(x, y, w, h, HudTokens.PANEL);
        g.fill(x, y, 2, h, q.translated ? CoreTokens.GREEN : CoreTokens.SLATE);
        ScaledText.icon(g, q.icon, x + 4, y + 2, 0.75F);
        String title = q.title + (q.tier > 0 ? " §" + Theme.tierCode(Tier.of(q.tier)) + "T" + q.tier : "");
        HudDraw.label(g, title, x + 20, y + 3, 0.7F, false);
        for (int i = 0; i < obj.size(); i++) HudDraw.label(g, obj.get(i), x + 20, y + 11 + i * 6, 0.6F, false);
        if (q.translated && q.goal > 0) {
            int by = y + h - 8, bx = x + 20, bw = w - 26;
            HudDraw.bar(
                    g,
                    bx,
                    by,
                    bw,
                    6,
                    Math.min(1F, q.progress / (float) q.goal),
                    HudDraw.alpha(HudTokens.QUEST_BAR_DARK),
                    HudDraw.alpha(CoreTokens.GREEN),
                    q.progress + " / " + q.goal,
                    q.progress >= q.goal ? "§aDone" : "");
        }
    }

    private MiniQuests() {}
}
