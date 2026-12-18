package com.drtheory.companion.feature.run.parse;

import static com.drtheory.companion.feature.run.parse.Text.num;

import com.drtheory.companion.core.domain.event.GemEvent.GemFindProc;
import com.drtheory.companion.core.domain.event.GemEvent.GemNoteCreated;
import com.drtheory.companion.core.domain.event.GemEvent.GemNotesCombined;
import com.drtheory.companion.core.domain.event.GemEvent.GemTax;
import com.drtheory.companion.core.domain.event.GemEvent.GemsReceived;
import com.drtheory.companion.core.domain.event.GemEvent.GemsSpent;
import com.drtheory.companion.core.domain.event.GemEvent.GuildMaterial;
import com.drtheory.companion.core.domain.event.GemEvent.Purchase;
import com.drtheory.companion.core.domain.event.GemEvent.TerritoryBonus;
import java.util.regex.Pattern;

/** Chat rules for gems: income, tax, bank notes, guild materials, purchases. */
public final class GemRules {

    private GemRules() {}

    /** "                6G" (gems received, net, centred). */
    public static final Pattern GEMS_RECEIVED = Pattern.compile("^\\s*([\\d,]+)G$");

    public static final Pattern GEM_TAX = Pattern.compile("^([\\d,]+) gems? (?:was|were) paid as tax to (.+)\\.$");

    /** Other tax wordings (26.3 printed none in the first capture; action-bar lines are checked too). */
    public static final Pattern GEM_TAX_ALT = Pattern.compile(
            "(?i)^(?:guild )?tax(?:ed)?:? ?-?([\\d,]+) ?(?:g|gems?)\\b.*|.*\\(-?([\\d,]+) ?(?:g|gems?) (?:guild )?tax(?:ed)?\\).*|^-?([\\d,]+) ?(?:g|gems?) (?:was |were )?(?:taxed|paid to (?:your )?guild).*");

    static final Rule<ChatLine> RECEIVED = ChatRule.clean(
            "gems.received",
            GEMS_RECEIVED,
            m -> new GemsReceived(num(m.group(1)), m.group(0).trim()));

    static final Rule<ChatLine> SPENT =
            ChatRule.clean("gems.spent", Pattern.compile("^\\s*-([\\d,]+)G$"), m -> new GemsSpent(num(m.group(1))));

    static final Rule<ChatLine> TAX =
            ChatRule.clean("gems.tax", GEM_TAX, m -> new GemTax(num(m.group(1)), m.group(2), null));

    static final Rule<ChatLine> TAX_ALT = ChatRule.trimmed(
            "gems.tax-alt",
            GEM_TAX_ALT,
            m -> new GemTax(
                    num(m.group(1) != null ? m.group(1) : m.group(2) != null ? m.group(2) : m.group(3)),
                    null,
                    m.group(0)));

    static final Rule<ChatLine> TERRITORY = ChatRule.trimmed(
            "gems.territory",
            Pattern.compile("^([\\d,]+) gems? (?:was|were) generated as a territory bonus for (.+)\\.$"),
            m -> new TerritoryBonus(num(m.group(1)), m.group(2)));

    static final Rule<ChatLine> GEM_FIND_PROC = ChatRule.clean(
            "gems.find-proc", Pattern.compile("^Your Gem Find resulted in gems\\.$"), m -> new GemFindProc());

    static final Rule<ChatLine> GUILD_MATERIAL = ChatRule.trimmed(
            "gems.guild-material",
            Pattern.compile("^\\+([\\d,]+) ([A-Za-z][A-Za-z ]*)$"),
            m -> new GuildMaterial(num(m.group(1)), m.group(2).trim()));

    static final Rule<ChatLine> NOTE_CREATED = ChatRule.trimmed(
            "gems.note-created",
            Pattern.compile("^You have converted ([\\d,]+) GEM\\(s\\) from your bank account into a GEM NOTE\\.$"),
            m -> new GemNoteCreated(num(m.group(1))));

    static final Rule<ChatLine> NOTES_COMBINED = ChatRule.trimmed(
            "gems.notes-combined",
            Pattern.compile("^You have combined bank notes (.+) with the value of ([\\d,]+)G$"),
            m -> new GemNotesCombined(m.group(1), num(m.group(2))));

    static final Rule<ChatLine> BOUGHT = ChatRule.trimmed(
            "gems.bought",
            Pattern.compile("^You bought (\\d+) ?x ?(.+?)\\.$"),
            m -> new Purchase(m.group(2), Long.parseLong(m.group(1))));
}
