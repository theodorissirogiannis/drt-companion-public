package com.drtheory.companion.feature.orbing;

import static com.drtheory.companion.ui.PanelDraw.button;
import static com.drtheory.companion.ui.PanelDraw.small;

import com.drtheory.companion.feature.hud.StatPanel;
import com.drtheory.companion.feature.orbing.model.OrbPanelLayout;
import com.drtheory.companion.platform.Screens;
import com.drtheory.companion.platform.item.DrItem;
import com.drtheory.companion.platform.item.DrTags;
import com.drtheory.companion.ui.FitText;
import com.drtheory.companion.ui.OddsBox;
import com.drtheory.companion.ui.PanelDraw;
import com.drtheory.companion.ui.PanelHits;
import com.drtheory.companion.ui.PanelLayout;
import com.drtheory.companion.ui.SidePanel;
import com.drtheory.companion.ui.Theme;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Draws the Orbing panel (the collapsed handle, the marked item, the orb type tabs, the limit, the rule sets with their
 * target cells, the actions and the log) and the odds box beside the inventory. What the panel holds is in {@link
 * OrbingModule}; the sizes are {@link OrbPanelLayout}; the odds rows are {@link
 * com.drtheory.companion.feature.orbing.model.OrbOddsRows}.
 */
final class OrbPanelView {

    private static final int W = PanelDraw.W, PAD = PanelDraw.PAD, ROW = PanelDraw.ROW;
    private static final int HANDLE_W = OrbPanelLayout.HANDLE_W, HANDLE_H = OrbPanelLayout.HANDLE_H;
    private static int px, py, ph, measured;
    private static boolean panelShown, drawn;
    private static final PanelHits HITS = new PanelHits();
    private static final PanelDraw.Hits HITSINK = HITS;
    private static ItemStack iconStack;
    private static long iconAt;

    private OrbPanelView() {}

    static boolean drawn() {
        return drawn;
    }

    /** Nothing of the panel is drawn (switched off, or the screen closed). */
    static void hide() {
        drawn = false;
    }

    static boolean panelShown() {
        return panelShown;
    }

    /** Whether the pointer is over the panel (or its handle) drawn last frame. */
    static boolean inPanel(double mx, double my) {
        return OrbPanelLayout.inPanel(drawn, panelShown, W, mx, my, px, py, ph);
    }

    /** The key of the hit under the pointer, or null. */
    static String keyAt(double mx, double my) {
        return HITS.keyAt(mx, my);
    }

    private static void hit(int x, int y, int w, int h, String key) {
        HITS.add(x, y, w, h, key);
    }

    /** The collapsed handle's icon: the player's own Orb of Reforging when there is one, else plain magma cream. */
    private static ItemStack handleIcon(InventoryMenu m) {
        long now = System.currentTimeMillis();
        if (iconStack == null || now - iconAt > 500) {
            int i = OrbRun.findOrbSlot(
                    OrbInventory.invSlots(),
                    k -> OrbInventory.isOrb(m.getSlot(k).getItem(), OrbType.REFORGE));
            iconStack = i >= 0 ? m.getSlot(i).getItem().copyWithCount(1) : new ItemStack(Items.MAGMA_CREAM);
            iconAt = now;
        }
        return iconStack;
    }

    /** Text wrapped to {@code width} px (before scaling) at {@code scale}; returns the y below it. */
    private static int wrapped(GuiGraphicsExtractor g, Font font, String text, int x, int y, int width, float scale) {
        for (String line : StatPanel.wrap(font, text, (int) (width / scale))) {
            small(g, font, line, x, y, scale);
            y += (int) Math.ceil(9 * scale) + 1;
        }
        return y;
    }

