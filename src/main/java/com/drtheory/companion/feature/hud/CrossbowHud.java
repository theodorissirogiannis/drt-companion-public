package com.drtheory.companion.feature.hud;

import com.drtheory.companion.core.config.GameState;
import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.core.text.Parse;
import com.drtheory.companion.feature.debug.DebugLogger;
import com.drtheory.companion.feature.debug.DebugStreams;
import com.drtheory.companion.feature.debug.DebugStreams.Stream;
import com.drtheory.companion.platform.item.DrItem;
import com.drtheory.companion.platform.item.DrTags;
import com.drtheory.companion.platform.session.Session;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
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
        if (!DebugStreams.on(Stream.EVENTS)) return;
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
        DebugLogger.hud(Session.baseRow("crossbow").put("offhand", state));
    }

    public static void render(GuiGraphicsExtractor g, DeltaTracker dt) {
        Minecraft mc = Minecraft.getInstance();
        Player p = mc.player;
        if (!Settings.CROSSBOW_HUD.get() || p == null || p.isSpectator() || HudPos.hiddenByScreen(mc)) return;
        debugLog(p);
        ItemStack cb = crossbow(p);
        if (cb.isEmpty() && !HudPos.editing()) return;
        int[] b = cb.isEmpty() ? new int[] {3, 3} : bolts(cb);
        if (!cb.isEmpty() && !isCrossbow(cb) && !lastReal.isEmpty()) cb = lastReal; // icon of the real one
        int[] at = ActionBar.slot8(g);
        int x = at[0], y = at[1] + ActionBar.BIG + 4;
        HudPos.push(g, "crossbow");
        g.fill(x, y, x + 54, y + ActionBar.BIG, 0x60101318);
        StatPanel.icon(g, cb.isEmpty() ? new ItemStack(Items.CROSSBOW) : cb, x + 2, y + 3, 1F);
        GearHud.text(g, mc, "§7Bolts", x + 20, y + 4, 0xFFAAAAAA);
        String v = b == null ? "§7?" : (b[0] > 0 ? "§a" : "§c") + b[0] + "§7/" + b[1];
        GearHud.text(g, mc, v, x + 20, y + 12, 0xFFFFFFFF);
        HudPos.pop(g);
        HudPos.bounds("crossbow", x, y, 54, ActionBar.BIG);
    }

    private CrossbowHud() {}
}
