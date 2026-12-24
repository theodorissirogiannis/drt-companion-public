package com.drtheory.companion.feature.hud;

import com.drtheory.companion.api.v0.HudPhase;
import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.api.v0.ui.UiContribution;
import com.drtheory.companion.api.v0.ui.UiNode;
import com.drtheory.companion.api.v0.ui.UiSurface;
import com.drtheory.companion.core.config.GameState;
import com.drtheory.companion.core.diag.ChannelRow;
import com.drtheory.companion.core.diag.Channels;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.core.text.Parse;
import com.drtheory.companion.platform.item.DrItem;
import com.drtheory.companion.platform.item.DrTags;
import com.drtheory.companion.platform.session.Session;
import com.drtheory.companion.ui.CoreTokens;
import com.drtheory.companion.ui.ScaledText;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomModelData;

/**
 * Crossbow bolts, like the potion charges: "Bolts 2/3" in a panel next to hotbar slot 9 (under the potions, right of
 * the 8–9 pair).
 * DR fires only the crossbow in your off hand ("Wear your crossbow in your off hand to fire it."), so that is the one
 * shown; without one there, the one you hold, else the last one seen (by name), else the first in the hotbar.
 * Bolts, from what DR puts on the item (2026-11-29, off-hand snapshots + the user's slot screenshots):
 *  - charged: custom_model_data strings ["loaded"], stack count = bolts left (3, 2, 1 — vanilla hides a count of 1);
 *    max_stack_size = the magazine when it is above 1.
 *  - not charged: no marker, a plain count of 1 → 0 bolts (it looks the same as "1 left" in the slot).
 * The magazine differs per crossbow (Arbalest 3; a Light Crossbow 1 — "fully charged without 2 or 3"), so it is
 * learned per crossbow name whenever one is seen charged (state/crossbows.json), guessed 3 for an Arbalest and 1
 * otherwise until then. Earlier versions assumed a magazine of 3 for every crossbow and / or read the bare count.
 * With debug capture on, every change of the off-hand item goes to debug/hud.jsonl (`crossbow` rows: "dr|…" DR's
 * crossbow, "other|id|count|loaded|max|components" anything else, "empty").
 */
public final class CrossbowHud {

    /** The last DR-tagged crossbow seen in the off hand (its name keys the magazine). */
    private static ItemStack lastReal = ItemStack.EMPTY;

    /** On disconnect: the crossbow last seen is forgotten (the learned magazines stay in the config). */
    public static void reset() {
        lastReal = ItemStack.EMPTY;
        lastLogged = "";
    }

    private static boolean isCrossbow(ItemStack st) {
        return !st.isEmpty() && "CROSSBOW".equals(DrItem.str(st, DrTags.TYPE));
    }

    /** Any crossbow item: DR's own (dr:type CROSSBOW) or a plain minecraft:crossbow without DR data. */
    public static boolean isCrossbowItem(ItemStack st) {
        return anyCrossbow(st);
    }

    private static boolean anyCrossbow(ItemStack st) {
        return !st.isEmpty() && (isCrossbow(st) || st.is(Items.CROSSBOW));
    }

    private static String key(ItemStack st) {
        return st.getHoverName().getString();
    }

    /**
     * The off-hand crossbow — the only one DR fires. The off hand holds DR's tagged item only ~50 ms around each
     * update and otherwise a crossbow without DR's dr:type, which the slot still draws with its count. So: whatever
     * crossbow is in the off hand, never another slot; empty off hand = no panel.
     */
    static ItemStack crossbow(Player p) {
        ItemStack off = p.getOffhandItem();
        if (!anyCrossbow(off)) return ItemStack.EMPTY;
        if (isCrossbow(off)) {
            lastReal = off.copyWithCount(1);
        }
        return off;
    }

    /** DR's "charged" marker on a crossbow (custom_model_data strings). */
    static boolean loaded(ItemStack st) {
        CustomModelData cmd = st.get(DataComponents.CUSTOM_MODEL_DATA);
        return cmd != null && cmd.strings().contains("loaded");
    }

    private static final Map<String, Integer> MAGAZINE = new HashMap<>();
    private static boolean magLoaded = false;

