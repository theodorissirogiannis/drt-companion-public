package com.drtheory.companion.feature.shopping.model;

import com.drtheory.companion.feature.shopping.ShopCategory;
import com.drtheory.companion.feature.shopping.ShopMark;
import com.drtheory.companion.feature.shopping.markers.api.ShopFlag;
import com.drtheory.companion.feature.shopping.markers.api.ShopFlagDraft;
import java.util.List;

/**
 * What the Shopping panel is showing in the inventory (pure): the page (flag list, category picker, filter editor), the
 * flag being edited, the list scroll and the subtype filter text, and what a click on one of the panel's hit keys does.
 * The stores and the panel group are reached through {@link Env}, so the panel can be tested without a game.
 */
public final class ShopPanelState {

    /** The inventory panel's pages. */
    public enum View {
        LIST,
        CATEGORY,
        EDIT
    }

    /** What the panel's clicks change outside the panel. */
    public interface Env {
        List<ShopFlag> flags();

        void putFlag(int index, ShopFlag flag);

        void removeFlag(int index);

        void clearMarkers();

        void removeMarker(int index);

        /** Collapses or expands the panel of the inventory ({@code inShop} false) or of a shop screen. */
        void setCollapsed(boolean inShop, boolean collapsed);

        /** Collapses every other side panel (only one is open). */
        void collapseOthers();
    }

    /** What the screen has to do with its text fields after a click. */
    public enum Outcome {
        NONE,
        /** An edit started: empty the filter field and show the price field with the draft's price. */
        STARTED_EDIT,
        /** Back on the list: hide the fields. */
        TO_LIST
    }

    private View view = View.LIST;
    private ShopFlagDraft draft;
    private int editIndex = -1;
    private int scroll;
    private String filter = "";

    public View view() {
        return view;
    }

    /** The flag being edited, or null outside the editor. */
    public ShopFlagDraft draft() {
        return draft;
    }

    /** The edited flag's index in the list, -1 for a new one. */
    public int editIndex() {
        return editIndex;
    }

    public int scroll() {
        return scroll;
    }

    /** The subtype filter text. */
    public String filter() {
        return filter;
    }

    /** A new screen opened: back to the list, scrolled to the top (the draft and the filter text stay). */
    public void open() {
        view = View.LIST;
        scroll = 0;
    }

    /** One wheel notch of {@code dy} (up is positive) scrolls two rows, never above the top. */
    public void wheel(double dy) {
        scroll = Math.max(0, scroll - (int) Math.signum(dy) * 2);
    }

    /** Keeps the scroll inside a list of {@code total} rows of which {@code rows} are shown. */
    public void clampScroll(int total, int rows) {
        scroll = Math.max(0, Math.min(scroll, total - rows));
    }

    /** The search box changed. */
    public void setFilter(String text) {
        filter = text;
        scroll = 0;
    }

    /** The min-level box changed (ignored outside the editor). */
    public void setMinLevel(int v) {
        if (draft != null) draft.setMinLevel(v);
    }

    /** The max-level box changed (ignored outside the editor). */
    public void setMaxLevel(int v) {
        if (draft != null) draft.setMaxLevel(v);
    }

    /** The max-price box changed (ignored outside the editor). */
    public void setMaxPrice(int price) {
        if (draft != null) draft.setMaxPrice(price);
    }

    /** Runs the click on hit key {@code k}; {@code inShop} tells which panel's collapse state it touches. */
    public Outcome action(String k, boolean inShop, Env env) {
        if (k.equals("collapse")) env.setCollapsed(inShop, true);
        else if (k.equals("expand")) {
            env.setCollapsed(inShop, false);
            if (!inShop) env.collapseOthers(); // only one panel is open
        } else if (k.equals("add")) view = View.CATEGORY;
        else if (k.equals("mclear")) env.clearMarkers();
        else if (k.startsWith("mdel:")) env.removeMarker(Integer.parseInt(k.substring(5)));
        else if (k.equals("back") || k.equals("cancel")) return toList();
        else if (k.startsWith("cat:")) {
            ShopCategory c = ShopCategory.byName(k.substring(4));
            if (c != null) return startEdit(new ShopFlagDraft(c), -1);
        } else if (k.startsWith("edit:")) {
            int i = Integer.parseInt(k.substring(5));
            if (i < env.flags().size())
                return startEdit(ShopFlagDraft.of(env.flags().get(i)), i);
        } else if (k.startsWith("del:")) env.removeFlag(Integer.parseInt(k.substring(4)));
        else if (k.equals("save")) {
            env.putFlag(editIndex, draft.toFlag());
            return toList();
        } else if (draft == null) {
            // the rest edits the draft
        } else if (k.startsWith("tier:")) ShopFlagDraft.toggle(draft.tiers(), Integer.parseInt(k.substring(5)));
        else if (k.startsWith("rar:")) ShopFlagDraft.toggle(draft.rarities(), k.substring(4));
        else if (k.equals("normal")) draft.toggleNormal();
        else if (k.startsWith("mark:")) draft.toggleMark(ShopMark.valueOf(k.substring(5)));
        else if (k.startsWith("kind:")) ShopFlagDraft.toggle(draft.kinds(), k.substring(5));
        else if (k.startsWith("fv:"))
            ShopFlagDraft.toggle(draft.fishVariants(), ShopFlag.FishVariant.valueOf(k.substring(3)));
        else if (k.startsWith("ck:")) draft.setCooking(ShopFlag.Cooking.valueOf(k.substring(3)));
        else if (k.startsWith("sub:")) ShopFlagDraft.toggle(draft.subtypes(), k.substring(4));
        else if (k.equals("subclear")) draft.subtypes().clear();
        return Outcome.NONE;
    }

    private Outcome startEdit(ShopFlagDraft d, int index) {
        draft = d;
        editIndex = index;
        view = View.EDIT;
        scroll = 0;
        filter = "";
        return Outcome.STARTED_EDIT;
    }

    private Outcome toList() {
        view = View.LIST;
        draft = null;
        editIndex = -1;
        scroll = 0;
        return Outcome.TO_LIST;
    }
}
