package com.drtheory.companion.feature.orbing;

import com.drtheory.companion.api.v0.ui.UiAnchor;
import com.drtheory.companion.api.v0.ui.UiContribution;
import com.drtheory.companion.api.v0.ui.UiInput;
import com.drtheory.companion.api.v0.ui.UiNode;
import com.drtheory.companion.api.v0.ui.UiSurface;
import com.drtheory.companion.api.v0.ui.VanillaPart;
import com.drtheory.companion.core.config.OrbSettings;
import com.drtheory.companion.core.domain.OrbType;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.core.io.Lang;
import com.drtheory.companion.core.text.TextFit;
import com.drtheory.companion.feature.orbing.model.OrbPanelLayout;
import com.drtheory.companion.platform.item.DrItem;
import com.drtheory.companion.platform.item.DrTags;
import com.drtheory.companion.ui.CoreTokens;
import com.drtheory.companion.ui.PanelLayout;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * The Orbing panel, its odds box and the outline of the marked slot as contributions of the shared design: the panel docks
 * right of the survival inventory ({@link UiSurface#SCREEN_SIDE}), the odds box left of it, the outline is a
 * {@link UiSurface#SLOT} contribution. The panel model is nodes only: the marked item and the run's status as {@code Line}s,
 * the marking, the orb type, the limit, the rule-set tabs, the target and mandatory cells and the actions as {@code Button}s.
 * Clicks reach {@link #input}; the module's own screen guards (slot clicks, keys while orbs are in play) stay in
 * {@link OrbingModule}.
 */
final class OrbSidePanel {

    static final Id PANEL = Id.of("orbing", "panel");
    static final Id MARKED = Id.of("orbing", "marked_slot");
    private static final int GLFW_KEY_LEFT_SHIFT = InputConstants.KEY_LSHIFT,
            GLFW_KEY_RIGHT_SHIFT = InputConstants.KEY_RSHIFT;

    private OrbSidePanel() {}

    /** One roll row of the marked item: {@code tgt} 0 = no target, {@code needed} the least value that target needs. */
    record Roll(
            String key, String label, String now, boolean locked, boolean met, int tgt, String needed, boolean must) {}

    /** What the panel shows: plain values, so the model is built without the game. */
    /** A view with the odds rows shown beside it. */
    record Shown(View view, List<String[]> odds) {}

    record View(
            boolean collapsed,
            boolean running,
            String status,
            String itemLine,
            String itemRight,
            boolean markMode,
            boolean marked,
            OrbType type,
            int orbs,
            String limit,
            boolean noCap,
            int used,
            int activeSet,
            int metNow,
            boolean[] hasTargets,
            int minPct,
            String emptyNote,
            List<Roll> rolls,
            List<String> log,
            int affixes) {

        /** The affix toggle is hidden: no Use affixes button. */
        static final int NO_AFFIXES = -1;

        View(
                boolean collapsed,
                boolean running,
                String status,
                String itemLine,
                String itemRight,
                boolean markMode,
                boolean marked,
                OrbType type,
                int orbs,
                String limit,
                boolean noCap,
                int used,
                int activeSet,
                int metNow,
                boolean[] hasTargets,
                int minPct,
                String emptyNote,
                List<Roll> rolls,
                List<String> log) {
            this(
                    collapsed,
                    running,
                    status,
                    itemLine,
                    itemRight,
                    markMode,
                    marked,
                    type,
                    orbs,
                    limit,
                    noCap,
                    used,
                    activeSet,
                    metNow,
                    hasTargets,
                    minPct,
                    emptyNote,
                    rolls,
                    log,
                    NO_AFFIXES);
        }

        /** This view with the item's lines (name, rolls, set state) taken from {@code last}; the run's live fields stay. */
        View withItem(View last) {
            return new View(
                    collapsed,
                    running,
                    status,
                    last.itemLine,
                    last.itemRight,
                    markMode,
                    marked,
                    type,
                    orbs,
                    limit,
                    noCap,
                    used,
                    activeSet,
                    last.metNow,
                    hasTargets,
                    minPct,
                    last.emptyNote,
                    last.rolls,
                    log,
                    affixes);
        }
    }

    static List<UiContribution> contributions() {
        return List.of(
                UiContribution.of(
                                PANEL,
                                UiSurface.SCREEN_SIDE,
                                UiAnchor.at(UiAnchor.Edge.TOP_RIGHT),
                                0,
                                () -> panel(Minecraft.getInstance().gui.screen()))
                        .onScreens(s -> s instanceof InventoryScreen)
                        .withInput(input()),
                UiContribution.slot(
                        MARKED,
                        10,
                        UiAnchor.to(VanillaPart.SCREEN, UiAnchor.Edge.TOP_LEFT, UiAnchor.Edge.TOP_LEFT, -1, -1),
                        slot -> new UiNode.Canvas("slot", 18, 18, (p, w, h, pt) -> {
                            if (OrbingModule.isMarkedSlot(slot.index())) outline(p);
                        })));
    }

    /** The accent frame around the 16 x 16 slot, drawn in an 18 x 18 canvas. */
    private static void outline(com.drtheory.companion.api.v0.ui.Painter p) {
        p.fill(0, 0, 18, 1, CoreTokens.ACCENT);
        p.fill(0, 17, 18, 1, CoreTokens.ACCENT);
        p.fill(0, 1, 1, 16, CoreTokens.ACCENT);
        p.fill(17, 1, 1, 16, CoreTokens.ACCENT);
    }

    /** Whether the panel (or its tab) shows on {@code s}: on, not in a shop, and no other panel of the group is open. */
    static boolean visible(Screen s) {
        PanelLayout.Ctx c = PanelLayout.ctx(s);
        return OrbingModule.enabled()
                && OrbSettings.anyItemPart()
                && PanelLayout.PANELS.visible(OrbingModule.ID, c, c.tabsStay());
    }

    private static @Nullable UiNode panel(@Nullable Screen s) {
        if (s == null || !visible(s)) return null;
        InventoryMenu m = OrbInventory.menu();
        if (m == null) return null;
        if (PlannerSession.active() && !OrbSettings.collapsed()) return PlannerPanel.panel(plannerView(m));
        Shown shown = RunKeep.keep(view(m), oddsRows(m));
        return panel(shown.view(), shown.odds());
    }

    /** What the Planner tab shows for the survival inventory {@code m}; starts the planning in the background. */
    static PlannerPanel.View plannerView(InventoryMenu m) {
        View base = RunKeep.keep(view(m), List.of()).view();
        int slot = OrbingModule.findMarked(m);
        PlanItemReader.Gear g = RunKeep.keepGear(
                base.running(),
                slot > 0 ? PlannerSession.gearCached(m.getSlot(slot).getItem()) : null);
        PlannerSession.sync(g);
        PlannerSession.Plan plan = null;
        int[] held = new int[0];
        double affix = Double.NaN;
        String heldText = "";
        if (g != null) {
            held = PlanItemReader.held(m, g.tier());
            PlannerSession.ensure(PlannerSession.keyOf(g, held));
            plan = PlannerSession.wanted().isEmpty() ? null : PlannerSession.plan();
            affix = PlannerState.prices(
                            com.drtheory.companion.core.domain.orbing.BonusRules.get(), g.tier(), g.rarity())
                    .affix();
            heldText = "Held T" + g.tier() + ": " + held[0] + " Alt · " + held[1] + " Aug · " + held[2] + " Null · "
                    + held[4] + " GNull";
        }
        String goal = g == null
                ? ""
                : PlannerSession.wanted().size() + " of "
                        + com.drtheory.companion.core.domain.orbing.BonusRules.get()
                                .cap(g.rarity());
        double price = g == null ? Double.NaN : PlannerSession.imprintPrice(g);
        return new PlannerPanel.View(
                base.running(),
                PlannerSession.armed(),
                OrbPanelLayout.status(base.running(), OrbingModule.stopReason()),
                base.itemLine(),
                base.itemRight(),
                base.markMode(),
                base.marked(),
                g != null,
                goal,
                g == null ? List.of() : PlannerPanel.picks(g.kind(), PlannerSession.wanted()),
                PlannerSession.message(),
                PlannerSession.imprintOn(),
                PlannerSession.priceText(),
                Double.isNaN(price),
                PlannerSession.mode(),
                plan,
                PlannerSession.planning(),
                affix,
                heldText,
                PlannerSession.nextText(plan, held),
                List.copyOf(OrbingModule.log()),
                modeLines(g, PlannerSession.mode().text),
                g == null ? java.util.Map.of() : PlanItemReader.affixes(m, g.tier()));
    }

    /** The mode description wrapped to the panel's inner width (the room right of the inventory, which is the panel's stable width). */
    private static List<String> modeLines(PlanItemReader.Gear g, String text) {
        Minecraft mc = Minecraft.getInstance();
        net.minecraft.client.gui.Font font = mc.font;
        Screen s = mc.gui.screen();
        int w = s == null ? 160 : innerWidth(s.width);
        return TextFit.wrap(text, w, str -> font.width(Component.literal(str)));
    }

    /** The text width inside the panel docked right of the survival inventory on a screen {@code screenW} wide. */
    static int innerWidth(int screenW) {
        int right = (screenW + PanelLayout.SCREEN_W) / 2;
        return Math.max(80, PanelLayout.sideWidth(screenW, right) - 2 * com.drtheory.companion.ui.PanelDraw.PAD);
    }

    /** The tab row: Reforge, Divinity and the Planner ({@code current} is the highlighted orb type; null: the Planner). */
    static UiNode tabs(OrbType current) {
        List<UiNode> tabs = new ArrayList<>();
        for (OrbType t : OrbType.values())
            if (OrbSettings.partOn(OrbSettings.partOf(t)))
                tabs.add(new UiNode.Button(
                        "type:" + t.ordinal(), Component.literal((t == current ? "§f" : "§7") + t.label)));
        if (OrbSettings.partOn(OrbSettings.PART_PLANNER))
            tabs.add(new UiNode.Button("plan", Component.literal((current == null ? "§f" : "§7") + "Planner")));
        return new UiNode.Grid(Math.max(1, tabs.size()), tabs);
    }

    /** The odds rows of the marked item ({left, right}), empty while the panel is collapsed. */
    private static List<String[]> oddsRows(InventoryMenu m) {
        if (OrbSettings.collapsed()) return List.of();
        OrbType type = OrbingModule.type();
        return OrbingModule.ODDS.rows(
                OrbingModule.current(m),
                OrbingModule.rules(),
                OrbingModule.activeSet(),
                type,
                OrbSettings.minimum(type),
                OrbSettings.minimumPct(type),
                type == OrbType.DIVINITY && OrbSettings.divinityAffixes());
    }

    /** What the panel shows for the survival inventory {@code m}. */
    static View view(InventoryMenu m) {
        boolean running = OrbingModule.running();
        OrbType type = OrbingModule.type();
        int slotIdx = OrbingModule.findMarked(m);
        OrbRules rules = OrbingModule.rules();
        ItemStack st = slotIdx > 0 ? m.getSlot(slotIdx).getItem() : ItemStack.EMPTY;
        OrbItem item = st.isEmpty() ? new OrbItem(type, List.of()) : OrbInventory.parsed(st, type);
        String markedDupe = OrbingModule.markedDupe();
        String line;
        String right = "";
        if (OrbingModule.markMode()) line = "§eClick the item to orb";
        else if (markedDupe == null) line = "§7Press Mark, then click the item";
        else if (st.isEmpty()) line = "§c" + OrbingModule.markedName() + " §7is not in the inventory";
        else {
            String rar = DrItem.rarity(st);
            line = "§f" + st.getHoverName().getString();
            right = "§7T" + DrItem.num(st, DrTags.TIER, 0) + " · "
                    + (rar != null ? rar.charAt(0) + rar.substring(1).toLowerCase(Locale.ROOT) : "?");
        }
        List<OrbLine.Row> rows = item.rows();
        int min = OrbSettings.minimumPct(type);
        int activeSet = OrbingModule.activeSet();
        boolean[] has = new boolean[OrbRules.SETS];
        for (int i = 0; i < OrbRules.SETS; i++) has[i] = rules.hasTargets(i);
        List<Roll> rolls = new ArrayList<>();
        for (OrbLine.Row r : rows) {
            int tgt = r.locked() ? 0 : rules.target(activeSet, r.rowKey());
            String need = tgt == 0
                    ? ""
                    : r.spread().format(OrbOdds.needValue(r.spread(), tgt / 100.0, OrbSettings.minimum(type)));
            rolls.add(new Roll(
                    r.rowKey(),
                    r.label(),
                    OrbRun.pct1(r.now()),
                    r.locked(),
                    OrbRules.meets(r.now(), tgt),
                    tgt,
                    need,
                    !r.locked() && rules.isMust(activeSet, r.rowKey())));
        }
        return new View(
                OrbSettings.collapsed(),
                running,
                OrbPanelLayout.status(running, OrbingModule.stopReason()),
                line,
                right,
                OrbingModule.markMode(),
                markedDupe != null,
                type,
                OrbInventory.orbCount(m, type, false),
                OrbPanelLayout.limitText(OrbingModule.shownLimit()),
                OrbSettings.noCap(),
                OrbingModule.used(),
                activeSet,
                rows.isEmpty() ? -1 : rules.metSet(item.rolls(), OrbingModule.affixSkip()),
                has,
                min,
                "§8" + (markedDupe == null ? "no item marked" : "no " + type.label + " lines"),
                rolls,
                List.copyOf(OrbingModule.log()),
                type == OrbType.DIVINITY ? (OrbSettings.divinityAffixes() ? 1 : 0) : View.NO_AFFIXES);
    }

    static UiNode panel(View v) {
        return panel(v, List.of());
    }

    /** The panel with the odds {@code rows} ({left, right}; right null = a heading or text) as a section after the roll rows. */
    static UiNode panel(View v, List<String[]> odds) {
        if (v.collapsed())
            return new UiNode.Panel(
                    null,
                    List.of(new UiNode.Button(
                            "expand", Component.literal((v.running() ? "§a»" : "§f»") + " §fORBING"))));
        RunShape.begin(v.running());
        List<UiNode> c = new ArrayList<>();
        c.add(new UiNode.Button("collapse", Component.literal("§7« collapse")));
        c.add(UiNode.Line.of("§7status", v.status()));
        c.add(UiNode.Line.of(v.itemLine(), v.itemRight()));
        c.add(new UiNode.Grid(
                2,
                List.of(
                        new UiNode.Button("mark", Component.literal(v.markMode() ? "§eCancel" : "Mark item")),
                        new UiNode.Button("unmark", Component.literal(v.marked() ? "Unmark" : "§8Unmark")))));
        c.add(tabs(PlannerSession.active() ? null : v.type()));
        c.add(UiNode.Line.of("§7Orbs", "§f" + v.orbs()));
        c.add(UiNode.Line.of("§7Orb limit", v.limit()));
        c.add(new UiNode.Grid(
                3,
                List.of(
                        new UiNode.Button("lim-", Component.literal("-")),
                        new UiNode.Button("lim+", Component.literal("+")),
                        new UiNode.Button(
                                "nocap",
                                Component.literal(Lang.get(
                                        v.noCap()
                                                ? "drtcompanion.panelDraw.noCap"
                                                : "drtcompanion.panelDraw.noCap2"))))));
        if (v.affixes() != View.NO_AFFIXES)
            c.add(new UiNode.Button(
                    "affixes", Component.literal(v.affixes() == 1 ? "§aUse affixes: on" : "§7Use affixes: off")));
        c.add(UiNode.Line.of("§7Used", "§f" + v.used() + " §7orbs"));
        List<UiNode> sets = new ArrayList<>();
        for (int i = 0; i < v.hasTargets().length; i++)
            sets.add(new UiNode.Button(
                    "set:" + i,
                    Component.literal((i == v.metNow() ? "§a" : i == v.activeSet() ? "§f" : "§7")
                            + Lang.get("drtcompanion.panelDraw.set")
                            + (i + 1)
                            + (v.hasTargets()[i] ? " §b•" : ""))));
        c.add(new UiNode.Grid(sets.size(), sets));
        c.add(UiNode.Line.of(
                "§7§lROLL §8· §7§lNOW", "§7§lTARGET" + (v.minPct() > 0 ? " §8(min " + v.minPct() + "%)" : "")));
        int rollsAt = c.size();
        if (v.rolls().isEmpty()) c.add(UiNode.Line.of(v.emptyNote(), ""));
        for (Roll r : v.rolls()) {
            if (r.locked()) {
                c.add(UiNode.Line.of("§8" + r.label(), "§8locked"));
                continue;
            }
            c.add(UiNode.Line.of(
                    (r.met() ? "§a" : "§f") + r.label(), (r.tgt() == 0 ? "§f" : r.met() ? "§a" : "§c") + r.now()));
            c.add(new UiNode.Grid(
                    2,
                    List.of(
                            new UiNode.Button(
                                    "t:" + r.key(),
                                    Component.literal((r.tgt() == 0 ? "§8" : "§f")
                                            + OrbPanelLayout.targetText(r.tgt(), r.needed()))),
                            new UiNode.Button("m:" + r.key(), Component.literal(r.must() ? "§c■" : "§7□")))));
        }
        RunShape.fill(c, "rolls", rollsAt, v.running());
        int oddsAt = c.size();
        if (!odds.isEmpty()) {
            c.add(UiNode.Title.of("§lODDS"));
            for (String[] row : odds) c.add(UiNode.Line.of(row[0], row[1] == null ? "" : row[1]));
        }
        RunShape.fill(c, "odds", oddsAt, v.running());
        c.add(UiNode.Line.of(Lang.get("drtcompanion.panelDraw.aSetIsMet"), ""));
        c.add(UiNode.Line.of(Lang.get("drtcompanion.panelDraw.plusOneOfIts"), ""));
        c.add(UiNode.Line.of(Lang.get("drtcompanion.panelDraw.theRunStopsWhen"), ""));
        // Short lines: a side panel is as wide as its widest line (3.1.4's panel was 196 px).
        c.add(UiNode.Line.of("§7left-click +5%, right-click -5%,", ""));
        c.add(UiNode.Line.of("§7shift ±1%; the value shown is the", ""));
        c.add(UiNode.Line.of("§7least that target needs", ""));
        c.add(new UiNode.Grid(
                2,
                List.of(
                        new UiNode.Button("once", Component.literal(v.running() ? "§8Orb ×1" : "Orb ×1")),
                        new UiNode.Button(
                                "run",
                                Component.literal(Lang.get(
                                        v.running()
                                                ? "drtcompanion.panelDraw.stop"
                                                : "drtcompanion.panelDraw.start"))))));
        int logAt = c.size();
        for (String l : v.log()) c.add(UiNode.Line.of(l, ""));
        RunShape.fill(c, "log", logAt, v.running(), OrbingModule.LOG_ROWS);
        return new UiNode.Panel(Component.literal("§lORBING"), c);
    }

    private static boolean shift() {
        return InputConstants.isKeyDown(GLFW_KEY_LEFT_SHIFT) || InputConstants.isKeyDown(GLFW_KEY_RIGHT_SHIFT);
    }

    /** Button keys to the panel's actions; ignored once the module is switched off. */
    static UiInput input() {
        return new UiInput() {
            @Override
            public boolean click(String key, double x, double y, int button) {
                if (!OrbingModule.enabled()) return false;
                return OrbingModule.press(key, button, shift());
            }
        };
    }
}
