package com.drtheory.companion.core.chat.parse;

import static com.drtheory.companion.core.text.Text.num;

import com.drtheory.companion.core.chat.parse.Rule.Disposition;
import com.drtheory.companion.core.domain.event.DomainEvent;
import com.drtheory.companion.core.domain.event.DungeonEvent.BaseMultiplier;
import com.drtheory.companion.core.domain.event.DungeonEvent.BossAnnounced;
import com.drtheory.companion.core.domain.event.DungeonEvent.CompletionMultiplier;
import com.drtheory.companion.core.domain.event.DungeonEvent.CompletionTime;
import com.drtheory.companion.core.domain.event.DungeonEvent.DungeonCompleted;
import com.drtheory.companion.core.domain.event.DungeonEvent.DungeonEntered;
import com.drtheory.companion.core.domain.event.DungeonEvent.DungeonLeft;
import com.drtheory.companion.core.domain.event.DungeonEvent.GroupLine;
import com.drtheory.companion.core.domain.event.DungeonEvent.KillScore;
import com.drtheory.companion.core.domain.event.DungeonEvent.LootMultiplier;
import com.drtheory.companion.core.domain.event.DungeonEvent.MobScaling;
import com.drtheory.companion.core.domain.event.DungeonEvent.Modifier;
import com.drtheory.companion.core.domain.event.DungeonEvent.ModifiersEnded;
import com.drtheory.companion.core.domain.event.DungeonEvent.ModifiersStarted;
import com.drtheory.companion.core.domain.event.DungeonEvent.MountFound;
import com.drtheory.companion.core.domain.event.DungeonEvent.MountShards;
import com.drtheory.companion.core.domain.event.DungeonEvent.RewardGems;
import com.drtheory.companion.core.domain.event.DungeonEvent.RewardReceived;
import com.drtheory.companion.core.domain.event.DungeonEvent.RewardsStarted;
import com.drtheory.companion.core.domain.event.DungeonEvent.ScoresEnded;
import com.drtheory.companion.core.domain.event.DungeonEvent.ScoresStarted;
import com.drtheory.companion.core.domain.event.DungeonEvent.TeleportOut;
import com.drtheory.companion.core.domain.event.DungeonEvent.TranscendenceChance;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Rules for DR's dungeon chat (verified on the instance logs), in the order the lines are tried:
 *
 * <pre>
 *   [Dungeon] You have entered Infernal Abyss.
 *   Dungeon Modifiers:  /  - The damage of all monsters is increased by 160%.  (one line each)
 *   Base Loot Multiplier: 2.07  /  Completion Loot Multiplier: 2.60
 *   Mob Health Scaling: 0.75 (2 players)
 *   Upon completion of this dungeon, the final boss will have a 17.33% chance to drop an Orb of Transcendence.
 *   TITLE "Dungeon Complete!"
 *   &gt;&gt; 'Daeyner, The Infernal Lord' has been slain by a group of adventurers!   (broadcast; ours if Group has us)
 *   Group: Player6, Player1  /  Loot Multiplier: 2.60  /  Completion Time: 33m 10s
 *   Kill Score Leaderboard:  /  1) Player1: 218
 *   Rewards:  /  +122G  /  'X' has been deposited in your collection bin...  /  Player1 has received: SHOW
 *   You will be teleported out in 30 seconds.  /  [Dungeon] Player1 has left the dungeon.
 * </pre>
 *
 * Lines that only mean something inside our dungeon come after the "not in a dungeon" gate. A few rules read state the
 * tracker keeps (which block of the log we are in, whether our group just finished) through {@link State}.
 */
public final class DungeonRules {

    private DungeonRules() {}

    /** What the dungeon tracker knows that decides whether a line applies. */
    public interface State {
        /** A dungeon record is open. */
        boolean active();

        boolean inModifiers();

        boolean inScores();

        boolean inRewards();

        /** Our group's completion was announced less than 3 s before {@code now}. */
        boolean afterOurBoss(long now);
    }

