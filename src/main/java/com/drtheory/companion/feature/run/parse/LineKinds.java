package com.drtheory.companion.feature.run.parse;

import java.util.regex.Pattern;

/**
 * Translator for "which kind of line is this", the questions the chat hooks ask to route a line before it is parsed:
 * a drop announcement, an action bar worth parsing, an EXP line, a guild line, a teleport countdown, a fish buff.
 */
public final class LineKinds {

    private static final Pattern CHAT_LINE = Pattern.compile("^<[A-Za-z0-9]{2,6}> .+");
    private static final Pattern EXP_GAIN = Pattern.compile("^\\+ ?[\\d,]+ EXP\\b.*$");
    private static final Pattern EXP_PENALTY = Pattern.compile("^WARNING: You received a \\d+% experience penalty.*$");
    /** "WARNING: You are receiving a 10% damage penalty from this monster, due to being 2 levels below it!" */
    private static final Pattern DAMAGE_PENALTY =
            Pattern.compile("^WARNING: You are receiving a \\d+% damage penalty from this monster.*$");

    private static final Pattern TELEPORTING = Pattern.compile("^Teleporting\\.\\.\\. \\d+s$");

    private LineKinds() {}

    /** "Pretty Bandit dropped: SHOW" (clean text). */
    public static boolean isDropLine(String clean) {
        return DropRules.DROPPED.matcher(clean).matches();
    }

    /** Whether an action-bar line is one of the few worth parsing: gem / tax / XP. */
    public static boolean actionBarOfInterest(String clean) {
        String a = clean.trim();
        return GemRules.GEM_TAX.matcher(a).matches()
                || GemRules.GEM_TAX_ALT.matcher(a).matches()
                || ProfessionRules.EXP.matcher(a).matches();
    }

    /**
     * A guild-channel line: "<TAG> name: …" / "<TAG> … objective …" with the tag in dark aqua (§3) and 2–6 letters,
     * the guild's own tag, whatever it is (global chat is the aqua single-letter "<G>").
     */
    public static boolean isGuildLine(String raw, String clean) {
        if (!CHAT_LINE.matcher(clean).matches()) return false;
        int i = raw.indexOf('<');
        String before = i > 0 ? raw.substring(0, i) : "";
        return before.contains("§3");
    }

    /** EXP gain line, or the EXP or damage penalty warning for a monster of another level (clean text). */
    public static boolean isExpLine(String clean) {
        String s = clean.trim();
        return EXP_GAIN.matcher(s).matches()
                || EXP_PENALTY.matcher(s).matches()
                || DAMAGE_PENALTY.matcher(s).matches();
    }

    /** "Teleporting... 3s": the countdown spam the cast bar replaces. */
    public static boolean isTeleportCountdown(String clean) {
        return TELEPORTING.matcher(clean.trim()).matches();
    }

    /** "Fish Buff: … (20s)": the line the buff bar replaces. */
    public static boolean isFishBuff(String clean) {
        return clean.trim().startsWith("Fish Buff: ");
    }
}
