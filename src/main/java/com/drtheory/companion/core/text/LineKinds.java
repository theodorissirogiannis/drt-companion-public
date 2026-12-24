package com.drtheory.companion.core.text;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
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

    /** "Pretty Bandit dropped: SHOW". */
    public static final Pattern DROPPED = Pattern.compile("^(.+?) dropped: (.+)$");

    /** "250 gems were paid as tax to Guild." */
    public static final Pattern GEM_TAX = Pattern.compile("^([\\d,]+) gems? (?:was|were) paid as tax to (.+)\\.$");

    /** Other tax wordings (26.3 printed none in the first capture; action-bar lines are checked too). */
    public static final Pattern GEM_TAX_ALT = Pattern.compile(
            "(?i)^(?:guild )?tax(?:ed)?:? ?-?([\\d,]+) ?(?:g|gems?)\\b.*|.*\\(-?([\\d,]+) ?(?:g|gems?) (?:guild )?tax(?:ed)?\\).*|^-?([\\d,]+) ?(?:g|gems?) (?:was |were )?(?:taxed|paid to (?:your )?guild).*");

    /** "+120 EXP (Mining) [1,000/2,000 EXP]": a profession's action-bar line. */
    public static final Pattern PROFESSION_EXP =
            Pattern.compile("^\\+ ?([\\d,]+) EXP(?: \\(([^)]*)\\))? \\[([\\d,]+)/([\\d,]+)( EXP)?\\]$");

    /** Damage dealt: "611 DMG -> Mob [1,000 HP]". */
    public static final Pattern COMBAT_OUT =
            Pattern.compile("^([\\d,]+) ([✦✾]?)DMG(?: \\(([^)]+)\\))? -> (.+?) \\[[\\d,]+ HP\\]$");

    /** Damage taken: "-120 HP (Mob) [900 HP]". */
    public static final Pattern COMBAT_IN = Pattern.compile("^-([\\d,]+) ([✦✾]?)HP \\((.+?)\\) \\[[\\d,]+ HP\\]$");

    /** "+212 HP (Life Steal) [26 Overhealth]": a heal, from life steal, regeneration ("Healing"), an ally's ability or a potion. */
    public static final Pattern COMBAT_HEAL =
            Pattern.compile("^\\+([\\d,]+) HP \\((.+?)\\) \\[([\\d,]+ (?:Overhealth|HP))\\]$");

    /** DR's centred combat notices: "* CRIT *", "* TARGET POISONED *", "* OPPONENT DODGED (Player26) *". */
    public static final Pattern COMBAT_NOTICE = Pattern.compile(
            "^\\* (?!YOU ARE)([A-Z][A-Z !'()+,\\w]*?) \\*$"); // not "* YOU ARE NOW CHAOTIC *" (alignment)

    /** "[DOG] Player1 has activated The Fast." */
    public static final Pattern ABILITY_ACTIVATED = Pattern.compile("^(?:.*\\s)?(\\w+) has activated (.+)\\.$");

    /** "[DOG] Player1's The Fast has worn off." */
    public static final Pattern ABILITY_WORN_OFF = Pattern.compile("^(?:.*\\s)?(\\w+)'s (.+) has worn off\\.$");

    /** "The Fast is on cooldown for another 34s." */
    public static final Pattern ABILITY_ON_COOLDOWN = Pattern.compile("^(.+) is on cooldown for another (\\d+)s\\.$");

    private static final Pattern TELEPORTING = Pattern.compile("^Teleporting\\.\\.\\. \\d+s$");

    /** Every classifier pattern by name, for the pattern registry (guards and dump). */
    public static Map<String, Pattern> patterns() {
        Map<String, Pattern> m = new LinkedHashMap<>();
        m.put("chat_line", CHAT_LINE);
        m.put("exp_gain", EXP_GAIN);
        m.put("exp_penalty", EXP_PENALTY);
        m.put("damage_penalty", DAMAGE_PENALTY);
        m.put("dropped", DROPPED);
        m.put("gem_tax", GEM_TAX);
        m.put("gem_tax_alt", GEM_TAX_ALT);
        m.put("profession_exp", PROFESSION_EXP);
        m.put("combat_out", COMBAT_OUT);
        m.put("combat_in", COMBAT_IN);
        m.put("combat_heal", COMBAT_HEAL);
        m.put("combat_notice", COMBAT_NOTICE);
        m.put("ability_activated", ABILITY_ACTIVATED);
        m.put("ability_worn_off", ABILITY_WORN_OFF);
        m.put("ability_on_cooldown", ABILITY_ON_COOLDOWN);
        m.put("teleporting", TELEPORTING);
        return m;
    }

    private LineKinds() {}

    /** "Pretty Bandit dropped: SHOW" (clean text). */
    public static boolean isDropLine(String clean) {
        return DROPPED.matcher(clean).matches();
    }

    /** Whether an action-bar line is one of the few worth parsing: gem / tax / XP. */
    public static boolean actionBarOfInterest(String clean) {
        String a = clean.trim();
        return GEM_TAX.matcher(a).matches()
                || GEM_TAX_ALT.matcher(a).matches()
                || PROFESSION_EXP.matcher(a).matches();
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

    /** A party-chat line: "<P> name: …" whose raw text starts light purple (§d; the tag is bold, which {@code Legacy.of} writes as "§d<§r§d§lP§r§d>"). */
    public static boolean isPartyLine(String raw, String clean) {
        return clean.startsWith("<P> ") && raw.startsWith("§d");
    }

    /**
     * A private message: "FROM [TAG] name: …" (received) or "TO [TAG] name: …" (sent) in dark grey (raw starts "§8"). Only the
     * upper-case words count: the server's hints ("To create a party, use /p …") are not messages.
     */
    public static boolean isMessageLine(String raw, String clean) {
        return raw.startsWith("§8") && (clean.startsWith("FROM ") || clean.startsWith("TO "));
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

    /** Whether the ability timers act on a line: {@code me}'s ability activated / worn off, or any on-cooldown line. */
    public static boolean isAbilityLine(String clean, String me) {
        Matcher m;
        if ((m = ABILITY_ACTIVATED.matcher(clean)).matches() && m.group(1).equals(me)) return true;
        if ((m = ABILITY_WORN_OFF.matcher(clean)).matches() && m.group(1).equals(me)) return true;
        return ABILITY_ON_COOLDOWN.matcher(clean).matches();
    }

    /** Whether a chat line belongs in the DMG section (damage dealt / taken, combat notices). */
    public static boolean isCombatLine(String clean) {
        String s = clean.trim();
        return COMBAT_OUT.matcher(s).matches()
                || COMBAT_IN.matcher(s).matches()
                || COMBAT_HEAL.matcher(s).matches()
                || COMBAT_NOTICE.matcher(s).matches();
    }
}
