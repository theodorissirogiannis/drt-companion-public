package com.drtheory.companion.platform.session;

import com.drtheory.companion.core.config.GameState;
import com.drtheory.companion.core.domain.Shard;
import com.drtheory.companion.core.io.Lang;
import com.drtheory.companion.core.text.ItemName;
import com.drtheory.companion.core.text.Strip;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/**
 * Player state the HUD shows that the client can't read directly, kept from chat (ChatEvents → here) and remembered
 * in the config so it survives a relog:
 *  - alignment: "* YOU ARE NOW NEUTRAL *" / "PvP Alignment: Neutral" (Lawful / Neutral / Chaotic)
 *  - trinkets: worn in the trinket box, announced as "None -> Amulet of Health" / "Holy Ring -> None"; the buff comes
 *    from the item's tooltip ("HP: 4%"), remembered whenever a TRINKET passes through the inventory
 *  - beacon buffs: "Beacon Buff: +16% vs. MONSTERS (2m)"
 */
public final class PlayerState {

    private static final Pattern STAT_LINE = Pattern.compile("^[A-Z][A-Z .']+: ?[+-]?[\\d.]+%?.*$");

    private static final Pattern RING_WORD = Pattern.compile(".*\\bring\\b.*");

    // ------------------------------------------------------------------ guild

    private static volatile String guild;

    /** The player's guild tag, read from the tab header; null until it is seen (and after a disconnect). */
    public static String guild() {
        return guild;
    }

    /** Remembers the guild tag read from the tab header. */
    public static void setGuild(String tag) {
        guild = tag;
    }

    /** Forgets the guild tag (disconnect). */
    public static void resetGuild() {
        guild = null;
    }

    // ------------------------------------------------------------------ shard

    private static volatile Shard shard;

    /** The shard the tab header names, null until it is seen (and after a disconnect). */
    public static Shard shard() {
        return shard;
    }

    /** The kind of the current shard (UNKNOWN until it is seen): picks the character's key. */
    public static Shard.Kind shardKind() {
        Shard s = shard;
        return s == null ? Shard.Kind.UNKNOWN : s.kind();
    }

    /** Remembers the shard read from the tab header. */
    public static void setShard(Shard s) {
        shard = s;
    }

    /** Forgets the shard (disconnect). */
    public static void resetShard() {
        shard = null;
    }

    /** The key of the current character's saved files (see {@link Identity#characterKey}). */
    public static String characterKey(UUID id) {
        return Identity.characterKey(id, shardKind());
    }

    // ------------------------------------------------------------------ alignment

    public static String alignment() {
        String a = GameState.player().getString("alignment", "");
        return a.isEmpty() ? null : a;
    }

    public static void setAlignment(String a) {
        String v = a.charAt(0) + a.substring(1).toLowerCase(Locale.ROOT);
        GameState.player().setString("alignment", v);
    }

    /** DR colours: Lawful white, Neutral yellow, Chaotic red. */
    public static String alignmentColour(String a) {
        return "Chaotic".equals(a) ? "§c" : "Neutral".equals(a) ? "§e" : "§f";
    }

    // ------------------------------------------------------------------ trinkets

    public static final List<String> TRINKET_KINDS = List.of("amulet", "ring", "gloves", "lure", "relic");

    /** amulet / ring / gloves / lure from the item name, or null. */
    public static String trinketKind(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        if (n.contains("amulet")) return "amulet";
        if (RING_WORD.matcher(n).matches()) return "ring";
        if (n.contains("glove")) return "gloves";
        if (n.contains("lure")) return "lure";
        if (n.contains("relic")) return "relic";
        return null;
    }

    /** "None -> Holy Ring" / "Amulet of Health -> None". */
    public static boolean onEquipLine(String from, String to) {
        String kind = trinketKind(!"None".equals(to) ? to : from);
        if (kind == null) return false;
        GameState.trinkets().setString(kind, "None".equals(to) ? "" : to);
        return true;
    }

    private static final Pattern EMPTY_SLOT =
            Pattern.compile("^This slot is empty\\. Only (ring|amulet|glove|lure|relic)s? may be placed inside\\.$");

    /** "This slot is empty. Only rings may be placed inside." (clicking an empty trinket-box slot): nothing worn there. */
    public static boolean onEmptySlotLine(String clean) {
        Matcher m = EMPTY_SLOT.matcher(clean.trim());
        if (!m.matches()) return false;
        clear(m.group(1).equals("glove") ? "gloves" : m.group(1));
        return true;
    }

