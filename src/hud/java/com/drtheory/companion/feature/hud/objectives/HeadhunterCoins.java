package com.drtheory.companion.feature.hud.objectives;

import com.drtheory.companion.core.io.DataDirs;
import com.drtheory.companion.core.io.DataLayout;
import com.drtheory.companion.core.text.Strip;
import com.drtheory.companion.feature.hud.HudSettings;
import com.drtheory.companion.feature.hud.objectives.api.Headhunter.Coins;
import com.drtheory.companion.platform.session.PlayerState;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/**
 * The player's Headhunter coins and the guild's (3.1.2 H7). DR shows them only in the "Headhunter HQ Merchant" window, in the lore of its
 * "Headhunter Coins" item ("Yours: 10500", "Guild: 3000"); the mod reads them when that window is open and keeps them up to date from the
 * guild chat lines until the next reading:
 * <ul>
 *   <li>"&lt;TAG&gt; P completed the 'Kill Monsters' headhunter objective, resulting in 300 coins for themselves." adds to yours when P is the
 *       player, nothing otherwise;</li>
 *   <li>"... resulting in 3000 coins for the guild." adds to the guild's, whoever P is;</li>
 *   <li>"&lt;TAG&gt; P bought 2x Relic for 6000 of their headhunter coins." takes from yours when P is the player;</li>
 *   <li>"... of the guild's headhunter coins." takes from the guild's, whoever P is.</li>
 * </ul>
 * Nothing is counted before the window was read once (the lines are deltas). The balances are saved per character and per guild tag
 * ({@link HeadhunterStore}) and restored on join, so a relog keeps them; opening the window again replaces them with DR's own numbers.
 */
public final class HeadhunterCoins {

    private static final Pattern COMPLETED = Pattern.compile(
            "^<(\\w+)> (\\S+) completed the '.+' headhunter objective, resulting in ([\\d,]+) coins for (themselves|the guild)\\.$");
    private static final Pattern BOUGHT = Pattern.compile(
            "^<(\\w+)> (\\S+) bought \\d+x .+ for ([\\d,]+) of (their|the guild's) headhunter coins\\.$");
    private static final Pattern YOURS = Pattern.compile("^Yours: ([\\d,]+)$");
    private static final Pattern GUILD = Pattern.compile("^Guild: ([\\d,]+)$");
    static final String WINDOW = "Headhunter HQ Merchant";
    private static final String ITEM = "Headhunter Coins";

    /** The player's coins and each guild's pool, as last read or counted; {@code yours < 0} = never read. */
    private static HeadhunterStore.Entry state = new HeadhunterStore.Entry();

    private static Map<String, HeadhunterStore.Entry> all;
    private static String character = "";
    private static long lastRead;

    /** On disconnect: what is in memory is dropped; the file keeps the balances and the next join loads them again. */
    public static void reset() {
        state = new HeadhunterStore.Entry();
        all = null;
        character = "";
        lastRead = 0;
    }

    /** Loads this character's saved balances once per join (the key is {@link PlayerState#accountHash}, never the id). */
    private static void load(Minecraft mc) {
        if (!character.isEmpty() || mc.player == null) return;
        File dir = DataDirs.of(DataLayout.HUD);
        if (dir == null) return;
        character = PlayerState.characterKey(mc.player.getUUID());
        all = new TreeMap<>(HeadhunterStore.read(dir));
        HeadhunterStore.Entry e = all.get(character);
        state = e == null ? new HeadhunterStore.Entry() : e;
    }

    private static String guildKey() {
        String t = PlayerState.guild();
        return t == null ? "" : t.toLowerCase(Locale.ROOT);
    }

    /** The last known balances (the guild's is that of the player's current guild), null before the merchant window was read for them. */
    public static Coins coins() {
        Long g = state.guilds.get(guildKey());
        return state.yours < 0 || g == null ? null : new Coins(state.yours, g);
    }

