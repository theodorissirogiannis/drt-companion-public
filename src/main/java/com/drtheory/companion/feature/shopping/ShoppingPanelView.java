package com.drtheory.companion.feature.shopping;

import static com.drtheory.companion.ui.PanelDraw.PAD;
import static com.drtheory.companion.ui.PanelDraw.ROW;
import static com.drtheory.companion.ui.PanelDraw.W;
import static com.drtheory.companion.ui.PanelDraw.button;
import static com.drtheory.companion.ui.PanelDraw.small;

import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.core.text.Strip;
import com.drtheory.companion.feature.shopping.model.ShopPanelLayout;
import com.drtheory.companion.platform.Screens;
import com.drtheory.companion.platform.item.DrItem;
import com.drtheory.companion.platform.item.DrTags;
import com.drtheory.companion.platform.item.ItemSnbt;
import com.drtheory.companion.ui.IntField;
import com.drtheory.companion.ui.PanelDraw;
import com.drtheory.companion.ui.PanelHits;
import com.drtheory.companion.ui.PanelLayout;
import com.drtheory.companion.ui.SidePanel;
import com.drtheory.companion.ui.TextField;
import com.drtheory.companion.ui.Theme;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Draws the Shopping panel (the collapsed handle, the inventory's flag list, category picker and filter editor, and a
 * shop screen's hit list) and outlines the matching slots. What the panel shows and does is {@link
 * com.drtheory.companion.feature.shopping.model.ShopPanelState}; the sizes are {@link ShopPanelLayout}.
 */
final class ShoppingPanelView {

    private static final int HANDLE_W = PanelLayout.HANDLE_W, HANDLE_H = PanelLayout.HANDLE_H;
    private static final int HIT_COLOUR = 0xFFFFD34D;
    /** The price on a flagged slot: small enough for "123k" in the 16 px of the slot. */
    private static final float PRICE_SCALE = 0.6F;

    private static final int SEC = ShopPanelLayout.SEC, CHIP_ROW = ShopPanelLayout.CHIP_ROW;
    private static final int MARK_ROW = ShopPanelLayout.MARK_ROW;

    private static final PanelHits HITS = new PanelHits();
    private static int px, py, ph;
    private static boolean panelShown, drawn;
    private static ItemStack iconStack;
    private static long iconAt;
    private static IntField priceField, minLevelField, maxLevelField;
    private static TextField filterField;

    private ShoppingPanelView() {}

    static boolean panelShown() {
        return panelShown;
    }

    /** The panel is gone (the screen closed): nothing of it answers the pointer. */
    static void reset() {
        drawn = panelShown = false;
        hideFields();
    }

    /** The panel is switched off: nothing of it is drawn or answers the pointer. */
    static void hide() {
        drawn = false;
        hideFields();
    }

    /** The key of the hit under the pointer, or null. */
    static String keyAt(double mx, double my) {
        return HITS.keyAt(mx, my);
    }

    private static void hit(int x, int y, int w, int h, String key) {
        HITS.add(x, y, w, h, key);
    }

    static boolean inPanel(double mx, double my) {
        return drawn && ShopPanelLayout.inRect(mx, my, px, py, panelShown ? W : HANDLE_W, ph);
    }

    static void hideFields() {
        priceField().place(0, 0, 0, 0, false, false);
        minLevelField().place(0, 0, 0, 0, false, false);
        maxLevelField().place(0, 0, 0, 0, false, false);
        filterField().place(0, 0, 0, 0, false);
    }

    static IntField priceField() {
        if (priceField == null)
            priceField = new IntField(
                    Minecraft.getInstance().font, ShopSettings.MAX_PRICE, v -> ShoppingModule.PANEL.setMaxPrice(v));
        return priceField;
    }

    /** Level bounds are at most {@value #MAX_LEVEL}. */
    private static final int MAX_LEVEL = 200;

    static IntField minLevelField() {
        if (minLevelField == null)
            minLevelField =
                    new IntField(Minecraft.getInstance().font, MAX_LEVEL, v -> ShoppingModule.PANEL.setMinLevel(v));
        return minLevelField;
    }

    static IntField maxLevelField() {
        if (maxLevelField == null)
            maxLevelField =
                    new IntField(Minecraft.getInstance().font, MAX_LEVEL, v -> ShoppingModule.PANEL.setMaxLevel(v));
        return maxLevelField;
    }

    static TextField filterField() {
        if (filterField == null)
            filterField =
                    new TextField(Minecraft.getInstance().font, 32, "search…", t -> ShoppingModule.PANEL.setFilter(t));
        return filterField;
    }