    /** What the player is told after the trinkets were cleared: the box is the one source that fills them again. */
    public static final String REFRESH_HINT = Lang.get("drtcompanion.menu.refreshHint");

    /** The key in {@code state/player.json} of the one-way hash of the account the stored trinkets belong to. */
    private static final String ACCOUNT_KEY = "accountHash";

    private static String checkedAccount = "";

    /** Level progress from the last "+ N EXP … [x/X]" chat line (0 = not seen yet). */
    private static long xpCur, xpMax;

    /** Level progress from the last "+ N EXP" line: current XP. */
    public static long xpCur() {
        return xpCur;
    }

    /** Level progress: XP needed for the level. */
    public static long xpMax() {
        return xpMax;
    }

    public static void setXp(long cur, long max) {
        xpCur = cur;
        xpMax = max;
    }

    /** On disconnect: the level progress is forgotten (the next character sends its own). */
    public static void resetXp() {
        xpCur = 0;
        xpMax = 0;
    }

    /**
     * Forgets every worn trinket (the Settings button, and a new account): the five slots go back to empty and the HUD shows none until the
     * Trinket Box (or DR's equip lines) tells which are worn. The remembered buff texts stay: they are keyed by item name, not by account.
     *
     * @return whether any slot held a trinket
     */
    public static boolean clearTrinkets() {
        boolean any = false;
        for (String kind : TRINKET_KINDS)
            if (!GameState.trinkets().getString(kind, "").isEmpty()) {
                GameState.trinkets().setString(kind, "");
                any = true;
            }
        return any;
    }

    /** Whether the stored account differs from the current one; nothing stored (the first launch of this version) is not a change. */
    static boolean accountChanged(String stored, String current) {
        return !stored.isEmpty() && !stored.equals(current);
    }

    /**
     * Called every scan with the player's id: remembers the account the trinkets belong to, and clears them when it is not the one seen last (the
     * config is global, not per character, so another account's trinkets would show).
     *
     * @return true when the trinkets were just cleared for a new account (the caller shows {@link #REFRESH_HINT})
     */
    public static boolean checkAccount(UUID id) {
        String now = characterKey(id);
        if (now.equals(checkedAccount)) return false;
        checkedAccount = now;
        String stored = GameState.player().getString(ACCOUNT_KEY, "");
        if (stored.equals(now)) return false;
        GameState.player().setString(ACCOUNT_KEY, now);
        if (!accountChanged(stored, now)) return false;
        clearTrinkets();
        return true;
    }

    /** On disconnect: the next player is checked again. */
    public static void forgetAccountCheck() {
        checkedAccount = "";
    }

    private static void clear(String kind) {
        if (!GameState.trinkets().getString(kind, "").isEmpty())
            GameState.trinkets().setString(kind, "");
    }

    /** Trinket-box slots in DR's order (2026-11): ring, amulet, glove, lure, relic. */
    private static final String[] BOX_KINDS = {"ring", "amulet", "gloves", "lure", "relic"};

    /**
     * The open "Trinket Box" is the truth: "Empty Ring Slot" clears the ring, anything else in slots 0–4 is what is worn
     * (its tooltip buff remembered too). Called twice a second.
     */
    public static void syncTrinketBox(Minecraft mc) {
        if (!(mc.gui.screen() instanceof AbstractContainerScreen<?> scr)) return;
        if (!"Trinket Box".equals(scr.getTitle().getString().trim())) return;
        var slots = scr.getMenu().slots;
        for (int i = 0; i < BOX_KINDS.length && i < slots.size(); i++) {
            ItemStack st = slots.get(i).getItem();
            String name = st.isEmpty()
                    ? ""
                    : Strip.strip(st.getHoverName().getString()).trim();
            if (name.isEmpty() || EMPTY_SLOT.matcher(name).matches()) {
                clear(BOX_KINDS[i]);
                continue;
            }
            if (!name.equals(GameState.trinkets().getString(BOX_KINDS[i], "")))
                GameState.trinkets().setString(BOX_KINDS[i], name);
            List<String> lore = new ArrayList<>();
            ItemLore il = st.get(DataComponents.LORE);
            if (il != null) for (Component c : il.lines()) lore.add(c.getString());
            seenTrinket(name, st, lore);
        }
    }

    public static String equipped(String kind) {
        String v = GameState.trinkets().getString(kind, "");
        return v.isEmpty() ? null : v;
    }

