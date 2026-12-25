package com.drtheory.companion.feature.hud.refinery;

import com.drtheory.companion.core.config.GameState;
import com.drtheory.companion.core.io.Lang;
import com.drtheory.companion.feature.hud.refinery.model.BakeryTimer;
import com.drtheory.companion.feature.hud.refinery.model.OrbTimers;
import com.drtheory.companion.feature.hud.refinery.model.OreRates;
import com.drtheory.companion.feature.hud.refinery.model.RefineryLines;
import com.drtheory.companion.feature.hud.refinery.model.RefineryText;
import com.drtheory.companion.feature.hud.refinery.model.RefineryText.ChatNote;
import com.drtheory.companion.feature.hud.refinery.model.RefineryText.Kind;
import com.drtheory.companion.feature.hud.refinery.model.RefineryText.OrbItem;
import com.drtheory.companion.feature.hud.refinery.model.RefineryText.OreRow;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/**
 * The guild village's refinery: everyone's divinity / reforge orb refinements and the stored ore, from the "Village Refinery"
 * screen (read while it is open) and the guild chat lines about it. The state is {@code state/refinery.json}; {@code model} holds the
 * rules, this class only reads the game and tells the player.
 */
public final class Refinery {

    static final String TITLE = "Village Refinery";

    private static int ticks;

    /** The orb timers, over the state file. */
    public static OrbTimers orbs() {
        return new OrbTimers(GameState.refinery());
    }

    private static final OreRates ORES = new OreRates(GameState.refinery());

    private static final BakeryTimer BAKERY = new BakeryTimer(GameState.refinery());

    /** The bakery's restock timer. */
    public static BakeryTimer bakery() {
        return BAKERY;
    }

    /** The ore store and rates. */
    public static OreRates ores() {
        return ORES;
    }

    static String me(Minecraft mc) {
        return mc.player == null ? "" : mc.player.getName().getString();
    }

    /** Whether the open screen is the Village Refinery. */
    static boolean open(Minecraft mc) {
        return titled(mc, TITLE);
    }

    private static boolean titled(Minecraft mc, String title) {
        Screen s = mc.gui.screen();
        return s instanceof AbstractContainerScreen<?>
                && s.getTitle().getString().contains(title);
    }

    /** The bakery merchant's screen: the restock time of its stock item, or none (the timer is cleared). */
    private static void readBakery(Minecraft mc, AbstractContainerScreen<?> cs, long now) {
        long ms = -1;
        boolean any = false;
        for (Slot slot : cs.getMenu().slots) {
            if (slot.container == mc.player.getInventory() || !slot.hasItem()) continue;
            any = true;
            long m = BakeryTimer.restockMs(lore(slot.getItem()));
            if (m > 0) ms = m;
        }
        if (any) BAKERY.onScreen(ms, now); // an empty menu is still loading
    }

    /** Client tick: reads the screen twice a second while it is open; once a second moves finished timers on and says so. */
    public static void tick(Minecraft mc) {
        if (mc.player == null) return;
        ticks++;
        long now = System.currentTimeMillis();
        if (ticks % 10 == 0 && open(mc)) read(mc, (AbstractContainerScreen<?>) mc.gui.screen(), now);
        if (ticks % 10 == 0 && titled(mc, BakeryTimer.TITLE))
            readBakery(mc, (AbstractContainerScreen<?>) mc.gui.screen(), now);
        if (ticks % 20 == 0) for (Kind k : orbs().tick(now, me(mc))) say(mc, k);
    }

    private static void say(Minecraft mc, Kind k) {
        if (!RefinerySettings.CHAT.get()) return;
        mc.gui
                .hud
                .getChat()
                .addServerSystemMessage(
                        Component.literal(Lang.get("drtcompanion.refinery.chat.ready", RefineryLines.orbName(k)))
                                .withStyle(ChatFormatting.GOLD));
    }

    private static void read(Minecraft mc, AbstractContainerScreen<?> cs, long now) {
        String me = me(mc);
        OrbTimers orbs = orbs();
        for (Slot slot : cs.getMenu().slots) {
            if (slot.container == mc.player.getInventory() || !slot.hasItem()) continue;
            ItemStack st = slot.getItem();
            String name = st.getHoverName().getString();
            List<String> lore = lore(st);
            OrbItem orb = RefineryText.orb(name, lore);
            if (orb != null) {
                orbs.onScreen(orb, me, now);
                continue;
            }
            int cycle = RefineryText.cycleSeconds(name, lore);
            if (cycle > 0) ORES.cycleSeconds(cycle);
        }
        // The cycle length first (an ore row is judged by it), then the ore rows.
        for (Slot slot : cs.getMenu().slots) {
            if (slot.container == mc.player.getInventory() || !slot.hasItem()) continue;
            ItemStack st = slot.getItem();
            OreRow row = RefineryText.ore(st.getHoverName().getString(), lore(st));
            if (row != null) ORES.observe(row.ore(), row.stored(), row.max(), now);
        }
    }

    private static List<String> lore(ItemStack st) {
        ItemLore l = st.get(DataComponents.LORE);
        return l == null
                ? List.of()
                : l.lines().stream().map(Component::getString).toList();
    }

    /** A click in a container: on the refinery's screen it may move ore, so the running measurement starts over. */
    public static void onClick() {
        Minecraft mc = Minecraft.getInstance();
        if (open(mc)) ORES.touchAll();
    }

    /** A system / chat line (clean text). */
    public static void onChat(String clean) {
        ChatNote n = RefineryText.chat(clean);
        if (n == null) return;
        Minecraft mc = Minecraft.getInstance();
        long now = System.currentTimeMillis();
        switch (n.type()) {
            case STARTED -> orbs().onStarted(n.kind(), n.who(), now);
            case CLAIMED -> orbs().onClaimed(n.kind());
            case ORE_DEPOSITED, ORE_WITHDREW -> ORES.touch(n.ore());
        }
    }

    private Refinery() {}
}