    /** The shop screen panel's height: its rows follow the screen's height and the hits. */
    static int hitRowsVisible(Screen s) {
        ShopVisit visit = ShoppingModule.visit();
        return ShopPanelLayout.hitRowsVisible(
                s.height, visit == null ? 0 : visit.hits().size());
    }

    static ShopCatalog.Group group() {
        ShopFlagDraft draft = ShoppingModule.PANEL.draft();
        return draft == null ? null : ShopCatalog.group(draft.category);
    }

    static List<ShopCatalog.Option> filtered(ShopCatalog.Group g) {
        return ShopFlagDraft.filtered(g.subtypes(), ShoppingModule.PANEL.filter());
    }

    private static ItemStack handleIcon() {
        long now = System.currentTimeMillis();
        if (iconStack == null || now - iconAt > 500) {
            Minecraft mc = Minecraft.getInstance();
            ItemStack found = null;
            if (mc.player != null) {
                for (int i = 0; i < mc.player.getInventory().getContainerSize() && found == null; i++) {
                    ItemStack st = mc.player.getInventory().getItem(i);
                    if (!st.isEmpty() && "GEM".equals(DrItem.str(st, DrTags.TYPE)))
                        found = st.copyWithCount(1); // DR's pack model shows
                }
            }
            iconStack = found != null ? found : new ItemStack(Items.EMERALD);
            iconAt = now;
        }
        return iconStack;
    }

    static void render(Screen s, GuiGraphicsExtractor g, int mx, int my) {
        boolean inShop = ShoppingModule.inShop();
        ShopVisit visit = ShoppingModule.visit();
        Font font = Minecraft.getInstance().font;
        HITS.clear();
        int left = Screens.left(s), top = Screens.top(s);
        if (inShop) outline(s, g, left, top);
        PanelLayout.Ctx ctx = ShoppingModule.ctx(s);
        PanelLayout.Rect mine =
                PanelLayout.panelRect(s.width, s.height, left, Math.min(ctx.shopPanelH(), s.height - 8));
        String open = PanelLayout.PANELS.expanded(ctx);
        String id = ShoppingModule.ID;
        if (!inShop && open != null && !id.equals(open) && !ShopSettings.collapsed(false))
            ShopSettings.setCollapsed(false, true); // only one panel is open
        if (!PanelLayout.PANELS.visible(
                id, ctx)) { // another panel is expanded: nothing of ours shows or answers clicks
            drawn = panelShown = false;
            hideFields();
            return;
        }
        drawn = true;
        if (!id.equals(open)) {
            panelShown = false;
            int[] h = PanelLayout.handle(PanelLayout.PANELS.handleSlot(id, ctx), s.width, s.height, left, top);
            px = h[0];
            py = h[1];
            ph = HANDLE_H;
            int hits = visit == null ? 0 : visit.hits().size();
            SidePanel.handle(
                    g,
                    font,
                    px,
                    py,
                    SidePanel.overHandle(mx, my, px, py),
                    hits > 0 ? 0xFFFFD34D : Theme.ACCENT,
                    "§f»",
                    handleIcon());
            if (hits > 0) small(g, font, "§e" + hits, px + 4, py + 5 + 22, 0.6F);
            if (mine != null) hit(px, py, HANDLE_W, HANDLE_H, "expand");
            hideFields();
            return;
        }
        panelShown = true;
        px = mine.x();
        ph = mine.h();
        py = mine.y();
        if (inShop) shopPanel(g, font, mx, my, s);
        else
            switch (ShoppingModule.PANEL.view()) {
                case LIST -> listPanel(g, font, mx, my);
                case CATEGORY -> categoryPanel(g, font, mx, my);
                case EDIT -> editPanel(g, font, mx, my, s);
            }
    }