    static void render(Screen s, GuiGraphicsExtractor g, int mx, int my) {
        Font font = Minecraft.getInstance().font;
        boolean running = OrbingModule.running();
        OrbType type = OrbingModule.type();
        InventoryMenu m = OrbInventory.menu();
        if (m == null) return;
        HITS.clear();
        int left = Screens.left(s), top = Screens.top(s);
        boolean collapsed = OrbSettings.collapsed();
        int slotIdx = OrbingModule.findMarked(m);
        if (slotIdx > 0) { // outline the marked slot
            Slot sl = m.getSlot(slotIdx);
            int sx = left + sl.x - 1, sy = top + sl.y - 1, c = Theme.ACCENT;
            g.fill(sx, sy, sx + 18, sy + 1, c);
            g.fill(sx, sy + 17, sx + 18, sy + 18, c);
            g.fill(sx, sy, sx + 1, sy + 18, c);
            g.fill(sx + 17, sy, sx + 18, sy + 18, c);
        }
        PanelLayout.Ctx ctx = PanelLayout.ctx(s);
        if (!PanelLayout.PANELS.visible(
                OrbingModule.ID, ctx)) { // the Shopping panel is expanded: nothing of ours shows or answers clicks
            drawn = panelShown = false;
            return;
        }
        drawn = true;
        if (collapsed) {
            panelShown = false;
            int[] hp = PanelLayout.handle(
                    PanelLayout.PANELS.handleSlot(OrbingModule.ID, ctx), s.width, s.height, left, top);
            int hx = hp[0], hy = hp[1];
            SidePanel.handle(
                    g,
                    font,
                    hx,
                    hy,
                    SidePanel.overHandle(mx, my, hx, hy),
                    running ? Theme.ON : Theme.ACCENT,
                    running ? "§a»" : "§f»",
                    handleIcon(m)); // an Orb of Reforging (the player's own, so DR's pack model shows)
            px = hx;
            py = hy;
            ph = HANDLE_H;
            hit(hx, hy, HANDLE_W, HANDLE_H, "expand");
            return;
        }
        panelShown = true;
        OrbRules rules = OrbingModule.rules();
        ItemStack st = slotIdx > 0 ? m.getSlot(slotIdx).getItem() : ItemStack.EMPTY;
        OrbItem item = st.isEmpty() ? new OrbItem(type, List.of()) : OrbInventory.parsed(st, type);
        List<OrbLine.Row> rows = item.rows();
        int min = OrbSettings.minimumPct(type);

        ph = OrbPanelLayout.height(measured, rows.size(), OrbingModule.log().size());
        PanelLayout.Rect side = PanelLayout.sideRect(s.width, s.height, left, left + 176, ph);
        px = side.x();
        py = side.y();
        int x = px, y = py;
        PanelDraw.header(g, font, x, y, ph, "ORBING", OrbPanelLayout.status(running, OrbingModule.stopReason()), 16);
        SidePanel.collapseButton(g, font, x, y, mx, my, HITS);
        y += 17;

        // Item.
        boolean markMode = OrbingModule.markMode();
        String markedDupe = OrbingModule.markedDupe();
        if (markMode) {
            y = wrapped(g, font, "§eClick the item to orb", x + PAD + 2, y, W - 2 * PAD - 4, 0.75F) + 2;
        } else if (markedDupe == null) {
            y = wrapped(g, font, "§7Press Mark, then click the item", x + PAD + 2, y, W - 2 * PAD - 4, 0.75F) + 2;
        } else if (st.isEmpty()) {
            y = wrapped(
                            g,
                            font,
                            "§c" + OrbingModule.markedName() + " §7is not in the inventory",
                            x + PAD + 2,
                            y,
                            W - 2 * PAD - 4,
                            0.75F)
                    + 2;
        } else {
            int tier = DrItem.num(st, DrTags.TIER, 0);
            String rar = DrItem.rarity(st);
            List<String> nm = StatPanel.wrap(font, "§f" + st.getHoverName().getString(), (int) ((W - 14) / 0.75F));
            for (int i = 0; i < Math.min(2, nm.size()); i++) {
                String ln = nm.get(i);
                if (i == 1 && nm.size() > 2)
                    ln = FitText.cut(font, ln, (int) ((W - 14) / 0.75F) - font.width("…")) + "…";
                small(g, font, ln, x + PAD + 2, y + i * 9, 0.75F);
            }
            if (nm.size() > 1) y += 9;
            small(
                    g,
                    font,
                    "§7T" + tier + " · "
                            + (rar != null ? rar.charAt(0) + rar.substring(1).toLowerCase(Locale.ROOT) : "?"),
                    x + PAD + 2,
                    y + 9,
                    0.7F);
            y += 20;
        }
        int hw = (W - 2 * PAD - 4) / 2;
        button(g, font, x + PAD, y, hw, markMode ? "§eCancel" : "Mark item", mx, my);
        hit(x + PAD, y, hw, 11, "mark");
        button(g, font, x + PAD + hw + 4, y, hw, markedDupe == null ? "§8Unmark" : "Unmark", mx, my);
        hit(x + PAD + hw + 4, y, hw, 11, "unmark");
        y += 14;

        // Orb type and the count.
        int tw0 = OrbPanelLayout.TAB_W;
        for (OrbType t : OrbType.values()) {
            int tx0 = OrbPanelLayout.tabX(x, t.ordinal());
            boolean sel = t == type, hov = OrbPanelLayout.inRect(mx, my, tx0, y, tw0, 11);
            g.fill(tx0, y, tx0 + tw0, y + 11, sel ? Theme.ROW : hov ? Theme.HOVER_STRONG : 0x40263040);
            if (sel) g.fill(tx0, y + 10, tx0 + tw0, y + 11, Theme.ACCENT);
            String lbl = (sel ? "§f" : "§7") + t.label;
            small(g, font, lbl, OrbPanelLayout.tabLabelX(tx0, font.width(t.label)), y + 2, 0.75F);
            hit(tx0, y, tw0, 11, "type:" + t.ordinal());
        }
        small(
                g,
                font,
                "§7Orbs: §f" + OrbInventory.orbCount(m, type, false),
                OrbPanelLayout.countX(x, OrbType.values().length),
                y + 2,
                0.75F);
        y += 14;

        // Orb limit (like the Weaponsmith's gem limit, with its No cap toggle).
        boolean nc = OrbSettings.noCap();
        PanelDraw.stepper(
                g,
                font,
                x,
                y,
                mx,
                my,
                HITSINK,
                "Orb limit",
                OrbPanelLayout.limitText(OrbingModule.shownLimit()),
                nc,
                "lim-",
                "lim+");
        PanelDraw.noCap(g, font, x, y, mx, my, HITSINK, nc);
        y += 13;
        small(g, font, "§7Used §f" + OrbingModule.used() + " §7orbs", x + PAD + 2, y, 0.75F);
        y += 12;

        // Rule sets: sub-tabs "Set 1" … "Set 5" (a dot when a set has targets; green when it is the one now met).
        g.fill(x + PAD, y, x + W - PAD, y + 1, 0x40FFFFFF);
        y += 3;
        int metNow = rows.isEmpty() ? -1 : rules.metSet(item.rolls());
        int activeSet = OrbingModule.activeSet();
        boolean[] has = new boolean[OrbRules.SETS];
        for (int i = 0; i < OrbRules.SETS; i++) has[i] = rules.hasTargets(i);
        PanelDraw.setTabs(g, font, x, y, mx, my, HITSINK, activeSet, metNow, has);
        y += 14;
        small(g, font, "§7§lROLL", x + PAD + 2, y, 0.75F);
        small(g, font, "§7§lNOW", x + 82, y, 0.75F);
        PanelDraw.fitLabel(
                g, font, "§7§lTARGET" + (min > 0 ? " §8(min " + min + "%)" : ""), x + 120, y, W - PAD - 120, 0.65F);
        y += 9;
        if (rows.isEmpty()) {
            small(
                    g,
                    font,
                    "§8" + (markedDupe == null ? "no item marked" : "no " + type.label + " lines"),
                    x + PAD + 2,
                    y + 1,
                    0.7F);
            y += ROW;
        }
        int mw = 12;
        for (OrbLine.Row r : rows) {
            boolean hov = OrbPanelLayout.overRow(mx, my, x, y, W);
            if (hov) g.fill(x + PAD, y, x + W - PAD, y + ROW, 0x20FFFFFF);
            int tgt = r.locked() ? 0 : rules.target(activeSet, r.rowKey());
            boolean met = OrbRules.meets(r.now(), tgt);
            PanelDraw.fitLabel(
                    g,
                    font,
                    (r.locked() ? "§8" : met ? "§a" : "§f") + r.label(),
                    x + PAD + 2,
                    y + 2,
                    82 - PAD - 4,
                    0.7F);
            PanelDraw.fitLabel(
                    g,
                    font,
                    (r.locked() ? "§8" : tgt == 0 ? "§f" : met ? "§a" : "§c") + OrbRun.pct1(r.now()),
                    x + 82,
                    y + 2,
                    36,
                    0.7F);
            if (r.locked()) {
                small(g, font, "§8locked", x + 120, y + 2, 0.7F);
            } else {
                int cx = x + 120, cw = 58;
                boolean chov = !running && OrbPanelLayout.inRect(mx, my, cx, y, cw, ROW);
                g.fill(cx, y + 1, cx + cw, y + 10, chov ? Theme.MUTED : Theme.OFF);
                g.fill(cx + 1, y + 2, cx + cw - 1, y + 9, Theme.FIELD);
                String t = OrbPanelLayout.targetText(
                        tgt,
                        tgt == 0
                                ? ""
                                : r.spread()
                                        .format(OrbOdds.needValue(r.spread(), tgt / 100.0, OrbSettings.minimum(type))));
                PanelDraw.fitLabel(g, font, (tgt == 0 ? "§8" : "§f") + t, cx + 3, y + 2, cw - 6, 0.7F);
                hit(cx, y, cw, ROW, "t:" + r.rowKey());
                int tx = x + W - PAD - mw + 2;
                PanelDraw.mustBox(
                        g,
                        tx,
                        y,
                        rules.isMust(activeSet, r.rowKey()),
                        !running && OrbPanelLayout.inRect(mx, my, tx, y, mw, ROW));
                hit(tx, y, mw, ROW, "m:" + r.rowKey());
            }
            y += ROW;
        }
        y = PanelDraw.ruleHints(
                g,
                font,
                x,
                y,
                "§8left-click +5%, right-click -5%, shift ±1%; the value shown is the least that target needs");
        y = PanelDraw.actionRow(g, font, x, y, mx, my, HITSINK, "Orb ×1", running);
        y = PanelDraw.log(g, font, x, y, OrbingModule.log());
        ph = y - py + 4;
        measured = ph;
    }

    static void renderOdds(Screen s, GuiGraphicsExtractor g) {
        if (!panelShown) return;
        Font font = Minecraft.getInstance().font;
        InventoryMenu m = OrbInventory.menu();
        if (m == null) return;
        int x = OddsBox.x(s.width, Screens.left(s), px);
        if (x < 0) return; // no room beside the inventory
        OddsBox.draw(
                g,
                font,
                x,
                s.height,
                "ORBING ODDS",
                OrbingModule.ODDS.rows(
                        OrbingModule.current(m),
                        OrbingModule.rules(),
                        OrbingModule.activeSet(),
                        OrbingModule.type(),
                        OrbSettings.minimum(OrbingModule.type()),
                        OrbSettings.minimumPct(OrbingModule.type())));
    }
}
