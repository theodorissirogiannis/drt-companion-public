package com.drtheory.companion.feature.shopping;

import com.drtheory.companion.api.v0.ui.UiAnchor;
import com.drtheory.companion.api.v0.ui.UiContribution;
import com.drtheory.companion.api.v0.ui.UiInput;
import com.drtheory.companion.api.v0.ui.UiNode;
import com.drtheory.companion.api.v0.ui.UiSurface;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.core.text.Strip;
import com.drtheory.companion.feature.shopping.markers.api.ShopFlag;
import com.drtheory.companion.feature.shopping.markers.api.ShopFlagDraft;
import com.drtheory.companion.feature.shopping.markers.api.ShopMarker;
import com.drtheory.companion.feature.shopping.model.ShopPanelLayout;
import com.drtheory.companion.feature.shopping.model.ShopPanelState;
import com.drtheory.companion.platform.item.ItemSnbt;
import com.drtheory.companion.ui.CoreTokens;
import com.drtheory.companion.ui.IntField;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * The Shopping panel as a {@link UiSurface#SCREEN_SIDE} contribution of the shared design: it docks beside the survival
 * inventory (the flag list, the category picker and the filter editor) and beside a player shop (the hit list). The model is
 * nodes only: the buttons and chips are {@code Button}s, the four boxes are {@code Field}s whose rules live in their
 * {@code FieldState.set}, the flag, marker, hit and subtype rows are {@code Canvas}es (icons through the painter), and the
 * host's scroll input moves the lists. What a key does is {@link ShopPanelState#action}. Collapsed, it is one button.
 */
public final class ShoppingSidePanel {

    static final Id PANEL = Id.of("shopping", "panel");
    /** The row canvases' width, and the width of a row's clickable ✕ at its right end. */
    static final int ROW_W = 150;

    static final int X_W = 14;
    /** Level bounds are at most this. */
    static final int MAX_LEVEL = 200;
    /** The subtype list shows at most this many rows (the editor is taller than the old drawn one). */
    static final int SUB_ROWS_MAX = 5;

    private static final int LINE = 10;
    private static final int ICON = 11;

    private ShoppingSidePanel() {}

    /** What the panel shows: plain values and the panel state, so the model is built without the game. */
    record View(
            boolean collapsed,
            boolean inShop,
            ShopPanelState state,
            @Nullable ShopVisit visit,
            @Nullable String owner,
            List<ShopFlag> flags,
            List<ShopMarker> markers,
            int screenH) {}

    static UiContribution contribution() {
        return UiContribution.of(
                        PANEL,
                        UiSurface.SCREEN_SIDE,
                        UiAnchor.at(UiAnchor.Edge.TOP_RIGHT),
                        1,
                        () -> panel(Minecraft.getInstance().gui.screen()))
                .onScreens(ShoppingModule::dock)
                .withInput(input());
    }

    private static @Nullable UiNode panel(@Nullable Screen s) {
        if (s == null || !ShoppingModule.visible(s)) return null;
        return panel(ShoppingModule.view(s));
    }

    // ---------------------------------------------------------------- model

    static UiNode panel(View v) {
        if (v.collapsed()) {
            int hits = v.inShop() && v.visit() != null ? v.visit().hits().size() : 0;
            return new UiNode.Panel(
                    null,
                    List.of(new UiNode.Button(
                            "expand", Component.literal("§6» §fSHOPPING" + (hits > 0 ? " §e" + hits : "")))));
        }
        if (v.inShop()) return shop(v);
        return switch (v.state().view()) {
            case LIST -> list(v);
            case CATEGORY -> category();
            case EDIT -> edit(v);
        };
    }

    private static UiNode.Button collapse() {
        return new UiNode.Button("collapse", Component.literal("§7« collapse"));
    }

    private static UiNode.Panel title(String status, List<UiNode> body, boolean withCollapse) {
        List<UiNode> c = new ArrayList<>();
        if (withCollapse) c.add(collapse());
        c.add(UiNode.Line.of(status, ""));
        c.addAll(body);
        return new UiNode.Panel(Component.literal("§lSHOPPING"), c);
    }

    // ---- shop screen: the hit list

    private static UiNode shop(View v) {
        ShopVisit visit = v.visit();
        if (visit == null)
            return title(
                    "§7waiting for the stock",
                    List.of(UiNode.Line.of("§8Not a player shop, or its items have not arrived", "")),
                    true);
        int n = visit.hits().size();
        String status = n == 0 ? "§7no hits" : "§e" + n + " hit" + (n == 1 ? "" : "s");
        List<UiNode> c = new ArrayList<>();
        c.add(UiNode.Line.of(
                "§7" + v.owner() + "'s shop · " + visit.stock().size() + " items · "
                        + v.flags().size() + " flag" + (v.flags().size() == 1 ? "" : "s"),
                ""));
        if (n == 0) {
            c.add(UiNode.Line.of(
                    v.flags().isEmpty()
                            ? "§8No flags: set them in the inventory panel"
                            : "§8Nothing here matches your flags",
                    ""));
            return title(status, c, true);
        }
        int rows = ShopPanelLayout.hitRowsVisible(v.screenH(), n);
        v.state().clampScroll(n, rows);
        int from = v.state().scroll();
        for (int i = from; i < Math.min(n, from + rows); i++)
            c.add(hitRow(i, visit.hits().get(i)));
        if (n > rows)
            c.add(UiNode.Line.of("§8scroll for more (" + (from + 1) + "-" + (from + rows) + " of " + n + ")", ""));
        return title(status, c, true);
    }

    private static UiNode hitRow(int index, ShopHits.Hit h) {
        ShopItem it = h.item();
        String name = (it.count() > 1 ? "§7" + it.count() + "× " : "") + "§f" + it.name();
        String price = it.hasPrice() ? "§a" + String.format(Locale.ROOT, "%,d", it.price()) + "g" : "";
        String sub = h.flag().coloured("§8") + " · slot " + (h.slot() + 1);
        return new UiNode.Canvas("hit:" + index, ROW_W, 19, (p, w, hh, pt) -> {
            Component pc = Component.literal(price);
            int pw = price.isEmpty() ? 0 : p.width(pc);
            p.text(fit(p, name, w - pw - 6), 0, 1, CoreTokens.TEXT);
            if (pw > 0) p.text(pc, w - pw, 1, CoreTokens.TEXT);
            p.pushScale(0, 11, 0.7F);
            p.text(fit(p, sub, (int) (w / 0.7F)), 0, 11, CoreTokens.TEXT);
            p.popScale();
        });
    }

    // ---- inventory: flag list

    private static UiNode list(View v) {
        List<ShopFlag> flags = v.flags();
        List<UiNode> c = new ArrayList<>();
        c.add(UiNode.Line.of("§7Flagged items light up in a player's shop", ""));
        if (flags.isEmpty()) c.add(UiNode.Line.of("§8No flags yet", ""));
        for (int i = 0; i < flags.size(); i++) c.add(flagRow(i, flags.get(i)));
        c.add(new UiNode.Button("add", Component.literal("+ Add flag")));
        List<ShopMarker> ms = v.markers();
        if (!ms.isEmpty()) {
            c.add(new UiNode.Spacer(4));
            c.add(new UiNode.Grid(
                    2,
                    List.of(
                            UiNode.Line.of("§7FOUND IN SHOPS", ""),
                            new UiNode.Button("mclear", Component.literal("§cClear all")))));
            for (int i = 0; i < Math.min(ms.size(), ShopPanelLayout.MARK_MAX); i++) c.add(markerRow(i, ms.get(i)));
            if (ms.size() > ShopPanelLayout.MARK_MAX)
                c.add(UiNode.Line.of("§8+" + (ms.size() - ShopPanelLayout.MARK_MAX) + " more", ""));
        }
        return title("§7" + flags.size() + " flag" + (flags.size() == 1 ? "" : "s"), c, true);
    }

    private static UiNode flagRow(int index, ShopFlag f) {
        String label = f.coloured("§f");
        return new UiNode.Canvas("flag:" + index, ROW_W, LINE + 2, (p, w, h, pt) -> {
            p.fill(0, 0, w, h, CoreTokens.CHIP_IDLE);
            p.text(fit(p, label, w - X_W - 4), 2, 2, CoreTokens.TEXT);
            p.text(Component.literal("§c✕"), w - X_W + 3, 2, CoreTokens.TEXT);
        });
    }

    private static UiNode markerRow(int index, ShopMarker m) {
        return new UiNode.Canvas("mrow:" + index, ROW_W, ICON + 3, (p, w, h, pt) -> {
            p.fill(0, 0, w, h, CoreTokens.CHIP_IDLE);
            p.text(fit(p, "§f" + m.owner(), 52), 2, 3, CoreTokens.TEXT);
            for (int k = 0; k < Math.min(m.items().size(), 6); k++) {
                ItemStack st = ItemSnbt.decode(m.items().get(k));
                if (st.isEmpty()) continue;
                p.pushPose();
                p.translate(58 + k * 12, 1);
                p.scale(0.7F, 0.7F);
                p.stack(st, 0, 0);
                p.popPose();
            }
            p.text(Component.literal("§c✕"), w - X_W + 3, 3, CoreTokens.TEXT);
        });
    }

    // ---- inventory: category picker

    private static UiNode category() {
        List<UiNode> buttons = new ArrayList<>();
        for (ShopCatalog.Group g : ShopCatalog.tree())
            buttons.add(new UiNode.Button("cat:" + g.category().name(), Component.literal(g.category().label)));
        List<UiNode> c = new ArrayList<>();
        c.add(UiNode.Line.of("§7What kind of item?", ""));
        c.add(new UiNode.Grid(2, buttons));
        c.add(new UiNode.Button("back", Component.literal("Back")));
        return title("§7pick a category", c, false);
    }

    // ---- inventory: filter editor

    private static UiNode edit(View v) {
        ShopPanelState st = v.state();
        ShopFlagDraft draft = st.draft();
        ShopCatalog.Group grp = draft == null ? null : ShopCatalog.group(draft.category);
        String status = st.editIndex() >= 0 ? "§7edit flag" : "§7new flag";
        if (draft == null || grp == null)
            return title(status, List.of(new UiNode.Button("cancel", Component.literal("Cancel"))), false);
        List<UiNode> c = new ArrayList<>();
        c.add(UiNode.Line.of("§f" + draft.category.label, ""));
        if (!grp.tiers().isEmpty()) {
            c.add(heading("TIER"));
            List<UiNode> chips = new ArrayList<>();
            for (int t : grp.tiers())
                chips.add(chip("tier:" + t, "T" + t, draft.tiers().contains(t)));
            c.add(new UiNode.Grid(Math.min(6, chips.size()), chips));
        }
        if (!grp.rarities().isEmpty()) {
            c.add(heading("RARITY"));
            List<UiNode> chips = new ArrayList<>();
            for (ShopCatalog.Option o : grp.rarities())
                chips.add(chip("rar:" + o.id(), o.label(), draft.rarities().contains(o.id())));
            c.add(new UiNode.Grid(3, chips));
        }
        if (ShopKinds.hasGearKind(grp.category())) {
            c.add(heading("KIND"));
            List<UiNode> chips = new ArrayList<>();
            for (ShopCatalog.Option o : ShopKinds.GEAR)
                chips.add(chip("kind:" + o.id(), o.label(), draft.kinds().contains(o.id())));
            c.add(new UiNode.Grid(3, chips));
        }
        if (grp.variants()) {
            c.add(heading("MARKS"));
            List<UiNode> chips = new ArrayList<>();
            chips.add(chip("normal", "Normal", draft.variant() == ShopFlag.Variant.NORMAL));
            for (ShopMark m : ShopMark.values())
                chips.add(chip("mark:" + m.name(), m.label, draft.marks().contains(m)));
            c.add(new UiNode.Grid(3, chips));
            c.add(UiNode.Line.of("§7Min level §80 = any", ""));
            c.add(new UiNode.Field("minlvl", levelState(draft::minLevel, st::setMinLevel)));
            c.add(UiNode.Line.of("§7Max level §80 = any", ""));
            c.add(new UiNode.Field("maxlvl", levelState(draft::maxLevel, st::setMaxLevel)));
        }
        if (grp.category() == ShopCategory.FISH) {
            c.add(heading("FISH VARIANT"));
            List<UiNode> chips = new ArrayList<>();
            for (ShopFlag.FishVariant f : ShopFlag.FishVariant.values())
                chips.add(chip("fv:" + f.name(), f.label, draft.fishVariants().contains(f)));
            c.add(new UiNode.Grid(chips.size(), chips));
            c.add(heading("RAW OR COOKED"));
            List<UiNode> cook = new ArrayList<>();
            for (ShopFlag.Cooking k : ShopFlag.Cooking.values())
                cook.add(chip("ck:" + k.name(), k.label, draft.cooking() == k));
            c.add(new UiNode.Grid(cook.size(), cook));
        }
        if (!grp.subtypes().isEmpty()) subtypes(c, v, grp, draft);
        c.add(UiNode.Line.of("§7Max price §80 = no limit", ""));
        c.add(new UiNode.Field("price", intState(draft::maxPrice, st::setMaxPrice, ShopSettings.MAX_PRICE)));
        c.add(new UiNode.Grid(
                2,
                List.of(
                        new UiNode.Button("save", Component.literal("§aSave")),
                        new UiNode.Button("cancel", Component.literal("Cancel")))));
        return title(status, c, false);
    }

    private static void subtypes(List<UiNode> c, View v, ShopCatalog.Group grp, ShopFlagDraft draft) {
        ShopPanelState st = v.state();
        c.add(UiNode.Line.of(
                "§8" + grp.subtypeLabel().toUpperCase(Locale.ROOT)
                        + (draft.subtypes().isEmpty()
                                ? " §8(any)"
                                : " §e(" + draft.subtypes().size() + " picked)"),
                ""));
        if (!draft.subtypes().isEmpty()) c.add(new UiNode.Button("subclear", Component.literal("§7clear picks")));
        if (grp.subtypes().size() > ShopPanelLayout.SEARCH_FROM) c.add(new UiNode.Field("filter", filterState(st)));
        List<ShopCatalog.Option> list = ShopFlagDraft.filtered(grp.subtypes(), st.filter());
        int rows =
                Math.min(Math.min(SUB_ROWS_MAX, ShopPanelLayout.subRows(v.screenH(), grp)), Math.max(1, list.size()));
        st.clampScroll(list.size(), rows);
        int from = st.scroll();
        for (int i = from; i < Math.min(list.size(), from + rows); i++) {
            ShopCatalog.Option o = list.get(i);
            c.add(subRow(o, draft.subtypes().contains(o.id())));
        }
        if (list.isEmpty()) c.add(UiNode.Line.of("§8nothing matches", ""));
        else if (list.size() > rows)
            c.add(UiNode.Line.of("§8▲▼ " + (from + 1) + "-" + (from + rows) + " of " + list.size(), ""));
    }

    private static UiNode subRow(ShopCatalog.Option o, boolean on) {
        String label = (on ? "§f" : "§7") + o.label();
        return new UiNode.Canvas("sub:" + o.id(), ROW_W, LINE, (p, w, h, pt) -> {
            p.outline(0, 1, 8, 8, on ? CoreTokens.ACCENT : CoreTokens.OFF);
            if (on) p.fill(2, 3, 4, 4, CoreTokens.ACCENT);
            p.text(fit(p, label, w - 14), 12, 1, CoreTokens.TEXT);
        });
    }

    private static UiNode heading(String text) {
        return UiNode.Line.of("§8" + text, "");
    }

    private static UiNode chip(String key, String label, boolean on) {
        return new UiNode.Button(key, Component.literal((on ? "§a" : "§7") + label));
    }

    // ---------------------------------------------------------------- the boxes

    /** The subtype search: free text, at most 32 characters; a change scrolls the list to the top. */
    static UiNode.FieldState filterState(ShopPanelState st) {
        return new UiNode.FieldState() {
            @Override
            public String text() {
                return st.filter();
            }

            @Override
            public void set(String text) {
                st.setFilter(text.length() > 32 ? text.substring(0, 32) : text);
            }
        };
    }

    static UiNode.FieldState levelState(IntSupplier get, IntConsumer set) {
        return intState(get, set, MAX_LEVEL);
    }

    /** A digits-only box: leading zeros dropped, the value capped at {@code max}, empty meaning 0 (shown empty). */
    static UiNode.FieldState intState(IntSupplier get, IntConsumer set, int max) {
        return new UiNode.FieldState() {
            @Override
            public String text() {
                int v = get.getAsInt();
                return v == 0 ? "" : String.valueOf(v);
            }

            @Override
            public void set(String text) {
                set.accept(IntField.parse(IntField.digits(text), max));
            }
        };
    }

    // ---------------------------------------------------------------- input

    /** The panel action a click on {@code key} at canvas-local {@code x} means, or null for none. */
    static @Nullable String actionKey(String key, double x) {
        boolean onX = x >= ROW_W - X_W;
        if (key.startsWith("flag:")) return (onX ? "del:" : "edit:") + key.substring(5);
        if (key.startsWith("mrow:")) return onX ? "mdel:" + key.substring(5) : null;
        if (key.startsWith("hit:") || key.equals("filter") || key.equals("price") || key.endsWith("lvl")) return null;
        return key;
    }

    /** Button and row keys to the panel's actions, the wheel to the lists; both ignored once the module is switched off. */
    static UiInput input() {
        return new UiInput() {
            @Override
            public boolean click(String key, double x, double y, int button) {
                if (!ShoppingModule.enabled() || button != InputConstants.MOUSE_BUTTON_LEFT) return false;
                String k = actionKey(key, x);
                return k != null && ShoppingModule.press(k);
            }

            @Override
            public boolean scroll(String key, double x, double y, double amount) {
                if (!ShoppingModule.enabled()) return false;
                ShoppingModule.PANEL.wheel(amount);
                return true;
            }
        };
    }

    // ---------------------------------------------------------------- text

    /** {@code s} cut to {@code max} pixels with an ellipsis; a colour code is never left cut in two. */
    public static Component fit(com.drtheory.companion.api.v0.ui.Painter p, String s, int max) {
        if (p.width(Component.literal(s)) <= max) return Component.literal(s);
        String t = s;
        while (t.length() > 1 && p.width(Component.literal(t + "…")) > max) t = t.substring(0, t.length() - 1);
        if (t.endsWith("§")) t = t.substring(0, t.length() - 1);
        return Component.literal(Strip.strip(t).isEmpty() ? "…" : t + "…");
    }
}
