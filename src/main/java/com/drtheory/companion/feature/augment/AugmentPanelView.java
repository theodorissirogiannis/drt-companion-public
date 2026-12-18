package com.drtheory.companion.feature.augment;

import static com.drtheory.companion.ui.PanelDraw.radio;
import static com.drtheory.companion.ui.PanelDraw.small;

import com.drtheory.companion.core.config.CompanionConfig;
import com.drtheory.companion.feature.augment.model.AugmentPanelLayout;
import com.drtheory.companion.feature.augment.model.AugmentRarity;
import com.drtheory.companion.feature.augment.model.AugmentRules;
import com.drtheory.companion.feature.augment.model.AugmentRun;
import com.drtheory.companion.feature.hud.StatPanel;
import com.drtheory.companion.feature.smith.DialogState;
import com.drtheory.companion.platform.item.DrItem;
import com.drtheory.companion.platform.item.DrTags;
import com.drtheory.companion.ui.IntField;
import com.drtheory.companion.ui.OddsBox;
import com.drtheory.companion.ui.PanelDraw;
import com.drtheory.companion.ui.PanelHits;
import com.drtheory.companion.ui.PanelLayout;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.item.ItemStack;

/**
 * Draws the Augment panel (the item, the gem limit and reroll cost, the rule-set tabs, one row of rarity radios per bonus
 * stat, the actions and the log) and the odds box opposite it. What the panel holds is {@link AugmentRules} and {@link
 * AugmentRun}; the sizes are {@link AugmentPanelLayout}.
 */
final class AugmentPanelView {

    private static final int W = PanelDraw.W, PAD = PanelDraw.PAD, ROW = PanelDraw.ROW;
    private static int px, py, ph;
    /** Height measured on the last frame: the background is drawn with it, so nothing hangs below the panel. */
    private static int measured = 0;
    /** Clickable areas from the last frame. */
    private static final PanelHits HITS = new PanelHits();

    private static final PanelDraw.Hits HITSINK = HITS;
    private static String targetItem = "";
    private static IntField costField;

    private AugmentPanelView() {}

    private static void hit(int x, int y, int w, int h, String key) {
        HITS.add(x, y, w, h, key);
    }

    /** Whether the pointer is in the panel drawn last frame. */
    static boolean inPanel(double mx, double my) {
        return AugmentPanelLayout.inPanel(mx, my, px, py, ph);
    }

    /** The key of the hit under the pointer, or null. */
    static String keyAt(double mx, double my) {
        return HITS.keyAt(mx, my);
    }

    /** The reroll cost input (shared look and key isolation with the Orbing panel). */
    static IntField costField() {
        if (costField == null)
            costField = new IntField(Minecraft.getInstance().font, AugmentModule.MAX_ROLL_COST, v -> {
                if (!AugmentModule.RUN.running()) AugmentModule.setRollCost(v);
            });
        return costField;
    }