    /** Outlines the matching slots (drawn after the screen, so above the items). */
    static void outline(Screen s, GuiGraphicsExtractor g, int left, int top) {
        Font font = Minecraft.getInstance().font;
        ShopVisit v = ShoppingModule.visit();
        if (v == null || !(s instanceof AbstractContainerScreen<?> acs)) return;
        AbstractContainerMenu m = acs.getMenu();
        for (ShopHits.Hit h : v.hits()) {
            if (h.slot() >= m.slots.size()) continue;
            Slot sl = m.getSlot(h.slot());
            int sx = left + sl.x - 1, sy = top + sl.y - 1;
            g.fill(sx + 1, sy + 1, sx + 17, sy + 17, 0x40FFD34D);
            g.fill(sx, sy, sx + 18, sy + 1, HIT_COLOUR);
            g.fill(sx, sy + 17, sx + 18, sy + 18, HIT_COLOUR);
            g.fill(sx, sy, sx + 1, sy + 18, HIT_COLOUR);
            g.fill(sx + 17, sy, sx + 18, sy + 18, HIT_COLOUR);
            if (Settings.SHOP_FLAG_PRICES.get() && h.item().hasPrice()) {
                String price = ShopStats.shortGems(h.item().price());
                int w = (int) Math.ceil(font.width(price) * PRICE_SCALE);
                int[] r = PriceLabel.rect(sx, sy, w);
                g.fill(r[0], r[1], r[0] + r[2], r[1] + r[3], 0xB0000000);
                small(g, font, "§a" + price, r[0], r[1], PRICE_SCALE);
            }
        }
    }

    // ---- shop view

    private static void shopPanel(GuiGraphicsExtractor g, Font font, int mx, int my, Screen s) {
        int x = px, y = py;
        ShopVisit v = ShoppingModule.visit();
        String status = v == null
                ? "§7waiting for the stock"
                : v.hits().isEmpty()
                        ? "§7no hits"
                        : "§e" + v.hits().size() + " hit" + (v.hits().size() == 1 ? "" : "s");
        PanelDraw.header(g, Minecraft.getInstance().font, x, py, ph, "SHOPPING", status, 16);
        SidePanel.collapseButton(g, font, x, y, mx, my, HITS);
        y += 17;
        if (v == null) {
            small(g, font, "§8Not a player shop, or its items have not arrived", x + PAD + 2, y, 0.65F);
            return;
        }
        List<ShopFlag> flags = ShopFlagStore.flags();
        small(
                g,
                font,
                "§7" + ShoppingModule.owner() + "'s shop · " + v.stock().size() + " items · " + flags.size() + " flag"
                        + (flags.size() == 1 ? "" : "s"),
                x + PAD + 2,
                y + 1,
                0.65F);
        y += 12;
        if (v.hits().isEmpty()) {
            small(
                    g,
                    font,
                    flags.isEmpty()
                            ? "§8No flags: set them in the inventory panel"
                            : "§8Nothing here matches your flags",
                    x + PAD + 2,
                    y + 2,
                    0.7F);
            return;
        }
        int rows = ShopPanelLayout.hitRowsVisible(s.height, v.hits().size());
        ShoppingModule.PANEL.clampScroll(v.hits().size(), rows);
        int scroll = ShoppingModule.PANEL.scroll();
        for (int i = 0; i < rows && scroll + i < v.hits().size(); i++) {
            ShopHits.Hit h = v.hits().get(scroll + i);
            ShopItem it = h.item();
            String name = (it.count() > 1 ? "§7" + it.count() + "× " : "") + "§f" + it.name();
            String price = it.hasPrice() ? "§a" + String.format("%,d", it.price()) + "g" : "";
            int pw = (int) Math.ceil(font.width(Strip.strip(price)) * 0.7F);
            PanelDraw.fitLabel(g, font, name, x + PAD + 2, y + 1, W - 2 * PAD - 8 - pw, 0.7F);
            small(g, font, price, x + W - PAD - pw, y + 1, 0.7F);
            PanelDraw.fitLabel(
                    g,
                    font,
                    h.flag().coloured("§8") + " · slot " + (h.slot() + 1),
                    x + PAD + 2,
                    y + 10,
                    W - 2 * PAD - 4,
                    0.55F);
            y += 19;
        }
        if (v.hits().size() > rows)
            small(
                    g,
                    font,
                    "§8scroll for more (" + (scroll + 1) + "-" + (scroll + rows) + " of "
                            + v.hits().size() + ")",
                    x + PAD + 2,
                    y + 2,
                    0.6F);
    }

    // ---- inventory: found in shops

