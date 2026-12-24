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
            List<String> log) {}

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
        return OrbingModule.enabled() && PanelLayout.PANELS.visible(OrbingModule.ID, c, c.tabsStay());
    }

    private static @Nullable UiNode panel(@Nullable Screen s) {
        if (s == null || !visible(s)) return null;
        InventoryMenu m = OrbInventory.menu();
        return m == null ? null : panel(view(m), oddsRows(m));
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
                OrbSettings.minimumPct(type));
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
                rows.isEmpty() ? -1 : rules.metSet(item.rolls()),
                has,
                min,
                "§8" + (markedDupe == null ? "no item marked" : "no " + type.label + " lines"),
                rolls,
                List.copyOf(OrbingModule.log()));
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
        List<UiNode> c = new ArrayList<>();
        c.add(new UiNode.Button("collapse", Component.literal("§7« collapse")));
        c.add(UiNode.Line.of("§7status", v.status()));
        c.add(UiNode.Line.of(v.itemLine(), v.itemRight()));
        c.add(new UiNode.Grid(
                2,
                List.of(
                        new UiNode.Button("mark", Component.literal(v.markMode() ? "§eCancel" : "Mark item")),
                        new UiNode.Button("unmark", Component.literal(v.marked() ? "Unmark" : "§8Unmark")))));
        List<UiNode> tabs = new ArrayList<>();
        for (OrbType t : OrbType.values())
            tabs.add(new UiNode.Button(
                    "type:" + t.ordinal(), Component.literal((t == v.type() ? "§f" : "§7") + t.label)));
        c.add(new UiNode.Grid(tabs.size(), tabs));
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
        if (!odds.isEmpty()) {
            c.add(UiNode.Title.of("§lODDS"));
            for (String[] row : odds) c.add(UiNode.Line.of(row[0], row[1] == null ? "" : row[1]));
        }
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
        for (String l : v.log()) c.add(UiNode.Line.of(l, ""));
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