    static void render(Screen s, GuiGraphicsExtractor g, int mx, int my) {
        AugmentRules rules = AugmentModule.RULES;
        AugmentRun run = AugmentModule.RUN;
        Font font = Minecraft.getInstance().font;
        HITS.clear();
        ItemStack st = AugmentModule.item(s);
        if (!AugmentModule.dupe(st).equals(targetItem)) {
            rules.clear();
            targetItem = AugmentModule.dupe(st);
            run.clearLogIfIdle();
        }
        List<String> stats = st.isEmpty() ? List.of() : AugmentModule.bonusStats(st);
        Map<String, Integer> aug = AugmentModule.augments(st);
        boolean myth = AugmentModule.mythic(st);
        // Right of the 176-wide chest screen, or of the dialog's body (left of it when there's no room).
        int[] b = s instanceof AbstractContainerScreen<?> ? null : DialogState.bounds(s);
        int left = b == null ? (s.width - 176) / 2 : b[0], right = b == null ? left + 176 : b[1];
        ph = AugmentPanelLayout.height(measured, stats.size(), run.log().size());
        PanelLayout.Rect side = PanelLayout.sideRect(s.width, s.height, left, right, ph);
        px = side.x();
        py = side.y();
        int x = px, y = py;
        PanelDraw.header(
                g,
                font,
                x,
                y,
                ph,
                "AUGMENT",
                run.running() ? "§aRUNNING" : run.stopReason().isEmpty() ? "§7idle" : "§c" + run.stopReason(),
                0);
        y += 17;
        // Item.
        if (st.isEmpty()) {
            small(g, font, "§7Put a weapon / armour piece in the smith", x + PAD + 2, y, 0.75F);
            y += 12;
        } else {
            int tier = DrItem.num(st, DrTags.TIER, 0);
            String rar = DrItem.rarity(st);
            // Whole name: wrapped onto a second line when long (it was clipped).
            List<String> nm = StatPanel.wrap(font, "§f" + st.getHoverName().getString(), (int) ((W - 14) / 0.75F));
            for (int i = 0; i < Math.min(2, nm.size()); i++) small(g, font, nm.get(i), x + PAD + 2, y + i * 9, 0.75F);
            if (nm.size() > 1) y += 9;
            small(
                    g,
                    font,
                    "§7T" + tier + " · "
                            + (myth
                                    ? "§6Mythic"
                                    : rar != null
                                            ? rar.charAt(0) + rar.substring(1).toLowerCase(Locale.ROOT)
                                            : "?")
                            + (myth ? " §8(mythic augments)" : ""),
                    x + PAD + 2,
                    y + 9,
                    0.7F);
            y += 20;
        }
        // Gems.
        boolean nc = AugmentModule.noCap();
        PanelDraw.stepper(
                g,
                font,
                x,
                y,
                mx,
                my,
                HITSINK,
                "Gem limit",
                String.format("%,d", CompanionConfig.getInt("augment", "gemLimit", 5000)),
                nc,
                "lim-",
                "lim+");
        // No cap: its own toggle (the limit is kept for when it is switched off again).
        PanelDraw.noCap(g, font, x, y, mx, my, HITSINK, nc);
        y += 13;
        // Reroll cost: what one augment costs, typed (digits only, empty = 0) — for the odds box and the limit check;
        // locked while a run goes.
        PanelDraw.intRow(
                g, font, x, y, mx, my, "Reroll cost", costField(), (int) AugmentModule.rollCost(st), !run.running());
        small(g, font, "§7gems", x + W - PAD - 118 + 70, y + 2, 0.75F);
        y += 13;
        small(g, font, "§7Spent §a" + String.format("%,d", run.spent()) + "g", x + PAD + 2, y, 0.75F);
        y += 12;
        // Rule sets: sub-tabs "Set 1" … "Set 5" (a dot when a set has targets; green when it is the one now met).
        g.fill(x + PAD, y, x + W - PAD, y + 1, 0x40FFFFFF);
        y += 3;
        int metNow = st.isEmpty() ? -1 : rules.metSet(aug);
        boolean[] has = new boolean[AugmentRules.SETS];
        for (int i = 0; i < AugmentRules.SETS; i++) has[i] = !rules.targets(i).isEmpty();
        PanelDraw.setTabs(g, font, x, y, mx, my, HITSINK, rules.active(), metNow, has);
        y += 14;
        small(g, font, "§7§lATTRIBUTE", x + PAD + 2, y, 0.75F);
        small(g, font, "§7§lNOW", x + 82, y, 0.75F);
        // (no rarity letters over the radios: their colours say it)
        y += 9;
        if (stats.isEmpty()) {
            small(g, font, "§8no bonus stats", x + PAD + 2, y + 1, 0.7F);
            y += ROW;
        }
        // One radio per rarity (minimum to roll): mythic items only have Mythic. Click a selected one to clear it.
        boolean running = run.running();
        int from = AugmentPanelLayout.radioFrom(myth), to = AugmentPanelLayout.radioTo(myth);
        int rw = AugmentPanelLayout.RADIO_W, mw = AugmentPanelLayout.MUST_W;
        for (String k : stats) {
            boolean hov = AugmentPanelLayout.overRow(mx, my, x, y);
            if (hov) g.fill(x + PAD, y, x + W - PAD, y + ROW, 0x20FFFFFF);
            int now = AugmentRarity.clamp(aug.getOrDefault(k, 0));
            int tgt = rules.targets().getOrDefault(k, 0);
            boolean met = tgt > 0 && now >= tgt;
            int rx = AugmentPanelLayout.radioX(x, myth);
            // Columns shrink to fit (rarity names ran under the radios).
            PanelDraw.fitLabel(
                    g, font, (met ? "§a" : "§f") + StatNames.label(k), x + PAD + 2, y + 2, 82 - PAD - 4, 0.7F);
            PanelDraw.fitLabel(
                    g,
                    font,
                    AugmentRarity.code(now) + (now > 0 ? AugmentRarity.name(now) : "—"),
                    x + 82,
                    y + 2,
                    rx - x - 84,
                    0.7F);
            for (int r = from; r <= to; r++) {
                int cx = rx + (r - from) * rw;
                radio(
                        g,
                        cx + 1,
                        y + 1,
                        running ? (AugmentRarity.colour(r) & 0x00FFFFFF) | 0x80000000 : AugmentRarity.colour(r),
                        tgt == r,
                        !running && AugmentPanelLayout.inRect(mx, my, cx, y, rw, ROW));
                hit(cx, y, rw, ROW, "t:" + k + ":" + r);
            }
            // Mandatory toggle: a plain box, filled red when this roll must happen.
            int tx = AugmentPanelLayout.mustX(rx, myth);
            boolean must = rules.must().contains(k);
            PanelDraw.mustBox(g, tx, y, must, !running && AugmentPanelLayout.inRect(mx, my, tx, y, mw, ROW));
            hit(tx, y, mw, ROW, "m:" + k);
            y += ROW;
        }
        // Actions.
        y = PanelDraw.ruleHints(g, font, x, y, null);
        y = PanelDraw.actionRow(g, font, x, y, mx, my, HITSINK, "Augment ×1", running);
        y = PanelDraw.log(g, font, x, y, run.log());
        ph = y - py + 4;
        measured = ph;
    }

    // ------------------------------------------------------------------ odds box

    /**
     * Info box on the other side of the smith from the panel: the odds of one augment roll (rarity per augment,
     * augments per roll — {@link AugmentOdds#DR}) and, for the item in the smith, each rule set's chance per roll and
     * ANY set's, with the rolls and gems to expect.
     */
    static void renderOdds(Screen s, GuiGraphicsExtractor g, int mx, int my) { // (mx, my: nothing clickable yet)
        Font font = Minecraft.getInstance().font;
        ItemStack st = AugmentModule.item(s);
        boolean myth = !st.isEmpty() && AugmentModule.mythic(st);
        List<String> stats = st.isEmpty() ? List.of() : AugmentModule.bonusStats(st);
        if (!st.isEmpty()) { // remembered for the Augments tab's Odds page
            AugmentModule.remember(st, List.copyOf(stats), myth);
        }
        // Opposite the panel: left of the chest screen when the panel is right of it, else right.
        int[] db = s instanceof AbstractContainerScreen<?> ? null : DialogState.bounds(s);
        int x = OddsBox.x(s.width, db == null ? (s.width - 176) / 2 : db[0], px);
        if (x < 0) return; // no room beside the smith
        OddsBox.draw(g, font, x, s.height, "AUGMENT ODDS", AugmentModule.oddsRows(stats, myth));
    }
}