    private static void set(Coins c) {
        state.yours = c.yours();
        state.guilds.put(guildKey(), c.guild());
        File dir = DataDirs.of(DataLayout.HUD);
        if (dir == null || all == null || character.isEmpty()) return;
        all.put(character, state);
        HeadhunterStore.write(dir, all);
    }

    /** The balances from the lore of the "Headhunter Coins" item (colour codes removed), or null when it has not both lines. */
    static Coins parseLore(List<String> lore) {
        long yours = -1, guild = -1;
        for (String l : lore) {
            String s = Strip.strip(l).trim();
            Matcher y = YOURS.matcher(s), g = GUILD.matcher(s);
            if (y.matches()) yours = number(y.group(1));
            else if (g.matches()) guild = number(g.group(1));
        }
        return yours < 0 || guild < 0 ? null : new Coins(yours, guild);
    }

    /**
     * What a guild chat line (colour codes removed) does to the balances: the new ones, or {@code c} itself when the line is not about coins or
     * is someone else's own money. {@code me} is the player's name, {@code tag} their guild's tag (null = unknown: any tag).
     */
    static Coins apply(Coins c, String clean, String me, String tag) {
        if (c == null || clean == null) return c;
        Matcher m = COMPLETED.matcher(clean.trim());
        if (m.matches() && tagOk(m.group(1), tag)) {
            long n = number(m.group(3));
            if (m.group(4).equals("the guild")) return new Coins(c.yours(), c.guild() + n);
            return mine(m.group(2), me) ? new Coins(c.yours() + n, c.guild()) : c;
        }
        m = BOUGHT.matcher(clean.trim());
        if (m.matches() && tagOk(m.group(1), tag)) {
            long n = number(m.group(3));
            if (m.group(4).equals("the guild's")) return new Coins(c.yours(), Math.max(0, c.guild() - n));
            return mine(m.group(2), me) ? new Coins(Math.max(0, c.yours() - n), c.guild()) : c;
        }
        return c;
    }

    private static boolean tagOk(String lineTag, String tag) {
        return tag == null || tag.isEmpty() || tag.equalsIgnoreCase(lineTag);
    }

    private static boolean mine(String name, String me) {
        return me != null && me.equalsIgnoreCase(name);
    }

    private static long number(String digits) {
        try {
            return Long.parseLong(digits.replace(",", ""));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** One chat line (colour codes removed). */
    public static void onChat(String clean) {
        Coins c = coins();
        if (c == null || !HudSettings.HEADHUNTER_COINS.get()) return;
        Minecraft mc = Minecraft.getInstance();
        String me = mc.player == null ? null : mc.player.getName().getString();
        Coins n = apply(c, clean, me, PlayerState.guild());
        if (!n.equals(c)) set(n);
    }

    /** Client tick: while the Headhunter HQ Merchant window is open (4 times a second) reads the coins item. */
    public static void tick(Minecraft mc) {
        if (!HudSettings.HEADHUNTER_COINS.get()) return;
        load(mc);
        if (!(mc.gui.screen() instanceof AbstractContainerScreen<?> scr)
                || !WINDOW.equals(Strip.strip(scr.getTitle().getString()).trim())) return;
        long now = System.currentTimeMillis();
        if (now - lastRead < 250L) return;
        lastRead = now;
        for (Slot s : scr.getMenu().slots) {
            ItemStack st = s.getItem();
            if (st.isEmpty()
                    || !ITEM.equals(Strip.strip(st.getHoverName().getString()).trim())) continue;
            ItemLore il = st.get(DataComponents.LORE);
            List<String> lore = new ArrayList<>();
            if (il != null) for (Component c : il.lines()) lore.add(c.getString());
            Coins read = parseLore(lore);
            if (read != null && !read.equals(coins())) set(read);
            return;
        }
    }

    /** The mod's own sample, for the Move HUD preview. */
    public static Coins sample() {
        return new Coins(1500, 3000);
    }

    private HeadhunterCoins() {}
}
