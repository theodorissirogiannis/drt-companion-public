package com.drtheory.companion.feature.hud;

import com.drtheory.companion.core.config.GameState;
import com.drtheory.companion.core.text.Parse;
import com.drtheory.companion.ui.Theme;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Fish buff from eating a Luck / Agility fish ("Fish Buff: +24% GEM FIND, +12% ITEM FIND (20s)"): a slim bar in the
 * HP / EXP frame under the hunger bar that drains until the buff expires (EnergyHud draws it).
 */
public final class BuffBar {

    /** A fish buff's time as DR writes it: "20s", "1m" or "1m 30s" (high-tier fish last a minute or more). */
    public static final String TIME = "\\d+m(?: ?\\d+s)?|\\d+s";

    private static final Pattern TIME_PART = Pattern.compile("(\\d+)([ms])");

    private static String kind, text;

    /** The seconds in a {@link #TIME} text ("1m 30s" is 90). */
    public static int seconds(String time) {
        int secs = 0;
        Matcher m = TIME_PART.matcher(time);
        while (m.find()) secs += Integer.parseInt(m.group(1)) * ("m".equals(m.group(2)) ? 60 : 1);
        return secs;
    }

    private static long startedAt, endsAt;

    /** The fish buff's kind ("Luck" / "Agility"), or null before the first one. */
    public static String kind() {
        return kind;
    }

    /** The buff's text ("+24% GEM FIND ..."), or null. */
    public static String text() {
        return text;
    }

    /** When the buff started (ms). */
    public static long startedAt() {
        return startedAt;
    }

    /** When the buff ends (ms). */
    public static long endsAt() {
        return endsAt;
    }

    /** DR's own countdown "LUCK FISH [15s]" / "AGILITY FISH [10s]" (action bar, hidden): re-syncs the bar. */
    public static void tick(String k, int secs) {
        long now = System.currentTimeMillis();
        String name = k.charAt(0) + k.substring(1).toLowerCase(Locale.ROOT);
        if (!active(now) || !name.equals(kind)) {
            kind = name;
            text = remembered(name, secs);
            startedAt = now;
        }
        long end = now + secs * 1000L;
        if (Math.abs(end - endsAt) > 1000L) endsAt = end;
    }

    public static void start(String k, String t, int secs) {
        kind = k;
        text = t;
        // Remember each fish's stats: the bar shows them even when only DR's countdown arrives later.
        // Besides the plain name (older versions read it) the text is kept per duration: a fish's duration tells its
        // tier.
        if (t != null && !t.isEmpty()) {
            GameState.fishBuffs().setString(k, t);
            GameState.fishBuffs().setString(k + "|" + secs, t);
        }
        startedAt = System.currentTimeMillis();
        endsAt = startedAt + secs * 1000L;
    }

    /**
     * The stats last seen for a fish whose countdown starts at {@code secs}: the entry of the shortest remembered duration that
     * is at least that long (the countdown's first value is the buff's full time or a moment below it), else the last-eaten one.
     */
    private static String remembered(String name, int secs) {
        String best = null;
        int bestSecs = Integer.MAX_VALUE;
        for (Map.Entry<String, String> e : GameState.fishBuffs().strings().entrySet()) {
            String key = e.getKey();
            if (!key.startsWith(name + "|")) continue;
            int d = Parse.intOf(key.substring(name.length() + 1)).orElse(-1);
            if (d >= secs && d < bestSecs) {
                bestSecs = d;
                best = e.getValue();
            }
        }
        return best != null ? best : GameState.fishBuffs().getString(name, "");
    }

    static boolean active(long now) {
        return endsAt > now;
    }

    /** Luck = gold, Agility = green. */
    static int colour() {
        return "Luck".equals(kind) ? 0xFFEAB308 : "Agility".equals(kind) ? 0xFF22C55E : Theme.ACCENT;
    }

    private static ItemStack LUCK_ICON, AGILITY_ICON;

    /** Fish icon beside the bar: tropical fish for Luck, salmon for Agility. */
    static ItemStack icon(String k) {
        if (LUCK_ICON == null) {
            LUCK_ICON = new ItemStack(Items.TROPICAL_FISH);
            AGILITY_ICON = new ItemStack(Items.SALMON);
        }
        return "Agility".equals(k) ? AGILITY_ICON : LUCK_ICON;
    }

    private BuffBar() {}
}