    /** The "Found in shops" section: each marker's owner and item icons with a Clear, and Clear all. Returns the y below it. */
    private static int markerSection(GuiGraphicsExtractor g, Font font, int mx, int my, int y) {
        List<ShopMarker> ms = ShopMarkerStore.markers();
        if (ms.isEmpty()) return y;
        int x = px;
        small(g, font, "§7FOUND IN SHOPS", x + PAD + 2, y + 2, 0.65F);
        boolean ah = ShopPanelLayout.inRect(mx, my, x + W - PAD - 40, y, 40, 11);
        small(g, font, ah ? "§cClear all" : "§8Clear all", x + W - PAD - 38, y + 2, 0.65F);
        hit(x + W - PAD - 40, y, 40, 11, "mclear");
        y += 12;
        for (int i = 0; i < Math.min(ms.size(), ShopPanelLayout.MARK_MAX); i++) {
            ShopMarker m = ms.get(i);
            PanelDraw.fitLabel(g, font, "§f" + m.owner(), x + PAD + 2, y + 3, 52, 0.7F);
            for (int k = 0; k < Math.min(m.items().size(), 6); k++) {
                ItemStack st = ItemSnbt.decode(m.items().get(k));
                if (st.isEmpty()) continue;
                g.pose().pushMatrix();
                g.pose().translate(x + PAD + 58 + k * 12, y + 1);
                g.pose().scale(0.7F, 0.7F);
                g.item(st, 0, 0);
                g.pose().popMatrix();
            }
            boolean xh = ShopPanelLayout.inRect(mx, my, x + W - PAD - 12, y, 12, MARK_ROW);
            small(g, font, xh ? "§c✕" : "§8✕", x + W - PAD - 9, y + 3, 0.8F);
            hit(x + W - PAD - 12, y, 12, MARK_ROW, "mdel:" + i);
            y += MARK_ROW;
        }
        if (ms.size() > ShopPanelLayout.MARK_MAX) {
            small(g, font, "§8+" + (ms.size() - ShopPanelLayout.MARK_MAX) + " more", x + PAD + 2, y + 1, 0.6F);
            y += 9;
        }
        return y + 4;
    }

    // ---- inventory: flag list

    private static void listPanel(GuiGraphicsExtractor g, Font font, int mx, int my) {
        int x = px, y = py;
        List<ShopFlag> flags = ShopFlagStore.flags();
        PanelDraw.header(
                g, font, x, py, ph, "SHOPPING", "§7" + flags.size() + " flag" + (flags.size() == 1 ? "" : "s"), 16);
        SidePanel.collapseButton(g, font, x, y, mx, my, HITS);
        y += 17;
        small(g, font, "§7Flagged items light up in a player's shop", x + PAD + 2, y + 1, 0.65F);
        y += 12;
        if (flags.isEmpty()) {
            small(g, font, "§8No flags yet", x + PAD + 2, y + 2, 0.7F);
            y += ROW + 1;
        }
        for (int i = 0; i < flags.size(); i++) {
            boolean hov = ShopPanelLayout.inRect(mx, my, x + PAD, y, W - 2 * PAD, ROW);
            if (hov) g.fill(x + PAD, y, x + W - PAD, y + ROW, Theme.HOVER);
            PanelDraw.fitLabel(g, font, flags.get(i).coloured("§f"), x + PAD + 2, y + 2, W - 2 * PAD - 18, 0.7F);
            hit(x + PAD, y, W - 2 * PAD - 14, ROW, "edit:" + i);
            boolean xh = ShopPanelLayout.inRect(mx, my, x + W - PAD - 12, y, 12, ROW);
            small(g, font, xh ? "§c✕" : "§8✕", x + W - PAD - 9, y + 2, 0.8F);
            hit(x + W - PAD - 12, y, 12, ROW, "del:" + i);
            y += ROW + 1;
        }
        y += 4;
        button(g, font, x + PAD, y, W - 2 * PAD, "+ Add flag", mx, my);
        hit(x + PAD, y, W - 2 * PAD, 11, "add");
        markerSection(g, font, mx, my, y + 17);
        hideFields();
    }

    // ---- inventory: category picker

    private static void categoryPanel(GuiGraphicsExtractor g, Font font, int mx, int my) {
        int x = px, y = py;
        PanelDraw.header(g, font, x, py, ph, "SHOPPING", "§7pick a category", 16);
        y += 17;
        small(g, font, "§7What kind of item?", x + PAD + 2, y + 1, 0.7F);
        y += 14;
        List<ShopCatalog.Group> tree = ShopCatalog.tree();
        int cw = ShopPanelLayout.categoryChipWidth(W, PAD);
        for (int i = 0; i < tree.size(); i++) {
            int cx = x + PAD + (i % 2) * (cw + 2), cy = y + (i / 2) * 13;
            ShopCategory c = tree.get(i).category();
            PanelDraw.chip(g, font, cx, cy, cw, c.label, false, mx, my);
            hit(cx, cy, cw, 11, "cat:" + c.name());
        }
        y += ((tree.size() + 1) / 2) * 13 + 4;
        button(g, font, x + PAD, y, W - 2 * PAD, "Back", mx, my);
        hit(x + PAD, y, W - 2 * PAD, 11, "back");
        hideFields();
    }

