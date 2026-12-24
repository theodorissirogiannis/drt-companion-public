package com.drtheory.companion.feature.capture.parse;

import com.drtheory.companion.core.domain.event.DomainEvent;
import com.drtheory.companion.core.domain.event.WorldEvent.GatewayScore;
import com.drtheory.companion.core.domain.event.WorldEvent.GatewaySummoned;
import com.drtheory.companion.core.domain.event.WorldEvent.Joined;
import com.drtheory.companion.core.domain.event.WorldEvent.PlayerScore;
import com.drtheory.companion.core.domain.event.WorldEvent.RiftClosed;
import com.drtheory.companion.core.domain.event.WorldEvent.RiftSighted;
import com.drtheory.companion.core.domain.event.WorldEvent.RitualCancelled;
import com.drtheory.companion.core.domain.event.WorldEvent.RitualFailed;
import com.drtheory.companion.core.domain.event.WorldEvent.RitualNeedsShards;
import com.drtheory.companion.core.domain.event.WorldEvent.RitualSucceeded;
import com.drtheory.companion.core.domain.event.WorldEvent.TitanDefeated;
import com.drtheory.companion.core.domain.event.WorldEvent.TitanNamed;
import com.drtheory.companion.core.domain.event.WorldEvent.TitanRewards;
import com.drtheory.companion.core.domain.event.WorldEvent.TitanSlain;
import com.drtheory.companion.feature.capture.parse.Rule.Disposition;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Rules for rifts, Infernal Gateways, rift titans and altars (wording from the 1.12 + 26.3 instance logs):
 *
 * <pre>
 *   A level 7 Lesser Rift Tear near Stonehenge is active for 25m.        (also "has appeared near X.")
 *   Rift Tear - you joined!                                               (gateways: "&lt;...&gt; - you joined!")
 *   &gt;&gt; A T1 Rift Titan has been slain by an adventurer!                   (rift cleared: broadcast)
 *   The level 7 Lesser Rift Tear near Stonehenge has closed.
 *   An Infernal Gateway has been summoned!
 * </pre>
 *
 * Altars: "The ritual was a success! You have received: SHOW" (hover = reward) / "The ritual has failed! Your items
 * have been destroyed." / "Cancelled ritual." / "You need N more T# portal shards to complete this ritual."
 */
public final class WorldRules {

    private WorldRules() {}

    /** What the world-event tracker knows that decides whether a line applies. */
    public interface State {
        /** Your rift titan was confirmed less than 10 s ago: its "Rewards:" line is next. */
        boolean titanRewardsDue(long now);
    }

    /** A trimmed line, the time it arrived and the tracker state. */
    public record Line(String s, long now, State state) {}

    private static final Function<Line, String> S = Line::s;

    private static Rule<Line> rule(String id, String regex, Rule.Translator<Line> on) {
        return Rule.of(id, S, Pattern.compile(regex), on);
    }

    private static Optional<DomainEvent> event(DomainEvent e) {
        return Optional.of(e);
    }

    private static final String ACTIVE_FOR =
            "^A level (\\d+) (\\w+) (Rift Tear|Infernal Gateway) near (.+?) is active for (?:(\\d+)\\s*h(?:rs?)?\\s*)?(?:(\\d+)\\s*m(?:ins?)?)?.*$";

    private static final Pattern GATEWAY_SCORE = Pattern.compile("^(\\w{3,16}): ([\\d,]+)(?: \\(SHOW\\))?$");

    /** The world-event rules, in the order the lines are tried; the pinned order is in {@code WorldRulesTest}. */
    public static final List<Rule<Line>> ALL = List.of(
            rule(
                            "world.active",
                            ACTIVE_FOR,
                            (m, l) -> event(new RiftSighted(
                                    Integer.parseInt(m.group(1)), m.group(2), m.group(3), m.group(4), minutes(m))))
                    .then(Disposition.PASS_ON),
            rule(
                            "world.appeared",
                            "^A level (\\d+) (\\w+) (Rift Tear|Infernal Gateway) has appeared near (.+?)\\.$",
                            (m, l) -> event(new RiftSighted(
                                    Integer.parseInt(m.group(1)), m.group(2), m.group(3), m.group(4), 0)))
                    .then(Disposition.PASS_ON),
            rule(
                    "world.joined",
                    "^(Rift Tear|Infernal Gateway|.+?) - you joined!$",
                    (m, l) -> event(new Joined(m.group(1).contains("Rift")))),
            // ---- rift titan instance (Rift Stone -> Rift Passage): TITLE "Titan Defeated!", SUBTITLE "Monstrous Rift
            // Titan"
            rule("world.titan-named", "^(\\w+) Rift Titan$", (m, l) -> event(new TitanNamed(m.group(1))))
                    .then(Disposition.PASS_ON),
            // Not counted yet: only once the "Group: ..." line shows your name (completions are broadcast).
            rule("world.titan-defeated", "^Titan Defeated!$", (m, l) -> event(new TitanDefeated())),
            // Broadcast for ANY titan kill (yours or anyone's): only used inside your titan run.
            rule(
                            "world.titan-slain",
                            "^>> A T(\\d) Rift Titan has been slain by (?:an adventurer|a group of adventurers)!$",
                            (m, l) -> event(new TitanSlain(Integer.parseInt(m.group(1)))))
                    .then(Disposition.PASS_ON),
            rule("world.titan-rewards", "^Rewards:", (m, l) -> event(new TitanRewards()))
                    .finding()
                    .when(l -> l.state().titanRewardsDue(l.now())),
            // gateway score (multi-line message): your line carries the reward on SHOW
            rule("world.gateway-score", "^Infernal Gateway Score:", (m, l) -> event(new GatewayScore(scores(l.s()))))
                    .finding(),
            rule(
                    "world.closed",
                    "^The level (\\d+) (\\w+) (Rift Tear|Infernal Gateway) near (.+?) has closed\\.$",
                    (m, l) -> event(new RiftClosed(Integer.parseInt(m.group(1)), m.group(2), m.group(3), m.group(4)))),
            rule(
                            "world.gateway-summoned",
                            "^An Infernal Gateway has been summoned!$",
                            (m, l) -> event(new GatewaySummoned()))
                    .then(Disposition.PASS_ON),
            rule("world.ritual-succeeded", "^The ritual was a success!.*$", (m, l) -> event(new RitualSucceeded())),
            rule("world.ritual-failed", "^The ritual has failed!.*$", (m, l) -> event(new RitualFailed())),
            rule("world.ritual-cancelled", "^Cancelled ritual\\.$", (m, l) -> event(new RitualCancelled())),
            rule(
                    "world.ritual-needs-shards",
                    "^You need (\\d+) more T(\\d) portal shards to complete this ritual\\.$",
                    (m, l) -> event(new RitualNeedsShards(Long.parseLong(m.group(1)), Long.parseLong(m.group(2))))));

    /** The minutes of "is active for 1h 5m": 0 when the broadcast carries no timer. */
    private static long minutes(Matcher m) {
        return (m.group(5) == null ? 0 : Long.parseLong(m.group(5)) * 60)
                + (m.group(6) == null ? 0 : Long.parseLong(m.group(6)));
    }

    /** "Infernal Gateway Score:\nPlayer1: 570 (SHOW)\nPlayer72: 6": one entry per player line. */
    static List<PlayerScore> scores(String s) {
        List<PlayerScore> out = new ArrayList<>();
        for (String line : s.split("\\n")) {
            Matcher m = GATEWAY_SCORE.matcher(line.trim());
            if (m.matches()) out.add(new PlayerScore(m.group(1), m.group(2)));
        }
        return out;
    }
}
