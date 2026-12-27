package com.drtheory.companion.feature.capture;

import com.drtheory.companion.api.v0.fact.AbilityUsed;
import com.drtheory.companion.api.v0.fact.BuffStarted;
import com.drtheory.companion.api.v0.fact.DurabilityLow;
import com.drtheory.companion.api.v0.fact.HearthCast;
import com.drtheory.companion.core.chat.DrLine;
import com.drtheory.companion.core.chat.parse.ChatRules;
import com.drtheory.companion.core.chat.parse.ProfessionRules;
import com.drtheory.companion.core.chat.parse.RulePatterns;
import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.core.domain.event.ChatEvent;
import com.drtheory.companion.core.domain.event.DropEvent;
import com.drtheory.companion.core.domain.event.GemEvent;
import com.drtheory.companion.core.domain.event.ProfessionEvent;
import com.drtheory.companion.core.domain.event.SessionEvent;
import com.drtheory.companion.core.domain.event.VaultEvent;
import com.drtheory.companion.core.skills.ClassAbilities;
import com.drtheory.companion.core.text.BuffTime;
import com.drtheory.companion.core.text.LineKinds;
import com.drtheory.companion.platform.input.ChatLine;
import com.drtheory.companion.platform.input.Inputs;
import com.drtheory.companion.platform.session.PlayerState;
import com.drtheory.companion.platform.session.Session;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;

/**
 * Turns DR's chat messages into structured events (events.jsonl) and run counters: the rule tables in
 * {@code core.chat.parse} read the wording into domain events, the {@code *Effects} classes apply them.
 * Patterns are taken verbatim from the first capture (formatting codes stripped before matching):
 *
 *   "                6G"                                   gems received (net, after tax)   [centered]
 *   "-100G"                                                gems spent
 *   "1 gem was paid as tax to your guild."                 guild tax
 *   "2 gems were generated as a territory bonus for X."    territory bonus
 *   "Your Gem Find resulted in gems."                      gem-find proc
 *   "15 portal shards fall from Hoarding Loot Slime."      portal shards + elite kill (source name is bold)
 *   "Mitsuki, The Dominator has been killed."              named elite kill
 *   "Clumsy Bandit dropped: SHOW"                          drop announcement (hover = the item)
 *   " +7 Logs"                                             guild-village material
 *   "You examine your catch... " / "... you caught some Raw Herring!"   fishing
 *   "Your Mining Success saved the ore." / "You fail to gather any ore." mining
 *   "Your Pickaxe has increased to level 2"               profession level
 *   "The key unlocks a nearby chest at -1123, 59, 659!"   dungeon-key chest
 *   "You've been ambushed by a loot slime!"
 *   "A Rift Tear has been summoned!"                      (generic "A X has been summoned!")
 *   "Your Item Find resulted in a mythic drop." / "Your alignment bonus resulted in a drop." /
 *   "Your Key Find resulted in a vault key."                                procs
 *   "*** SAFE ZONE (COMBAT OFF) ***" / "*** WILDERNESS ZONE (LAWFUL+) ***" / "*** CHAOTIC ZONE (NEUTRAL+) ***"  -> runs
 *   "PvP Alignment: Chaotic" / "* YOU ARE NOW CHAOTIC *"    alignment
 *   "Screams of the dead call out for the Old Carrot Farmer."   named elite called
 *   "You are met with the calming lands of Cyrene." / "You enter the wilderness of Al Sahra." /
 *   "You feel the merciless grasp of Cyrene's stronghold."  leaving a safe zone — the WILDERNESS banner is NOT
 *                                                          always printed (capture 5), these region lines are
 *   "+ 1069 EXP [114650/618328]"     character XP          "+91 EXP [320/351 EXP]"   profession (pickaxe / rod) XP
 *   "You have received the LAWFUL death penalty for dying."   your death (DR respawns instantly, so the
 *                                                          client never sees 0 health — capture 5)
 *   "Mitsuki, The Dominator has spawned from Player1 at [-1, 2, 3]."   elite spawn you triggered
 *   "You are on the US-2 shard."
 *   "Al Sahra is an active Hot Zone for 35mins 12s."
 *   "You approach the stonehenge of Mitsuki, The Dominator."
 */
public final class ChatEvents {

    private static final Pattern NOT_OTHER_BUFF = Pattern.compile("(?i)fish|beacon|global.*");

    /** Alignment: "* YOU ARE NOW NEUTRAL *" / "PvP Alignment: Neutral". */
    private static final Pattern ALIGN_NOW = Pattern.compile("^\\* YOU ARE NOW (LAWFUL|NEUTRAL|CHAOTIC) \\*$");

    private static final Pattern ALIGN_IS = Pattern.compile("^PvP Alignment: (Lawful|Neutral|Chaotic)$");
    /** Equip change: "None -> Amulet of Health", "Holy Ring -> None" (armour too: only trinkets are kept). */
    private static final Pattern EQUIP = Pattern.compile("^(.+?) -> (.+)$");
    /** "**28% DURABILITY left on your Royal Full Helmet**": DR's low-durability warning. */
    private static final Pattern DURABILITY_LOW =
            Pattern.compile("^\\*\\*\\s*(\\d+)% DURABILITY left on your (.+?)\\s*\\*\\*$");
    /** "Beacon Buff: +16% vs. MONSTERS (2m)" / "SATURATION V (4s)". */
    private static final Pattern BEACON_BUFF = Pattern.compile("^Beacon Buff: (.+?) \\(((?:\\d+m)?\\s*(?:\\d+s)?)\\)$");
    /** Any other "<Source> Buff: <text> (<time>)": the bakery row (fish / beacon / global buffs excluded). */
    private static final Pattern OTHER_BUFF =
            Pattern.compile("^(\\w[\\w' ]*?) Buff: (.+?) \\(((?:\\d+m)?\\s*(?:\\d+s)?)\\)$");
    /** Hearthstone: "Teleport: Hearthstone", "Teleporting... 10s" ... "1s", then the arrival; or "Teleport cancelled." */
    private static final Pattern TELEPORT_START = Pattern.compile("^Teleport: (.+)$");