    /** Magazine size of this crossbow: learned while charged, else remembered, else 3 for an Arbalest / 1 otherwise. */
    static int magazine(ItemStack st, boolean charged) {
        if (!magLoaded) {
            magLoaded = true;
            for (String e : GameState.crossbows().getString("byName", "").split(";")) {
                int i = e.lastIndexOf('=');
                if (i > 0) Parse.intOf(e.substring(i + 1)).ifPresent(n -> MAGAZINE.put(e.substring(0, i), n));
            }
        }
        String k = key(st);
        if (charged) {
            int mag = Math.max(st.getCount(), st.getMaxStackSize());
            Integer old = MAGAZINE.get(k);
            if (old == null || mag > old) {
                MAGAZINE.put(k, mag);
                StringBuilder b = new StringBuilder();
                for (Map.Entry<String, Integer> e : MAGAZINE.entrySet())
                    b.append(b.length() > 0 ? ";" : "")
                            .append(e.getKey())
                            .append('=')
                            .append(e.getValue());
                GameState.crossbows().setString("byName", b.toString());
            }
            return MAGAZINE.get(k);
        }
        Integer m = MAGAZINE.get(k);
        return m != null ? m : k.contains("Arbalest") ? 3 : 1;
    }

    /**
     * {left, max}: the stack count while charged ("loaded" marker) or whenever it is above 1 (only bolts make a crossbow
     * stack), else 0; max = the magazine of this crossbow — for an untagged off-hand copy, of the last DR crossbow seen.
     */
    static int[] bolts(ItemStack st) {
        boolean dr = isCrossbow(st), charged = loaded(st) || st.getCount() > 1;
        int mag = magazine(dr || lastReal.isEmpty() ? st : lastReal, charged && dr);
        if (charged && st.getCount() > mag) mag = st.getCount();
        return new int[] {charged ? st.getCount() : 0, mag};
    }

    private static String lastLogged = "";

    /** Debug capture: the off-hand crossbow's raw state whenever it changes. */
    private static void debugLog(Player p) {
        if (!Channels.EVENTS.on()) return;
        ItemStack off = p.getOffhandItem();
        String state;
        if (isCrossbow(off))
            state = "dr|" + key(off) + "|" + off.getCount() + "|" + loaded(off) + "|" + off.getMaxStackSize();
        else if (off.isEmpty()) state = "empty";
        else
            state = "other|" + BuiltInRegistries.ITEM.getKey(off.getItem()) + "|" + off.getCount() + "|" + loaded(off)
                    + "|" + off.getMaxStackSize() + "|" + off.getComponentsPatch();
        if (state.equals(lastLogged)) return;
        lastLogged = state;
        Channels.EVENTS.write(new ChannelRow.Hud(Session.baseRow("crossbow").put("offhand", state)));
    }

    /** The element's layout key and contribution id. */
    static final Id ID = Id.of("hud", "crossbow");

    private static final int W = 54;

    /** The bolt counter under the potion tracker's row, right of the 8-9 slot pair ({@link SlotPairs}). */
    static UiContribution contribution() {
        return UiContribution.of(
                        ID,
                        UiSurface.OVERLAY,
                        SlotPairs.beside(SlotPairs.ID_89, ActionBar.BIG + 4),
                        52,
                        CrossbowHud::model)
                .visibleWhen(HudSettings.CROSSBOW_HUD)
                .inPhase(HudPhase.PANELS);
    }

    private static UiNode model() {
        Minecraft mc = Minecraft.getInstance();
        Player p = mc.player;
        if (p == null || p.isSpectator()) return null;
        debugLog(p);
        ItemStack cb = crossbow(p);
        if (cb.isEmpty() && !HudView.editing()) return null;
        int[] b = cb.isEmpty() ? new int[] {3, 3} : bolts(cb);
        if (!cb.isEmpty() && !isCrossbow(cb) && !lastReal.isEmpty()) cb = lastReal; // icon of the real one
        ItemStack shown = cb;
        return new UiNode.Canvas("crossbow", W, ActionBar.BIG, (g, w, h, pt) -> draw(g, shown, b));
    }

    private static void draw(Painter g, ItemStack cb, int[] b) {
        g.fill(0, 0, W, ActionBar.BIG, HudTokens.PANEL_LIGHT);
        ScaledText.icon(g, cb.isEmpty() ? new ItemStack(Items.CROSSBOW) : cb, 2, 3, 1F);
        GearHud.text(g, "§7Bolts", 20, 4, HudTokens.GREY_TEXT);
        String v = b == null ? "§7?" : (b[0] > 0 ? "§a" : "§c") + b[0] + "§7/" + b[1];
        GearHud.text(g, v, 20, 12, CoreTokens.WHITE);
    }

    private CrossbowHud() {}
}
