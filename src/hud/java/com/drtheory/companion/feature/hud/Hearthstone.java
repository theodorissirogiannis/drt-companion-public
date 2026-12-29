package com.drtheory.companion.feature.hud;

import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.core.config.GameState;
import com.drtheory.companion.core.text.Parse;
import com.drtheory.companion.core.text.Strip;
import com.drtheory.companion.platform.item.DrItem;
import com.drtheory.companion.platform.item.DrTags;
import com.drtheory.companion.ui.CoreTokens;
import com.drtheory.companion.ui.ScaledText;
import java.util.ArrayDeque;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/**
 * Hearthstone tracker + quick use. DR keeps the hearthstone as a menu item (dr:menu_item HEARTHSTONE, quartz) in the
 * 2×2 crafting grid of the player inventory; its lore ends with "Charges: 1/2". DR shows no recharge timer, so a
 * charge is counted back 5 minutes after it was spent. A charge counts as spent when the tooltip's "Charges: x/y" goes
 * down (DR's teleport chat lines aren't reliable since the 2026-11 update); the times are kept in the config, so the
 * countdown survives a relog. The cast itself ("Teleporting... 10s") is drawn as a filling bar (AbilityTimers).
 */
public final class Hearthstone {

    private static final Pattern CHARGES = Pattern.compile("Charges: (\\d+)/(\\d+)");
    private static ItemStack ICON;
    private static int charges = -1, max = -1;
    /** When each completed hearthstone teleport happened (oldest first) — a charge returns 5 min later. */
    private static final ArrayDeque<Long> SPENT = new ArrayDeque<>();

    private static long checkedAt = 0;

    /** Inventory-menu slot index of the hearthstone, or -1. */
    private static int slotIndex(Player p) {
        InventoryMenu menu = p.inventoryMenu;
        for (int i = 0; i < menu.slots.size(); i++) {
            ItemStack st = menu.slots.get(i).getItem();
            if (!st.isEmpty() && "HEARTHSTONE".equals(DrItem.str(st, DrTags.MENU_ITEM))) return i;
        }
        return -1;
    }

    /** DR shows no timer: a charge comes back 5 minutes after the teleport that used it (user). */
    static final long RECHARGE_MS = 5 * 60 * 1000L;

    // ---- cast ("Teleport: Hearthstone", "Teleporting... 10s" … "1s", arrival / "Teleport cancelled.")
    private static String castName;
    private static long castStart, castEnd;

    /** The name of the cast in progress. */
    public static String castName() {
        return castName;
    }

    /** When the cast in progress ends (ms). */
    public static long castEnd() {
        return castEnd;
    }

    private static boolean casting;

    /**
     * On disconnect: a cast in progress is over and the charges and destination are read again from the item. The
     * spent-charge times stay: they are persisted in the config and a charge comes back 5 minutes later whatever world
     * you are in.
     */
    public static void reset() {
        casting = false;
        castName = null;
        castStart = 0;
        castEnd = 0;
        charges = -1;
        max = -1;
        checkedAt = 0;
        destination = null;
    }

    public static void castStart(String what) {
        castName = what;
        castStart = System.currentTimeMillis();
        castEnd = castStart + 10000L;
        casting = true;
    }

    /** "Teleporting... Ns": re-sync the end time (the first line gives the cast length). */
    public static void castTick(int secs) {
        long now = System.currentTimeMillis();
        if (!casting) {
            castName = "Teleport";
            castStart = now;
            casting = true;
            castEnd = now + secs * 1000L;
        }
        long end = now + secs * 1000L;
        if (Math.abs(end - castEnd) > 700L) castEnd = end;
    }

    public static void castCancel() {
        casting = false;
    }

    /** 0..1 cast progress, or -1 when not casting. A cast that ran its full time counts as a teleport. */
    public static float castProgress(long now) {
        if (!casting) return -1;
        if (now >= castEnd + 800L) {
            casting = false; // the spent charge itself is seen in the tooltip (refresh)
            return -1;
        }
        return Math.max(0, Math.min(1, (now - castStart) / (float) Math.max(1, castEnd - castStart)));
    }

