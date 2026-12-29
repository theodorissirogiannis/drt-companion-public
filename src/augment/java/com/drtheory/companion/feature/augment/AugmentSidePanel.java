package com.drtheory.companion.feature.augment;

import com.drtheory.companion.api.v0.ui.UiAnchor;
import com.drtheory.companion.api.v0.ui.UiContribution;
import com.drtheory.companion.api.v0.ui.UiInput;
import com.drtheory.companion.api.v0.ui.UiNode;
import com.drtheory.companion.api.v0.ui.UiSurface;
import com.drtheory.companion.api.v0.ui.VanillaPart;
import com.drtheory.companion.core.config.CompanionConfig;
import com.drtheory.companion.core.domain.StatNames;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.feature.augment.model.AugmentBonus;
import com.drtheory.companion.feature.augment.model.AugmentOddsRows;
import com.drtheory.companion.feature.augment.model.AugmentPanelLayout;
import com.drtheory.companion.feature.augment.model.AugmentPanelLayout.Plan;
import com.drtheory.companion.feature.augment.model.AugmentRarity;
import com.drtheory.companion.feature.augment.model.AugmentRules;
import com.drtheory.companion.feature.augment.model.AugmentRun;
import com.drtheory.companion.platform.dialog.DialogState;
import com.drtheory.companion.platform.item.DrItem;
import com.drtheory.companion.platform.item.DrTags;
import com.drtheory.companion.ui.CoreTokens;
import com.drtheory.companion.ui.IntField;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BooleanSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * The Augment panel as one {@link UiSurface#SCREEN_SIDE} contribution of the shared design (under a dialog's action buttons, else docked right), the odds a section after the stat
 * rows. The model is nodes only: the item and the run's status as {@code Line}s, the
 * gem limit and the rule-set tabs as {@code Button}s, the reroll cost as a {@code Field} (digits only), one row of rarity
 * radios per bonus stat as {@code Button}s, the actions and the log. Clicks reach {@link #input}; no canvas is used.
 */
final class AugmentSidePanel {

    static final Id PANEL = Id.of("augment", "panel");
    private static final int LOG_LINES = 6,
            GLFW_KEY_LEFT_SHIFT = InputConstants.KEY_LSHIFT,
            GLFW_KEY_RIGHT_SHIFT = InputConstants.KEY_RSHIFT;

    /** The margin the host keeps under a dialog's body ({@code ui.hudMargin}'s default). */
    private static final int HUD_MARGIN = 4;

    /** A button's height (the stat name's canvas is as tall, so the row's cells line up). */
    private static final int BTN_H = 14;

    private AugmentSidePanel() {}

    /** The panel: one box; compact, the odds sit in its right half, else they are the last section of the scrolled column. */
    static List<UiContribution> contributions() {
        return List.of(UiContribution.of(
                        PANEL,
                        UiSurface.SCREEN_SIDE,
                        UiAnchor.to(VanillaPart.DIALOG_BODY, UiAnchor.Edge.TOP, UiAnchor.Edge.TOP, 0, 0),
                        0,
                        () -> panel(Minecraft.getInstance().gui.screen()))
                .onScreens(AugmentModule::isSmith)
                .withInput(input(() -> AugmentModule.enabled())));
    }

    /** The reroll cost as the text a {@code Field} edits: digits only, capped, locked while a run goes. */
    static UiNode.FieldState costState(ItemStack st) {
        return new UiNode.FieldState() {
            @Override
            public String text() {
                return String.valueOf(AugmentModule.rollCost(st));
            }

            @Override
            public void set(String text) {
                if (!AugmentModule.RUN.running())
                    AugmentModule.setRollCost(IntField.parse(IntField.digits(text), AugmentModule.MAX_ROLL_COST));
            }
        };
    }

    /** Another item came into the smith: its own rule sets come in (the old item's are kept) and an idle run's log goes. */
    private static void sync(ItemStack st) {
        if (AugmentHelperState.onItem(AugmentModule.RULES, st.isEmpty() ? "" : AugmentModule.dupe(st)))
            AugmentModule.RUN.clearLogIfIdle();
    }

    /** What the panel shows of the item in the smith ({@code name} null: none). */
    record Shown(
            @Nullable String name,
            String tier,
            List<String> stats,
            Map<String, Integer> aug,
            boolean myth,
            UiNode.FieldState cost,
            Map<String, Integer> minimumRarities) {
        Shown(
                @Nullable String name,
                String tier,
                List<String> stats,
                Map<String, Integer> aug,
                boolean myth,
                UiNode.FieldState cost) {
            this(name, tier, stats, aug, myth, cost, Map.of());
        }
    }

    static UiNode panel(Screen s) {
        if (s == null || !AugmentModule.enabled() || !AugmentModule.isSmith(s)) return null;
        ItemStack st = AugmentModule.item(s);
        sync(st);
        boolean myth = AugmentModule.mythic(st);
        String rar = DrItem.rarity(st);
        String tier = "§7T" + DrItem.num(st, DrTags.TIER, 0) + " · "
                + (myth
                        ? "§6Mythic"
                        : rar != null ? rar.charAt(0) + rar.substring(1).toLowerCase(Locale.ROOT) : "?");
        List<String> bonus = st.isEmpty() ? List.of() : AugmentModule.bonusStats(st);
        var lore = st.get(DataComponents.LORE);
        Map<String, Integer> minimumRarities = myth || lore == null
                ? Map.of()
                : AugmentBonus.minimumRarities(
                        bonus, lore.lines().stream().map(Component::getString).toList());
        Plan plan = plan(s, bonus.size());
        List<String[]> oddsRows = plan.compact()
                ? AugmentOddsRows.fit(oddsOf(s), AugmentPanelLayout.oddsRows(bonus.size(), plan.logLines()))
                : List.of();
        UiNode.Panel base = (UiNode.Panel) panel(
                AugmentModule.RULES,
                AugmentModule.RUN,
                new Shown(
                        st.isEmpty() ? null : st.getHoverName().getString(),
                        tier,
                        bonus,
                        AugmentModule.augments(st),
                        myth,
                        costState(st),
                        minimumRarities),
                plan,
                oddsRows);
        if (plan.compact()) return base;
        UiNode odds = odds(s);
        List<UiNode> all = new ArrayList<>(base.children());
        if (odds instanceof UiNode.Panel op) {
            all.add(UiNode.Title.of("§lODDS"));
            all.addAll(op.children());
        }
        return new UiNode.Panel(base.title(), all);
    }

    /** The longest stat name a compact row shows; a longer one ends in a dot (the column would grow past the dialog). */
    static final int NAME_MAX = 13;

    /** {@code label} cut to {@link #NAME_MAX} characters. */
    static String shortName(String label) {
        return label.length() <= NAME_MAX ? label : label.substring(0, NAME_MAX - 1) + ".";
    }

    /** The height of the free area under the dialog's buttons (0 when there is none). */
    private static int roomOf(Screen s) {
        int[] a = DialogState.actionsBelow(s);
        if (a == null) return 0;
        int top = a[1] + 4;
        return (a[3] >= 0 ? a[3] - 4 : s.height - HUD_MARGIN) - top;
    }

    /** The layout for the screen: compact when the free area under the dialog's buttons is big enough, else the scrolled column. */
    private static Plan plan(Screen s, int statCount) {
        int[] a = DialogState.actionsBelow(s);
        if (a == null) return AugmentPanelLayout.CLASSIC;
        return AugmentPanelLayout.plan(statCount, a[2] - a[0], roomOf(s));
    }

    /** The panel as a scrolled column ({@link AugmentPanelLayout#CLASSIC}). */
    static UiNode panel(AugmentRules rules, AugmentRun run, Shown item) {
        return panel(rules, run, item, AugmentPanelLayout.CLASSIC);
    }

    /** The panel for {@code item} in {@code plan}'s layout: every state of the run and the rule sets is read from {@code rules} and {@code run}. */
    static UiNode panel(AugmentRules rules, AugmentRun run, Shown item, Plan plan) {
        return panel(rules, run, item, plan, List.of());
    }

    /** As {@link #panel(AugmentRules, AugmentRun, Shown, Plan)}; a compact panel shows {@code oddsRows} in its right half. */
    static UiNode panel(AugmentRules rules, AugmentRun run, Shown item, Plan plan, List<String[]> oddsRows) {
        if (plan.compact()) return compact(rules, run, item, plan, oddsRows);
        List<String> stats = item.stats();
        Map<String, Integer> aug = item.aug();
        boolean myth = item.myth();
        boolean running = run.running();
        List<UiNode> c = new ArrayList<>();
        c.add(UiNode.Line.of(
                "§7status", running ? "§aRUNNING" : run.stopReason().isEmpty() ? "§7idle" : "§c" + run.stopReason()));
        if (item.name() == null) c.add(UiNode.Line.of("§7Put a weapon / armour piece in the smith", ""));
        else c.add(UiNode.Line.of("§f" + item.name(), item.tier()));
        boolean nc = AugmentModule.noCap();
        c.add(UiNode.Line.of(
                "§7Gem limit",
                nc
                        ? "§8" + "no cap"
                        : String.format(Locale.ROOT, "%,d", CompanionConfig.getInt("augment", "gemLimit", 5000))));
        c.add(new UiNode.Grid(
                3,
                List.of(
                        new UiNode.Button("lim-", Component.literal("-")),
                        new UiNode.Button("lim+", Component.literal("+")),
                        new UiNode.Button("nocap", Component.literal(nc ? "§aNo cap" : "No cap")))));
        c.add(UiNode.Line.of("§7Reroll cost (gems)", ""));
        c.add(new UiNode.Field("cost", item.cost()));
        c.add(UiNode.Line.of("§7Spent", "§a" + String.format(Locale.ROOT, "%,d", run.spent()) + "g"));
        int metNow = item.name() == null ? -1 : rules.metSet(aug);
        List<UiNode> tabs = new ArrayList<>();
        for (int i = 0; i < AugmentRules.SETS; i++) {
            String mark = i == metNow ? "§a" : i == rules.active() ? "§b" : "§7";
            tabs.add(new UiNode.Button(
                    "set:" + i,
                    Component.literal(
                            mark + "Set " + (i + 1) + (rules.targets(i).isEmpty() ? "" : "*"))));
        }
        c.add(new UiNode.Grid(AugmentRules.SETS, tabs));
        if (stats.isEmpty()) c.add(UiNode.Line.of("§8no bonus stats", ""));
        int from = AugmentPanelLayout.radioFrom(myth), to = AugmentPanelLayout.radioTo(myth);
        for (String k : stats) {
            int now = AugmentRarity.clamp(aug.getOrDefault(k, 0));
            int tgt = rules.targets().getOrDefault(k, 0);
            boolean met = tgt > 0 && now >= tgt;
            c.add(UiNode.Line.of(
                    (met ? "§a" : "§f") + StatNames.label(k),
                    AugmentRarity.code(now) + (now > 0 ? AugmentRarity.name(now) : "—")));
            List<UiNode> radios = new ArrayList<>();
            for (int r = from; r <= to; r++)
                radios.add(rarityButton(k, r, tgt, item.minimumRarities().getOrDefault(k, 0)));
            radios.add(
                    new UiNode.Button("m:" + k, Component.literal(rules.must().contains(k) ? "§c■" : "§7□")));
            c.add(new UiNode.Grid(radios.size(), radios));
        }
        c.add(UiNode.Line.of("§8radio = least rarity; ■ = mandatory", ""));
        c.add(resetButton(running));
        c.add(new UiNode.Grid(
                2,
                List.of(
                        new UiNode.Button("run", Component.literal(running ? "§cStop" : "§aStart")),
                        new UiNode.Button("once", Component.literal("Augment ×1")))));
        List<String> log = new ArrayList<>(run.log());
        for (String l : log.subList(Math.max(0, log.size() - LOG_LINES), log.size())) c.add(UiNode.Line.of(l, ""));
        return new UiNode.Panel(Component.literal("§lAUGMENT"), c);
    }

    /** Reset: the first click arms it, the second within four seconds resets the page. */
    private static UiNode.Button resetButton(boolean running) {
        return button(
                "reset",
                running ? "§8Reset" : AugmentModule.resetArmed() ? "§cClick again to reset" : "Reset this page");
    }

    private static UiNode.Button button(String key, String label) {
        return new UiNode.Button(key, Component.literal(label));
    }

    /** The tooltip of a rule-set button: what the number is and what its colour says. */
    private static Component setTip(int set) {
        return Component.literal(
                "Set " + (set + 1) + ": click to edit its targets below. §aGreen§r: the item meets it. "
                        + "§bBlue§r: being edited. §8Grey§r: empty.");
    }

    /**
     * The compact panel, one box in two columns. Left: the gem limit and reroll cost, the rule sets (a "Sets" label and the buttons
     * 1..5, each with a tooltip, then Start and Augment x1 on the same row), every stat on its own row (its name in a fixed-width column, then the
     * tier radios and the mandatory box, so every row lines up), and the last lines of the log. Right: the status, the item's tier,
     * the gems spent and the odds ({@code oddsRows}). The same controls and keys as the column.
     */
    private static UiNode compact(AugmentRules rules, AugmentRun run, Shown item, Plan plan, List<String[]> oddsRows) {
        List<String> stats = item.stats();
        Map<String, Integer> aug = item.aug();
        boolean running = run.running();
        boolean nc = AugmentModule.noCap();
        List<UiNode> left = new ArrayList<>();
        List<UiNode> limit = new ArrayList<>();
        limit.add(UiNode.Line.of(
                "§7Limit",
                nc
                        ? "§8no cap"
                        : String.format(Locale.ROOT, "%,d", CompanionConfig.getInt("augment", "gemLimit", 5000))));
        limit.add(button("lim-", "-"));
        limit.add(button("lim+", "+"));
        limit.add(button("nocap", nc ? "§aNo cap" : "No cap"));
        limit.add(new UiNode.Field("cost", item.cost()).withHint(Component.literal("Reroll")));
        limit.add(button("reset", running ? "§8Reset" : AugmentModule.resetArmed() ? "§cSure?" : "Reset")
                .withTooltip(Component.literal(
                        "Reset this page: the item's targets, the gem limit and No cap. Click twice to confirm.")));
        left.add(UiNode.Grid.packed(limit.size(), limit));
        int metNow = item.name() == null ? -1 : rules.metSet(aug);
        List<UiNode> sets = new ArrayList<>();
        sets.add(UiNode.Line.of("§7Sets", ""));
        for (int i = 0; i < AugmentRules.SETS; i++) {
            String mark = i == metNow
                    ? "§a"
                    : i == rules.active() ? "§b" : rules.targets(i).isEmpty() ? "§8" : "§f";
            sets.add(button("set:" + i, mark + (i + 1)).withTooltip(setTip(i)));
        }
        sets.add(button("run", running ? "§cStop" : "§aStart"));
        sets.add(button("once", "Augment ×1"));
        left.add(UiNode.Grid.packed(sets.size(), sets));
        if (stats.isEmpty()) left.add(UiNode.Line.of("§8no bonus stats", ""));
        for (String k : stats)
            left.add(statRow(rules, aug, item.myth(), k, item.minimumRarities().getOrDefault(k, 0)));
        List<String> log = new ArrayList<>(run.log());
        for (String l : log.subList(Math.max(0, log.size() - plan.logLines()), log.size()))
            left.add(UiNode.Line.of(l, ""));
        List<UiNode> right = new ArrayList<>();
        right.add(UiNode.Line.of(
                "§7status", running ? "§aRUNNING" : run.stopReason().isEmpty() ? "§7idle" : "§c" + run.stopReason()));
        right.add(
                item.name() == null
                        ? UiNode.Line.of("§7Put an item in the smith", "")
                        : UiNode.Line.of(item.tier(), ""));
        right.add(UiNode.Line.of("§7Spent", "§a" + String.format(Locale.ROOT, "%,d", run.spent()) + "g"));
        for (String[] row : oddsRows) right.add(UiNode.Line.of(row[0], row[1] == null ? "" : row[1]));
        return new UiNode.Panel(
                Component.literal("§lAUGMENT"),
                List.of(new UiNode.Split(
                        UiNode.Panel.bare(left), AugmentPanelLayout.leftWidth(), UiNode.Panel.bare(right))));
    }

    /** One stat as a row: its name (green once its target is met, else in the colour of its rarity), the tier radios, the mandatory box. */
    private static UiNode statRow(
            AugmentRules rules, Map<String, Integer> aug, boolean myth, String k, int minimumRarity) {
        int now = AugmentRarity.clamp(aug.getOrDefault(k, 0));
        int tgt = rules.targets().getOrDefault(k, 0);
        boolean met = tgt > 0 && now >= tgt;
        List<UiNode> cell = new ArrayList<>();
        Component name = Component.literal(
                (met ? "§a" : now > 0 ? AugmentRarity.code(now) : "§f") + shortName(StatNames.label(k)));
        cell.add(new UiNode.Canvas(
                "name:" + k,
                AugmentPanelLayout.NAME_W,
                BTN_H,
                (painter, w, h, tick) -> painter.text(name, 0, 2, CoreTokens.TEXT)));
        for (int r = AugmentPanelLayout.radioFrom(myth); r <= AugmentPanelLayout.radioTo(myth); r++)
            cell.add(rarityButton(k, r, tgt, minimumRarity));
        cell.add(button("m:" + k, rules.must().contains(k) ? "§c■" : "§7□"));
        return UiNode.Grid.packed(cell.size(), cell);
    }

    private static UiNode.Button rarityButton(String key, int rarity, int target, int minimum) {
        boolean efficient = rarity == minimum && minimum < 5;
        var button = button(
                "t:" + key + ":" + rarity,
                AugmentRarity.code(rarity) + (target == rarity ? "●" : efficient ? "★" : "○"));
        return efficient
                ? button.withTooltip(Component.literal(AugmentRarity.name(rarity)
                        + " is the lowest rarity with the maximum rounded bonus for " + StatNames.label(key) + "."))
                : button;
    }

    /** The rows of the odds box for the item in the smith (and the Augments tab's Odds page remembers the item). */
    private static List<String[]> oddsOf(Screen s) {
        ItemStack st = AugmentModule.item(s);
        boolean myth = !st.isEmpty() && AugmentModule.mythic(st);
        List<String> stats = st.isEmpty() ? List.of() : AugmentModule.bonusStats(st);
        if (!st.isEmpty()) AugmentModule.remember(st, List.copyOf(stats), myth); // for the Augments tab's Odds page
        return AugmentModule.oddsRows(stats, myth);
    }

    /** The odds of one augment roll and, for the item in the smith, each set's chance (rows from {@code AugmentOddsRows}). */
    static UiNode odds(Screen s) {
        if (s == null || !AugmentModule.enabled() || !AugmentModule.isSmith(s)) return null;
        List<UiNode> c = new ArrayList<>();
        for (String[] row : oddsOf(s)) c.add(UiNode.Line.of(row[0], row[1] == null ? "" : row[1]));
        return new UiNode.Panel(Component.literal("§lAUGMENT ODDS"), c);
    }

    private static boolean shift() {
        return InputConstants.isKeyDown(GLFW_KEY_LEFT_SHIFT) || InputConstants.isKeyDown(GLFW_KEY_RIGHT_SHIFT);
    }

    /** Button keys to the panel's actions; {@code enabled} guards a click that arrives after the module was switched off. */
    static UiInput input(BooleanSupplier enabled) {
        return new UiInput() {
            @Override
            public boolean click(String key, double x, double y, int button) {
                if (!enabled.getAsBoolean()) return false;
                return AugmentModule.press(key, Minecraft.getInstance().gui.screen(), shift());
            }
        };
    }
}