    // ---- inventory: filter editor

    private static void editPanel(GuiGraphicsExtractor g, Font font, int mx, int my, Screen s) {
        ShopFlagDraft draft = ShoppingModule.PANEL.draft();
        ShopCatalog.Group grp = group();
        int x = px, y = py;
        PanelDraw.header(
                g,
                font,
                x,
                py,
                ph,
                "SHOPPING",
                ShoppingModule.PANEL.editIndex() >= 0 ? "§7edit flag" : "§7new flag",
                0);
        y += 17;
        small(g, font, "§f" + draft.category.label, x + PAD + 2, y + 1, 0.85F);
        y += 11;
        int inner = W - 2 * PAD;
        if (grp == null) return;
        if (!grp.tiers().isEmpty()) {
            y = heading(g, font, x, y, "TIER");
            int n = grp.tiers().size(), cw = ShopPanelLayout.chipWidth(inner, n);
            for (int i = 0; i < n; i++) {
                int t = grp.tiers().get(i), cx = x + PAD + i * (cw + 2);
                PanelDraw.chip(g, font, cx, y, cw, "T" + t, draft.tiers.contains(t), mx, my);
                hit(cx, y, cw, 11, "tier:" + t);
            }
            y += CHIP_ROW;
        }
        if (!grp.rarities().isEmpty()) {
            y = heading(g, font, x, y, "RARITY");
            int cw = ShopPanelLayout.rarityChipWidth(inner);
            for (int i = 0; i < grp.rarities().size(); i++) {
                ShopCatalog.Option o = grp.rarities().get(i);
                int cx = x + PAD + (i % 3) * (cw + 2), cy = y + (i / 3) * CHIP_ROW;
                PanelDraw.chip(g, font, cx, cy, cw, o.label(), draft.rarities.contains(o.id()), mx, my);
                hit(cx, cy, cw, 11, "rar:" + o.id());
            }
            y += CHIP_ROW * ((grp.rarities().size() + 2) / 3);
        }
        if (ShopKinds.hasGearKind(grp.category())) {
            y = heading(g, font, x, y, "KIND");
            int cw = ShopPanelLayout.rarityChipWidth(inner);
            for (int i = 0; i < ShopKinds.GEAR.size(); i++) {
                ShopCatalog.Option o = ShopKinds.GEAR.get(i);
                int cx = x + PAD + (i % 3) * (cw + 2), cy = y + (i / 3) * CHIP_ROW;
                PanelDraw.chip(g, font, cx, cy, cw, o.label(), draft.kinds.contains(o.id()), mx, my);
                hit(cx, cy, cw, 11, "kind:" + o.id());
            }
            y += CHIP_ROW * ShopPanelLayout.kindRows();
        }
        if (grp.variants()) {
            y = heading(g, font, x, y, "MARKS");
            int cw = ShopPanelLayout.rarityChipWidth(inner);
            PanelDraw.chip(g, font, x + PAD, y, cw, "Normal", draft.variant == ShopFlag.Variant.NORMAL, mx, my);
            hit(x + PAD, y, cw, 11, "normal");
            ShopMark[] ms = ShopMark.values();
            for (int i = 0; i < ms.length; i++) {
                int cx = x + PAD + ((i + 1) % 3) * (cw + 2), cy = y + ((i + 1) / 3) * CHIP_ROW;
                PanelDraw.chip(g, font, cx, cy, cw, ms[i].label, draft.marks.contains(ms[i]), mx, my);
                hit(cx, cy, cw, 11, "mark:" + ms[i].name());
            }
            y += CHIP_ROW * ShopPanelLayout.MARK_ROWS;
            PanelDraw.intRow(g, font, x, y, mx, my, "Min level", minLevelField(), draft.minLevel, true);
            small(g, font, "§80 = any", x + W - PAD - 118 + 68, y + 2, 0.6F);
            y += CHIP_ROW;
            PanelDraw.intRow(g, font, x, y, mx, my, "Max level", maxLevelField(), draft.maxLevel, true);
            small(g, font, "§80 = any", x + W - PAD - 118 + 68, y + 2, 0.6F);
            y += CHIP_ROW;
        } else {
            minLevelField().place(0, 0, 0, 0, false, false);
            maxLevelField().place(0, 0, 0, 0, false, false);
        }
        if (grp.category() == ShopCategory.FISH) {
            y = heading(g, font, x, y, "FISH VARIANT");
            ShopFlag.FishVariant[] fv = ShopFlag.FishVariant.values();
            int cw = ShopPanelLayout.chipWidth(inner, fv.length);
            for (int i = 0; i < fv.length; i++) {
                int cx = x + PAD + i * (cw + 2);
                PanelDraw.chip(g, font, cx, y, cw, fv[i].label, draft.fishVariants.contains(fv[i]), mx, my);
                hit(cx, y, cw, 11, "fv:" + fv[i].name());
            }
            y += CHIP_ROW;
            y = heading(g, font, x, y, "RAW OR COOKED");
            ShopFlag.Cooking[] ck = ShopFlag.Cooking.values();
            cw = ShopPanelLayout.chipWidth(inner, ck.length);
            for (int i = 0; i < ck.length; i++) {
                int cx = x + PAD + i * (cw + 2);
                PanelDraw.chip(g, font, cx, y, cw, ck[i].label, draft.cooking == ck[i], mx, my);
                hit(cx, y, cw, 11, "ck:" + ck[i].name());
            }
            y += CHIP_ROW;
        }
        boolean search = grp.subtypes().size() > ShopPanelLayout.SEARCH_FROM;
        if (!grp.subtypes().isEmpty()) {
            small(
                    g,
                    font,
                    "§8" + grp.subtypeLabel().toUpperCase(Locale.ROOT)
                            + (draft.subtypes.isEmpty() ? " §8(any)" : " §e(" + draft.subtypes.size() + " picked)"),
                    x + PAD + 2,
                    y + 1,
                    0.55F);
            if (!draft.subtypes.isEmpty()) {
                small(g, font, "§7clear", x + W - PAD - 24, y, 0.6F);
                hit(x + W - PAD - 26, y - 1, 26, 8, "subclear");
            }
            y += SEC;
            if (search) {
                filterField().place(x + PAD, y, inner, 11, true);
                filterField().render(g, mx, my);
                y += CHIP_ROW;
            } else {
                filterField().place(0, 0, 0, 0, false);
            }
            List<ShopCatalog.Option> list = filtered(grp);
            int rows = Math.min(ShopPanelLayout.subRows(s.height, grp), Math.max(1, list.size()));
            ShoppingModule.PANEL.clampScroll(list.size(), rows);
            int scroll = ShoppingModule.PANEL.scroll();
            for (int i = 0; i < rows; i++) {
                if (scroll + i >= list.size()) break;
                ShopCatalog.Option o = list.get(scroll + i);
                int ry = y + i * ROW;
                boolean on = draft.subtypes.contains(o.id()),
                        hov = ShopPanelLayout.inRect(mx, my, x + PAD, ry, W - 2 * PAD, ROW);
                if (hov) g.fill(x + PAD, ry, x + W - PAD, ry + ROW, Theme.HOVER);
                PanelDraw.radio(g, x + PAD + 2, ry + 1, on ? Theme.ACCENT : Theme.OFF, on, hov);
                PanelDraw.fitLabel(g, font, (on ? "§f" : "§7") + o.label(), x + PAD + 14, ry + 2, inner - 20, 0.7F);
                hit(x + PAD, ry, inner, ROW, "sub:" + o.id());
            }
            if (list.isEmpty()) small(g, font, "§8nothing matches", x + PAD + 14, y + 2, 0.7F);
            if (list.size() > rows) small(g, font, "§8▲▼", x + W - PAD - 14, y + 2, 0.6F);
            y += rows * ROW + 3;
        } else {
            filterField().place(0, 0, 0, 0, false);
        }
        PanelDraw.intRow(g, font, x, y, mx, my, "Max price", priceField(), draft.maxPrice, true);
        small(g, font, "§80 = no limit", x + W - PAD - 118 + 68, y + 2, 0.6F);
        y += CHIP_ROW;
        int hw = (W - 2 * PAD - 4) / 2;
        button(g, font, x + PAD, y, hw, "§aSave", mx, my);
        hit(x + PAD, y, hw, 11, "save");
        button(g, font, x + PAD + hw + 4, y, hw, "Cancel", mx, my);
        hit(x + PAD + hw + 4, y, hw, 11, "cancel");
    }

    private static int heading(GuiGraphicsExtractor g, Font font, int x, int y, String text) {
        small(g, font, "§8" + text, x + PAD + 2, y + 1, 0.55F);
        return y + SEC;
    }
}