    /** A TRINKET seen in the inventory / a container: remember its buff line and icon by name. */
    public static void seenTrinket(String name, ItemStack stack, List<String> loreClean) {
        // "HP: 4%" / "DPS: +3%" — or, for relics, a sentence ("27% increased chance to spawn a Mystic Realmbinder"):
        // the first lore line before the rarity / blank line.
        String buff = null;
        for (String l : loreClean) {
            String s = l.trim();
            if (STAT_LINE.matcher(s).matches()) {
                buff = s;
                break;
            }
        }
        if (buff == null) {
            for (String l : loreClean) {
                String s = l.trim();
                if (s.isEmpty() || ItemName.isRarityWord(s)) break;
                buff = s;
                break;
            }
        }
        if (buff != null && !buff.equals(GameState.trinketBuffs().getString(name, "")))
            GameState.trinketBuffs().setString(name, buff);
        ICONS.put(name, stack.copyWithCount(1));
    }

    public static String buffOf(String name) {
        String b = GameState.trinketBuffs().getString(name, "");
        return b.isEmpty() ? null : b;
    }

    static final Map<String, ItemStack> ICONS = new HashMap<>();

    /** The remembered icon of the trinket called {@code name}, else {@code fallback}. */
    public static ItemStack iconOf(String name, ItemStack fallback) {
        return ICONS.getOrDefault(name, fallback);
    }

    // ------------------------------------------------------------------ beacon buffs

    public static final class Buff {
        public final String text;
        public final long start;
        public long end;
        /** What gave it, from DR's action-bar timer ("COOKED RABBIT [7m 59s]" → "Cooked Rabbit"), or null. */
        public String source;

        public Buff(String text, long start, long end) {
            this.text = text;
            this.start = start;
            this.end = end;
        }
    }

    /**
     * An action-bar timer like "COOKED RABBIT [7m 59s]": when it matches an active bakery buff's time left (±10 s) it is
     * that buff's countdown — re-sync the bar, name the food, and let the caller hide the vanilla text.
     */
    public static boolean matchBakery(String name, long secs) {
        long now = System.currentTimeMillis(), want = now + secs * 1000L;
        for (Buff b : active(BAKERY)) {
            if (Math.abs(b.end - want) > 10000L) continue;
            b.end = want;
            StringBuilder n = new StringBuilder();
            for (String w : name.toLowerCase(Locale.ROOT).split(" "))
                if (!w.isEmpty())
                    n.append(n.length() > 0 ? " " : "")
                            .append(Character.toUpperCase(w.charAt(0)))
                            .append(w.substring(1));
            b.source = n.toString();
            return true;
        }
        return false;
    }

    static final List<Buff> BEACONS = new ArrayList<Buff>(), BAKERY = new ArrayList<Buff>();
    private static final Pattern DURATION = Pattern.compile("(?:(\\d+)m)?\\s*(?:(\\d+)s)?");

    /** "Beacon Buff: +16% vs. MONSTERS (2m)" → a draining bar under the fish buff (several stack as "+N"). */
    public static void beacon(String buff, String duration) {
        addBuff(BEACONS, buff, duration);
    }

    /**
     * Any other "<Source> Buff: <text> (<time>)" line (fish and beacon have their own rows) — the bakery's baked goods.
     * The exact bakery wording was not captured yet; DR's other buffs all use this shape.
     */
    public static void bakery(String buff, String duration) {
        addBuff(BAKERY, buff, duration);
    }

    private static void addBuff(List<Buff> list, String buff, String duration) {
        Matcher m = DURATION.matcher(duration.trim());
        long ms = 0;
        if (m.matches())
            ms = (m.group(1) != null ? Long.parseLong(m.group(1)) * 60000L : 0)
                    + (m.group(2) != null ? Long.parseLong(m.group(2)) * 1000L : 0);
        if (ms <= 0) return;
        long now = System.currentTimeMillis();
        list.removeIf(b -> b.text.equals(buff) || b.end <= now);
        list.add(new Buff(buff, now, now + ms));
    }

    /** Active beacon buffs, longest remaining first. */
    public static List<Buff> activeBeacons() {
        return active(BEACONS);
    }

    public static List<Buff> activeBakery() {
        return active(BAKERY);
    }

    private static List<Buff> active(List<Buff> list) {
        long now = System.currentTimeMillis();
        for (Iterator<Buff> it = list.iterator(); it.hasNext(); ) if (it.next().end <= now) it.remove();
        List<Buff> out = new ArrayList<>(list);
        out.sort((a, b) -> Long.compare(b.end, a.end));
        return out;
    }

    private PlayerState() {}
}
