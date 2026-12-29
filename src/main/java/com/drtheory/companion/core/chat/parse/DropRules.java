package com.drtheory.companion.core.chat.parse;

import static com.drtheory.companion.core.text.Text.isBold;
import static com.drtheory.companion.core.text.Text.num;
import static com.drtheory.companion.core.text.Text.stripGlyphs;

import com.drtheory.companion.core.chat.DrLine;
import com.drtheory.companion.core.domain.event.DropEvent.CollectionBin;
import com.drtheory.companion.core.domain.event.DropEvent.DropAnnounced;
import com.drtheory.companion.core.domain.event.DropEvent.EliteCalled;
import com.drtheory.companion.core.domain.event.DropEvent.EliteSpawn;
import com.drtheory.companion.core.domain.event.DropEvent.KilledAnnounce;
import com.drtheory.companion.core.domain.event.DropEvent.LootSlimeAmbush;
import com.drtheory.companion.core.domain.event.DropEvent.PortalShards;
import com.drtheory.companion.core.domain.event.DropEvent.Proc;
import com.drtheory.companion.core.domain.event.DropEvent.RelicProc;
import com.drtheory.companion.core.domain.event.DropEvent.Summoned;
import com.drtheory.companion.core.text.LineKinds;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/** Chat rules for kills, drop announcements, procs and elites. */
public final class DropRules {

    private DropRules() {}

    /** "15 portal shards fall from Hoarding Loot Slime." (the source name is bold for an elite). */
    static final Rule<DrLine> SHARDS = ChatRule.cleanLine(
            "drops.portal-shards", Pattern.compile("^([\\d,]+) portal shards? falls? from (.+)\\.$"), (m, l) -> {
                String from = stripGlyphs(m.group(2)); // "❄ Altar Apparition" -> "Altar Apparition"
                return Optional.of(new PortalShards(num(m.group(1)), from, isBold(l.raw(), from)));
            });

    /** Broadcast to everyone nearby: not proof that you killed it. */
    static final Rule<DrLine> KILLED =
            ChatRule.cleanLine("drops.killed-announce", Pattern.compile("^(.+) has been killed\\.$"), (m, l) -> {
                String name = stripGlyphs(m.group(1));
                return Optional.of(new KilledAnnounce(name, isBold(l.raw(), name)));
            });

    /** "Clumsy Bandit dropped: SHOW": 1.12 delivered it as CHAT, 26.3 plugin messages arrive as SYSTEM. */
    public static final Pattern DROPPED = LineKinds.DROPPED;

    static final Rule<DrLine> ANNOUNCED = ChatRule.cleanLine("drops.announce", DROPPED, (m, l) -> {
                String mob = stripGlyphs(m.group(1));
                return Optional.of(new DropAnnounced(mob, isBold(l.raw(), mob), m.group(2)));
            })
            .when(l -> "CHAT".equals(l.type()) || "SYSTEM".equals(l.type()));

    /** 2026-11 relic perks: "Your relic modifier converted a weapon drop." / "... resulted in a Loot Slime." etc. */
    private static final Pattern RELIC_LINE =
            Pattern.compile("^Your (?i:relic modifier|relic of realmbinding) (.+?)\\.?$");

    static final Rule<DrLine> RELIC =
            ChatRule.trimmed("drops.relic", RELIC_LINE, m -> new RelicProc(relicKind(m.group(1)), m.group(1)));

    public static boolean ownRealmbinder(String text) {
        if (text == null) return false;
        var line = RELIC_LINE.matcher(text.trim());
        return line.matches() && "realmbinder".equals(relicKind(line.group(1)));
    }

    static final Rule<DrLine> LOOT_SLIME = ChatRule.clean(
                    "drops.loot-slime", Pattern.compile("ambushed by a loot slime"), m -> new LootSlimeAmbush())
            .finding();

    static final Rule<DrLine> ELITE_CALL = ChatRule.clean(
            "drops.elite-called",
            Pattern.compile("^Screams of the dead call out for (?:the )?(.+)\\.$"),
            m -> new EliteCalled(m.group(1)));

    /** A player's booster: "Player1's Global Loot Buff resulted in a drop / clue scroll drop / mythic drop." */
    static final Rule<DrLine> GLOBAL_BUFF = ChatRule.clean(
            "drops.global-buff",
            Pattern.compile("^(.+?)'s Global Loot Buff resulted in (?:an? )?(.+?)\\.$"),
            m -> new Proc("Global Loot Buff", m.group(2), m.group(1)));

    /** A drop that went to the collection bin because the inventory was full: it never reaches the inventory. */
    static final Rule<DrLine> COLLECTION_BIN = ChatRule.clean(
            "drops.collection-bin",
            Pattern.compile("^'(.+)' has been deposited in your collection bin due to lack of inventory space\\.$"),
            m -> new CollectionBin(m.group(1)));

    /** Generic proc line, after the Gem Find special case: "Your <Item Find|alignment bonus|Key Find...> resulted in <a mythic drop>." */
    public static final Pattern PROC = Pattern.compile("^Your (.+?) resulted in (?:an? )?(.+?)\\.$");

    static final Rule<DrLine> PROC_RULE =
            ChatRule.clean("drops.proc", PROC, m -> new Proc(m.group(1), m.group(2), null));

    static final Rule<DrLine> ELITE_SPAWN = ChatRule.clean(
            "drops.elite-spawn",
            Pattern.compile("^(.+) has spawned from (.+) at \\[(-?\\d+), (-?\\d+), (-?\\d+)\\]\\.$"),
            m -> new EliteSpawn(
                    stripGlyphs(m.group(1)),
                    m.group(2),
                    Integer.parseInt(m.group(3)),
                    Integer.parseInt(m.group(4)),
                    Integer.parseInt(m.group(5))));

    static final Rule<DrLine> SUMMONED = ChatRule.clean(
            "drops.summoned", Pattern.compile("^An? (.+) has been summoned!$"), m -> new Summoned(m.group(1)));

    /**
     * Relic proc kind from the text after "Your relic modifier " (2026-11 wording; the rarity / tablet lines are
     * worded by keyword since they weren't seen yet): weaponConvert, armorConvert, enchantedDrop, namedElite,
     * portalShards, lootSlime, realmbinder, duplicate, rarityUpgrade, tabletExtra; anything else "other: &lt;text&gt;".
     */
    public static String relicKind(String t) {
        String l = t.toLowerCase(Locale.ROOT);
        if (l.contains("weapon")) return "weaponConvert";
        if (l.contains("armor")) return "armorConvert";
        if (l.contains("enchant")) return "enchantedDrop";
        if (l.contains("named elite")) return "namedElite";
        if (l.contains("portal shard")) return "portalShards";
        if (l.contains("loot slime")) return "lootSlime";
        if (l.contains("realmbinder")) return "realmbinder";
        if (l.contains("duplicat")) return "duplicate";
        if (l.contains("rarity") || l.contains("upgrade")) return "rarityUpgrade";
        if (l.contains("tablet")) return "tabletExtra";
        return "other: " + t;
    }
}