    private static final Pattern TELEPORTING = Pattern.compile("^Teleporting\\.\\.\\. (\\d+)s$");
    private static final Pattern TELEPORT_CANCEL = Pattern.compile("^Teleport cancelled\\.$");

    /**
     * HUD lines that must work even with capture off: published as facts (ability, durability, fish buff,
     * hearthstone cast) that the HUD subscribes to in {@code app.FactTable}; the {@code PlayerState} writes stay direct.
     */
    public static void liveHud(String s) {
        var facts = Inputs.dispatcher();
        // A combat line ("611 DMG -> X [0 HP]" / "-5 HP (X) [25235 HP]") is published by the core (InputTable), not
        // here.
        if (LineKinds.isCombatLine(s)) return;
        Minecraft mcc = Minecraft.getInstance();
        if (mcc != null && mcc.player != null) {
            String me = mcc.player.getName().getString();
            ClassAbilities.Line a = ClassAbilities.parse(s, me);
            if (a != null)
                facts.publish(new AbilityUsed(
                        s,
                        me,
                        a.ability() == null ? null : a.ability().name(),
                        AbilityUsed.Kind.valueOf(a.kind().name())));
        }
        Matcher m;
        if ((m = ALIGN_NOW.matcher(s)).matches() || (m = ALIGN_IS.matcher(s)).matches())
            PlayerState.setAlignment(m.group(1));
        else if (PlayerState.onEmptySlotLine(s)) {
            /* trinket slot is empty */
        } else if ((m = EQUIP.matcher(s)).matches() && s.length() < 120)
            PlayerState.onEquipLine(m.group(1).trim(), m.group(2).trim());
        else if ((m = DURABILITY_LOW.matcher(s)).matches())
            facts.publish(new DurabilityLow(m.group(2).trim(), Integer.parseInt(m.group(1))));
        else if ((m = BEACON_BUFF.matcher(s)).matches()) PlayerState.beacon(m.group(1), m.group(2));
        else if ((m = OTHER_BUFF.matcher(s)).matches()
                && !NOT_OTHER_BUFF.matcher(m.group(1)).matches()) PlayerState.bakery(m.group(2), m.group(3));
        if ((m = ProfessionRules.FISH_BUFF.matcher(s)).matches())
            facts.publish(new BuffStarted(
                    ProfessionRules.fishBuffKind(m.group(1)), m.group(1), BuffTime.seconds(m.group(2))));
        else if ((m = TELEPORT_START.matcher(s)).matches())
            facts.publish(new HearthCast(HearthCast.Phase.START, m.group(1).trim(), 0));
        else if ((m = TELEPORTING.matcher(s)).matches())
            facts.publish(new HearthCast(HearthCast.Phase.TICK, "", Integer.parseInt(m.group(1))));
        else if (TELEPORT_CANCEL.matcher(s).matches()) facts.publish(new HearthCast(HearthCast.Phase.CANCEL, "", 0));
    }

    /** DR drop announcements leave the main chat when the DRT chat section is on and capture is running. */
    public static boolean hidesDropLines() {
        return Settings.CHAT_SECTION_DRT.get() && Session.capturing();
    }

    /**
     * The last handler of the capture chain: the first rule of {@link ChatRules#ALL} that applies to the line turns
     * it into an event, which is applied here. Always consumes the line.
     */
    public static boolean rules(ChatLine line) {
        ChatRules.Reading reading = ChatRules.read(drLine(line));
        if (reading != null)
            reading.event().ifPresent(e -> ChatRow.during(RulePatterns.chatKey(reading.rule()), () -> apply(e, line)));
        return true;
    }

    /** The core's view of a chat line: its text, the lore of its hover item and the safe-region keywords setting. */
    public static DrLine drLine(ChatLine line) {
        List<String> lore = line.hoverItem() == null ? List.of() : line.hoverItem().lore;
        return new DrLine(line.type(), line.clean(), line.raw(), lore, RunSettings.SAFE_REGION_KEYWORDS.get());
    }

    /** Hands an event to the effects of its domain. */
    static void apply(ChatEvent event, ChatLine line) {
        switch (event) {
            case GemEvent e -> GemEffects.apply(e);
            case VaultEvent e -> VaultEffects.apply(e);
            case ProfessionEvent e -> ProfessionEffects.apply(e);
            case DropEvent e -> DropEffects.apply(e, line);
            case SessionEvent e -> SessionEffects.apply(e, line);
        }
    }

    /**
     * Zone text from a title / subtitle / hologram popup (some safe zones, e.g. Trollsbane Tavern, show a popup
     * instead of the chat banner). Returns the zone name if the text names one.
     */
    static String handleZoneText(String text, String via) {
        String u = text.toUpperCase(Locale.ROOT);
        String zone = u.contains("SAFE ZONE")
                ? "SAFE"
                : u.contains("WILDERNESS ZONE")
                        ? "WILDERNESS"
                        : u.contains("CHAOTIC ZONE")
                                ? "CHAOTIC"
                                : u.contains("WAR ZONE") || u.contains("WARZONE") ? "WARZONE" : null;
        if (zone == null || !Session.capturing()) return null;
        ChatRow.of("zone")
                .put("zone", zone)
                .put("via", via)
                .put("text", text.trim())
                .write();
        RunTracker.onZone(zone);
        return zone;
    }

    private ChatEvents() {}
}
