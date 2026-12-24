package com.drtheory.companion.feature.capture.parse;

import com.drtheory.companion.core.domain.event.ChatEvent;
import com.drtheory.companion.platform.input.ChatLine;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;

/**
 * The chat-line rule table: the domain tables put in the order the server's lines have to be tried (the first rule
 * that applies wins; a few patterns are broader than later ones). The order is pinned by {@code ChatRulesTest}.
 */
public final class ChatRules {

    private ChatRules() {}

    public static final List<Rule<ChatLine>> ALL = order();

    private static List<Rule<ChatLine>> order() {
        List<Rule<ChatLine>> r = new ArrayList<>(List.of(
                GemRules.RECEIVED,
                GemRules.SPENT,
                GemRules.TAX,
                GemRules.TAX_ALT,
                VaultRules.UNLOCKED,
                VaultRules.BEACON,
                GemRules.TERRITORY,
                GemRules.GEM_FIND_PROC,
                DropRules.SHARDS,
                DropRules.KILLED,
                DropRules.ANNOUNCED,
                GemRules.GUILD_MATERIAL,
                ProfessionRules.FISH_EXAMINE,
                ProfessionRules.FISH_CAUGHT));
        r.addAll(ProfessionRules.PROCS);
        r.addAll(List.of(
                ProfessionRules.RESURGENCE,
                ProfessionRules.LURE,
                DropRules.RELIC,
                ProfessionRules.ORE_SAVED,
                ProfessionRules.ORE_FAILED,
                ProfessionRules.LEVEL,
                VaultRules.KEY_CHEST,
                DropRules.LOOT_SLIME,
                SessionRules.ZONE,
                ProfessionRules.EXP_GAIN,
                GemRules.NOTE_CREATED,
                GemRules.NOTES_COMBINED,
                SessionRules.REGION,
                SessionRules.PVP_SLAIN,
                ProfessionRules.FISH_BUFF_RULE,
                SessionRules.DEATH_PENALTY,
                SessionRules.ALIGNMENT,
                DropRules.ELITE_CALL,
                SessionRules.DUNGEON_LEFT,
                GemRules.BOUGHT,
                DropRules.GLOBAL_BUFF,
                DropRules.COLLECTION_BIN,
                DropRules.PROC_RULE,
                DropRules.ELITE_SPAWN,
                SessionRules.SHARD,
                DropRules.SUMMONED,
                SessionRules.HOT_ZONE,
                SessionRules.STONEHENGE));
        return List.copyOf(r);
    }

    /** What the table made of a line: the rule that applied and its event. */
    public record Reading(String rule, Optional<ChatEvent> event) {}

    /** The first rule that applies to the line and the event it yields, or null when no rule applies. */
    public static Reading read(ChatLine line) {
        for (Rule<ChatLine> rule : ALL) {
            Matcher m = rule.match(line);
            if (m != null) return new Reading(rule.id(), rule.translate(m, line).map(ChatEvent.class::cast));
        }
        return null;
    }
}