    /** A trimmed dungeon-channel line, the time it arrived and the tracker state. */
    public record Line(String s, long now, State state) {}

    /** Matches the whole line (anything). */
    private static final Pattern ANY = Pattern.compile("(?s).*");

    /** The header that opens the modifier list. */
    private static final Pattern MODIFIERS_HEADER = Pattern.compile("^Dungeon Modifiers:$");

    private static final Pattern COMPLETE = Pattern.compile("(?i)^Dungeon Complete!$");

    /** The line DR prints for the sum of every modifier (as a list entry, without its dash). */
    private static final Pattern DAMAGE_SUM =
            Pattern.compile("^the damage of all monsters is increased by [\\d.,]+%?\\.?$", Pattern.CASE_INSENSITIVE);

    /** Whether the cleaned line is the "Dungeon Modifiers:" header. */
    public static boolean isModifiersHeader(String line) {
        return MODIFIERS_HEADER.matcher(line.strip()).matches();
    }

    /** Whether the cleaned line is the "Dungeon Complete!" title. */
    public static boolean isComplete(String line) {
        return COMPLETE.matcher(line.strip()).matches();
    }

    /** Whether the cleaned modifier entry is the damage sum, which is not a modifier of its own. */
    public static boolean isDamageSum(String entry) {
        return DAMAGE_SUM.matcher(entry).matches();
    }

    public static final Pattern MOUNT_FOUND = Pattern.compile("^Their party found (.+), a rare dungeon mount!$");
    public static final Pattern MOUNT_SHARDS = Pattern.compile(
            "^([\\d,]+) portal shards fall from the dungeon, since you already have its mount unlocked\\.$");

    private static final Function<Line, String> S = Line::s;

    private static Rule<Line> rule(String id, String regex, Rule.Translator<Line> on) {
        return Rule.of(id, S, Pattern.compile(regex), on);
    }

    private static Rule<Line> rule(String id, Pattern p, Rule.Translator<Line> on) {
        return Rule.of(id, S, p, on);
    }

    private static Optional<DomainEvent> event(DomainEvent e) {
        return Optional.of(e);
    }