    /** Client tick: finishes a cast even when no bar is drawn. */
    public static void tick() {
        castProgress(System.currentTimeMillis());
    }

    private static boolean loaded;

    /** Spent-charge times from the config (written whenever they change). */
    private static void load(long now) {
        if (loaded) return;
        loaded = true;
        for (String v : GameState.hearth().getString("spent", "").split(",")) {
            Parse.longOf(v.trim()).stream().filter(t -> now - t <= RECHARGE_MS).forEach(SPENT::addLast);
        }
    }

    private static void save() {
        StringBuilder b = new StringBuilder();
        for (long t : SPENT) b.append(b.length() > 0 ? "," : "").append(t);
        if (!b.toString().equals(GameState.hearth().getString("spent", "")))
            GameState.hearth().setString("spent", b.toString());
    }

    private static void refresh(Player p) {
        long now = System.currentTimeMillis();
        if (now - checkedAt < 500) return;
        checkedAt = now;
        load(now);
        int before = SPENT.size();
        while (!SPENT.isEmpty() && now - SPENT.peekFirst() > RECHARGE_MS) SPENT.pollFirst();
        int last = charges;
        int i = slotIndex(p);
        if (i < 0) {
            charges = -1;
            return;
        }
        ItemStack st = p.inventoryMenu.slots.get(i).getItem();
        if (ICON == null) ICON = st.copy();
        ItemLore lore = st.get(DataComponents.LORE);
        if (lore == null) return;
        for (Component l : lore.lines()) {
            String line = l.getString();
            Matcher t = DESTINATION.matcher(line);
            if (t.find()) destination = t.group(1).trim();
            Matcher m = CHARGES.matcher(line);
            if (!m.find()) continue;
            charges = Integer.parseInt(m.group(1));
            max = Integer.parseInt(m.group(2));
            if (charges >= max) SPENT.clear();
            // A charge was spent (count went down): it comes back 5 minutes from now.
            else if (last >= 0 && charges < last)
                for (int k = charges; k < last && SPENT.size() < max - charges; k++) SPENT.addLast(now);
            // More recorded than missing (a charge came back early): drop the oldest.
            while (SPENT.size() > max - charges) SPENT.pollFirst();
        }
        if (SPENT.size() != before || charges >= max) save();
    }

    /** "Left-Click: Teleport to Cyrennica" — the location the hearthstone is set to (Right-Click changes it). */
    private static final Pattern DESTINATION = Pattern.compile("Teleport to (.+)$");

    private static String destination;

    /** Draws "Hearth 1/2 · 12:34" over "Cyrennica" at (x, y); returns the x after it. */
    static int render(Painter g, Minecraft mc, Player p, int x, int y) {
        refresh(p);
        if (charges < 0 && !HudView.editing()) return x;
        int c = charges < 0 ? 2 : charges, mx = charges < 0 ? 2 : max;
        if (ICON != null) ScaledText.icon(g, ICON, x, y, 0.75F);
        String dest = destination != null ? destination : HudView.editing() ? "Cyrennica" : "";
        GearHud.text(g, "§7Hearth " + (c > 0 ? "§a" : "§c") + c + "§7/" + mx, x + 15, y, HudTokens.GREY_TEXT);
        String v = "§f" + dest + next(c, mx);
        GearHud.text(g, v, x + 15, y + 6, CoreTokens.WHITE);
        int w = Math.max(mc.font.width(("Hearth " + c + "/" + mx)), mc.font.width(Strip.strip(v)));
        return x + 15 + (int) Math.ceil(w * 0.6F) + 8;
    }

    /** " · 4:12" until the next charge (5 min after the oldest teleport), " · ?" after a relog, "" when full. */
    private static String next(int c, int mx) {
        if (c >= mx) return "";
        Long spent = SPENT.peekFirst();
        if (spent == null) return " \u00a78\u00b7 \u00a77?";
        long left = Math.max(0, spent + RECHARGE_MS - System.currentTimeMillis()) / 1000L;
        return " \u00a78\u00b7 \u00a7f" + (left / 60) + ":" + String.format(Locale.ROOT, "%02d", left % 60);
    }

    private Hearthstone() {}
}