    /** Every line of a dungeon, in order; the pinned order is in {@code DungeonRulesTest}. */
    public static final List<Rule<Line>> ALL = List.of(
            rule(
                    "dungeon.enter",
                    "^\\[Dungeon\\] You have entered (.+?)\\.$",
                    (m, l) -> event(new DungeonEntered(m.group(1)))),
            rule(
                    "dungeon.boss",
                    "^>> '(.+)' has been (?:slain|conquered) by (?:a group of adventurers|an adventurer)!$",
                    (m, l) -> event(new BossAnnounced(m.group(1)))),
            rule("dungeon.group", "^Group: (.+)$", (m, l) -> event(new GroupLine(m.group(1)))),
            // Everything below only means something inside our dungeon.
            Rule.<Line>of("dungeon.not-in-dungeon", S, ANY, (m, l) -> Optional.empty())
                    .when(l -> !l.state().active())
                    .then(Disposition.PASS_ON),
            // before the boss line: the mount became shards
            rule("dungeon.mount-shards", MOUNT_SHARDS, (m, l) -> event(new MountShards(num(m.group(1)))))
                    .then(Disposition.PASS_ON),
            rule(
                            "dungeon.mount-found",
                            MOUNT_FOUND,
                            (m, l) -> event(new MountFound(m.group(1).trim())))
                    .then(Disposition.PASS_ON),
            rule("dungeon.modifier", "^- (.+)$", (m, l) -> event(new Modifier(m.group(1))))
                    .when(l -> l.state().inModifiers()),
            // any other line ends the modifier list
            Rule.<Line>of("dungeon.modifiers-end", S, ANY, (m, l) -> event(new ModifiersEnded()))
                    .then(Disposition.CONTINUE),
            rule("dungeon.modifiers-header", MODIFIERS_HEADER.pattern(), (m, l) -> event(new ModifiersStarted())),
            rule(
                    "dungeon.base-multiplier",
                    "^Base Loot Multiplier: ([\\d.]+)$",
                    (m, l) -> event(new BaseMultiplier(Double.valueOf(m.group(1))))),
            rule(
                    "dungeon.completion-multiplier",
                    "^Completion Loot Multiplier: ([\\d.]+)$",
                    (m, l) -> event(new CompletionMultiplier(Double.valueOf(m.group(1))))),
            rule(
                    "dungeon.mob-scaling",
                    "^Mob Health Scaling: ([\\d.]+) \\((\\d+) players?\\)$",
                    (m, l) -> event(new MobScaling(Double.valueOf(m.group(1)), Integer.valueOf(m.group(2))))),
            rule(
                    "dungeon.transcendence-chance",
                    "^Upon completion of this dungeon, the final boss will have a ([\\d.]+)% chance to drop an Orb of Transcendence\\.$",
                    (m, l) -> event(new TranscendenceChance(Double.valueOf(m.group(1))))),
            rule(
                            "dungeon.loot-multiplier",
                            "^Loot Multiplier: ([\\d.]+)$",
                            (m, l) -> event(new LootMultiplier(Double.valueOf(m.group(1)))))
                    .when(l -> l.state().afterOurBoss(l.now())),
            rule(
                            "dungeon.completion-time",
                            "^Completion Time: (?:(\\d+)h ?)?(?:(\\d+)m ?)?(?:(\\d+)s)?$",
                            (m, l) -> event(new CompletionTime(seconds(m))))
                    .when(l -> l.state().afterOurBoss(l.now()) && l.s().length() > "Completion Time: ".length()),
            rule("dungeon.complete", COMPLETE.pattern(), (m, l) -> event(new DungeonCompleted())),
            rule("dungeon.scores-header", "^Kill Score Leaderboard:$", (m, l) -> event(new ScoresStarted())),
            rule(
                            "dungeon.kill-score",
                            "^(\\d+)\\) (\\S+): (\\d+)$",
                            (m, l) -> event(new KillScore(
                                    Integer.valueOf(m.group(1)), m.group(2), Integer.valueOf(m.group(3)))))
                    .when(l -> l.state().inScores()),
            // any other line ends the leaderboard
            Rule.<Line>of("dungeon.scores-end", S, ANY, (m, l) -> event(new ScoresEnded()))
                    .then(Disposition.CONTINUE),
            rule("dungeon.rewards-header", "^Rewards:$", (m, l) -> event(new RewardsStarted())),
            rule("dungeon.reward-gems", "^\\+([\\d,]+)G$", (m, l) -> event(new RewardGems(num(m.group(1)))))
                    .when(l -> l.state().inRewards()),
            rule(
                            "dungeon.reward-received",
                            "^(\\S+) has received: (.+)$",
                            (m, l) -> event(new RewardReceived(m.group(1))))
                    .when(l -> l.state().inRewards()),
            // the "left the dungeon" line normally comes first
            rule(
                            "dungeon.teleport-out",
                            "^You will be teleported out in \\d+ seconds\\.$",
                            (m, l) -> event(new TeleportOut()))
                    .then(Disposition.PASS_ON),
            rule(
                            "dungeon.left",
                            "^\\[Dungeon\\] (\\S+) has left the dungeon\\.$",
                            (m, l) -> event(new DungeonLeft(m.group(1))))
                    .then(Disposition.PASS_ON));

    /** "Completion Time: 1h 2m 3s" in seconds (any part may be missing). */
    private static long seconds(Matcher m) {
        long h = m.group(1) == null ? 0 : Long.parseLong(m.group(1));
        long mi = m.group(2) == null ? 0 : Long.parseLong(m.group(2));
        long se = m.group(3) == null ? 0 : Long.parseLong(m.group(3));
        return h * 3600 + mi * 60 + se;
    }
}
