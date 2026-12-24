package com.drtheory.companion.feature.capture.model;

import com.drtheory.companion.core.domain.Rarity;
import com.drtheory.companion.core.domain.RunCounters.FishBuffs;
import com.drtheory.companion.core.domain.RunCounters.FishFortune;
import com.drtheory.companion.core.domain.RunCounters.GatewayDrops;
import com.drtheory.companion.core.domain.RunCounters.Gateways;
import com.drtheory.companion.core.domain.RunCounters.Gems;
import com.drtheory.companion.core.domain.RunCounters.HotZoneElitesCounts;
import com.drtheory.companion.core.domain.RunCounters.Pvp;
import com.drtheory.companion.core.domain.RunCounters.RiftTitans;
import com.drtheory.companion.core.domain.Tier;
import com.drtheory.companion.core.domain.worldevent.Conquest;
import com.drtheory.companion.core.text.Stamp;
import com.drtheory.companion.core.text.Strip;
import com.drtheory.companion.feature.capture.ConquestResult;
import com.drtheory.companion.feature.capture.DungeonMounts;
import com.drtheory.companion.feature.capture.DungeonScore;
import com.drtheory.companion.feature.capture.RunTracker;
import com.drtheory.companion.ui.Theme;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.ToIntFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The text of a run's details pane (pure): the DETAILS lines of a run row (per-type breakdowns, elites by name,
 * gateways, titans, altars, dungeons), the one-line gear drops and the plain-words start / end reasons.
 */
public final class RunDetails {

    private static final Pattern RARITY_LEVEL_HEAD =
            Pattern.compile("^(Common|Uncommon|Rare|Epic|Legendary|Mythic|Unique)\\b.*\\[Lv \\d+\\]");

    private static final Pattern RARITY_LEVEL_LINE =
            Pattern.compile("^(Common|Uncommon|Rare|Epic|Legendary|Mythic|Unique).*\\[Lv \\d+\\].*$");

    /** The event rows a run's details list besides its counters. */
    public record Extras(
            List<JsonObject> gateways, List<JsonObject> titans, List<JsonObject> altars, List<JsonObject> dungeons) {}

    private final ToIntFunction<String> materialTier;

    /** {@code materialTier} maps an item id to its tier from the material (0 when unknown). */
    public RunDetails(ToIntFunction<String> materialTier) {
        this.materialTier = materialTier;
    }

    /**
     * One row per drop, stats in the game's own tooltip format on the same line:
     * "Leather Leggings T1 Lv18 Common · HP: +51  ARMOR: +3 - 4  ENERGY REGEN: +2.82/s | DEX: +196  VIT: +184".
     * Lore blocks (separated by blank lines) are joined with " | "; the closing rarity / level line is left out.
     */
    public static String itemLine(JsonObject d) {
        int tier = d.has("tier") ? d.get("tier").getAsInt() : 0;
        String rarity = RunRows.str(d, "rarity");
        StringBuilder sb = new StringBuilder();
        sb.append('\u00a7').append(Rarity.codeOf(rarity)).append(nz(RunRows.str(d, "name")));
        if (tier > 0)
            sb.append(" \u00a7")
                    .append(Theme.tierCode(Tier.of(tier)))
                    .append("T")
                    .append(tier);
        if (d.has("level") && d.get("level").getAsInt() > 0)
            sb.append(" \u00a77Lv").append(d.get("level").getAsInt());
        if (d.has("enchant") && d.get("enchant").getAsInt() > 0)
            sb.append(" \u00a7b+").append(d.get("enchant").getAsInt());
        if (rarity != null)
            sb.append(" \u00a7")
                    .append(Rarity.codeOf(rarity))
                    .append("\u00a7o")
                    .append(Rarity.displayOf(rarity))
                    .append("\u00a7r");
        StringBuilder stats = new StringBuilder();
        boolean newBlock = false;
        if (d.has("lore") && d.get("lore").isJsonArray()) {
            for (JsonElement el : d.getAsJsonArray("lore")) {
                String l = el.getAsString();
                String clean = Strip.strip(l).trim();
                if (clean.isEmpty()) {
                    newBlock = stats.length() > 0;
                    continue;
                }
                if (RARITY_LEVEL_LINE.matcher(clean).matches()) continue;
                if (stats.length() > 0) stats.append(newBlock ? " \u00a78| " : "  ");
                stats.append(l.trim()).append("\u00a7r");
                newBlock = false;
            }
        }
        if (stats.length() > 0) sb.append(" \u00a78\u00b7 ").append(stats);
        return sb.toString();
    }

    /** "Modifiers: a · b": the dungeon modifiers DR printed when the run's dungeon was entered; nothing when the run has none. */
    static void modifiersLine(List<String> out, JsonObject r) {
        if (!r.has("dungeonModifiers") || !r.get("dungeonModifiers").isJsonArray()) return;
        StringBuilder sb = new StringBuilder();
        for (JsonElement m : r.getAsJsonArray("dungeonModifiers")) {
            String text = m.getAsString().trim();
            if (text.isEmpty()) continue;
            if (sb.length() > 0) sb.append(" §8· §f");
            sb.append(text.endsWith(".") ? text.substring(0, text.length() - 1) : text);
        }
        if (sb.length() > 0) out.add("§7Modifiers: §f" + sb);
    }

    /** "Kill scores 1) a 944 · 2) b 943": every row of the dungeon's leaderboard; nothing for a row from before they were kept. */
    static void scoresLine(List<String> out, JsonObject dungeon) {
        StringBuilder sb = new StringBuilder();
        for (DungeonScore s : DungeonScore.read(dungeon)) {
            if (sb.length() > 0) sb.append(" §8· §f");
            sb.append(s.rank())
                    .append(") ")
                    .append(s.player())
                    .append(" §7")
                    .append(s.score())
                    .append("§f");
        }
        if (sb.length() > 0) out.add("   §7Kill scores §f" + sb);
    }

    /**
     * A conquest run's guild board: one line per guild with its points and every player's points; nothing for a run without a {@code conquest}
     * field. The board is DR's final one when the run saw it, else the last one seen.
     */
    static void conquestLines(List<String> out, JsonObject r) {
        List<Conquest.Entry> board = ConquestResult.board(r);
        String name = ConquestResult.field(r, "name");
        if (name == null && board.isEmpty()) return;
        String near = ConquestResult.field(r, "near");
        out.add("§6⚔ " + nz(name) + (near != null ? " §7near " + near : "") + " §8· "
                + (ConquestResult.isFinal(r) ? "§7final board" : "§7last board seen"));
        String mine = ConquestResult.field(r, "guild");
        for (Conquest.Entry e : board) {
            StringBuilder sb = new StringBuilder("   §f" + e.rank() + ". ");
            sb.append(mine != null && mine.equalsIgnoreCase(e.guild()) ? "§a" : "§f")
                    .append(e.guild());
            if (e.guildName() != null) sb.append(" §8(").append(e.guildName()).append(')');
            sb.append(" §e").append(String.format("%,d", e.points()));
            int i = 0;
            for (Conquest.Player p : e.players()) {
                sb.append(i++ == 0 ? " §8: §7" : " §8· §7")
                        .append(p.name())
                        .append(' ')
                        .append(String.format("%,d", p.points()));
            }
            out.add(sb.toString());
        }
    }

    /** The DETAILS lines of one run, colour codes included; an empty line is a gap. */
    public List<String> lines(JsonObject r, Extras x) {
        List<String> out = new ArrayList<>();
        modifiersLine(out, r);
        conquestLines(out, r);
        list(out, r, "gearDropsByTierRarity", "§7Gear  ");
        list(out, r, "orbs", "§7Orbs  ");
        list(out, r, "tablets", "§7Tablets  ");
        list(out, r, "enchantScrolls", "§7Scrolls  ");
        list(out, r, "potions", "§7Potions  ");
        list(out, r, "keyFragments", "§7Key frags  ");
        list(out, r, "parchmentsByObjective", "§7Parchments  ");
        list(out, r, "killsByTier", "§7Kills by tier  ");
        list(out, r, "killsByMob", "§7Kills by mob  ");
        list(out, r, "namedEliteKills", "§6Named elites  ");
        list(out, r, "eliteKills", "§eElites  ");
        String hot = hotZoneLine(
                RunRows.c(r, HotZoneElitesCounts.CAT, HotZoneElitesCounts.KILLS),
                RunRows.c(r, HotZoneElitesCounts.CAT, HotZoneElitesCounts.SHARDS));
        if (hot != null) out.add(hot);
        list(out, r, "lootSlimeKills", "§7Loot slimes  ");
        list(out, r, "procs", "§7Procs  ");
        list(out, r, "riftsCleared", "§dRifts  ");
        list(out, r, "gatewaysCleared", "§cGateways  ");
        list(out, r, "altarRewards", "§5Altar rewards  ");
        list(out, r, "altarItemsLost", "§8Altar items lost  ");
        list(out, r, "procsBySource", "§7Proc sources  ");
        list(out, r, "vaults", "§6Vaults  ");
        list(out, r, "vaultsBySource", "§6Vault keys from  ");
        gemsLine(out, r);
        list(out, r, "beaconBuffs", "§bBeacons  ");
        list(out, r, "areasVisited", "§7Areas  ");
        professionBlock(
                out,
                r,
                "mining",
                "§6§lMINING",
                "§7Ores mined  ",
                "ores",
                "miningTreasure",
                null,
                new String[][] {
                    {"oreSaved", "Success Chance"},
                    {"doubleFind", "Double Find"},
                    {"tripleFind", "Triple Find"},
                    {"gemFind", "Gem Find"},
                    {"durabilitySaves", "Durability"},
                    {"fractured", "Fracturing"},
                    {"failed", "Failed"}
                },
                "Pickaxe");
        professionBlock(
                out,
                r,
                "fishing",
                "§b§lFISHING",
                "§7Fish caught  ",
                "fishCaughtMessages",
                "fishingTreasure",
                "fishingJunk",
                new String[][] {
                    {"fishSaved", "Catch Success"},
                    {"doubleFind", "Double Catch"},
                    {"tripleFind", "Triple Catch"},
                    {"fortune", "Fortune"},
                    {"failed", "Slipped off"}
                },
                "Spear");
        if (!RunRows.nonZero(r, FishFortune.CAT).isEmpty()) list(out, r, "fishFortune", "   §7Fortune made it  ");
        if (!RunRows.nonZero(r, FishBuffs.CAT).isEmpty()) list(out, r, "fishBuffs", "   §7Fish buffs eaten  ");
        if (RunRows.c(r, Pvp.CAT, Pvp.KILLS) + RunRows.c(r, Pvp.CAT, Pvp.DEATHS) > 0) {
            out.add("");
            out.add("§c§lPVP  §r§7kills §f" + RunRows.c(r, Pvp.CAT, Pvp.KILLS) + " §8· §7deaths §f"
                    + RunRows.c(r, Pvp.CAT, Pvp.DEATHS));
            list(out, r, "pvpKills", "   §7Killed  ");
            list(out, r, "killedBy", "   §7Killed by  ");
        }
        // GATEWAYS: each one you finished with your score, how many scored, the reward (SHOW) and what you picked up
        // inside.
        List<JsonObject> gws = x.gateways();
        if (!gws.isEmpty() || !RunRows.nonZero(r, GatewayDrops.CAT).isEmpty()) {
            out.add("");
            out.add("§c§lGATEWAYS  §r§7completed §f" + RunRows.c(r, Gateways.CAT, Gateways.COMPLETED) + "§7/"
                    + RunRows.c(r, Gateways.CAT, Gateways.JOINED));
            for (JsonObject gw : gws) {
                StringBuilder l = new StringBuilder(
                        "   §f" + nz(RunRows.str(gw, "gateway")) + " §8· §7score §e" + nz(RunRows.str(gw, "score")));
                if (gw.has("players"))
                    l.append(" §8(").append(gw.get("players").getAsInt()).append(" scored)");
                String rw = rewardList(gw);
                if (!rw.isEmpty()) l.append(" §8→ §7Reward ").append(rw);
                out.add(l.toString());
            }
            list(out, r, "gatewayDrops", "   §7End drops  ");
        }
        // RIFT TITANS: titan instances (Rift Stone → passage) with grade / tier and the rewards.
        List<JsonObject> titans = x.titans();
        if (!titans.isEmpty() || RunRows.c(r, RiftTitans.CAT, RiftTitans.DEFEATED) > 0) {
            out.add("");
            out.add("§5§lRIFT TITANS  §r§7defeated §f" + RunRows.c(r, RiftTitans.CAT, RiftTitans.DEFEATED));
            for (JsonObject t : titans) {
                int tier = t.has("tier") ? t.get("tier").getAsInt() : 0;
                out.add("   §f" + nz(RunRows.str(t, "grade")) + " Rift Titan"
                        + (tier > 0 ? " §" + Theme.tierCode(Tier.of(tier)) + "T" + tier : "") + " §8→ §7Rewards "
                        + rewardList(t));
            }
        }
        List<JsonObject> altars = x.altars();
        if (!altars.isEmpty()) {
            out.add("");
            out.add("§5§lALTARS");
            for (JsonObject a : altars) {
                String outcome = nz(RunRows.str(a, "outcome"));
                String badge = outcome.equals("success")
                        ? "§a✔ Success"
                        : outcome.equals("failed") ? "§c✘ Failed" : "§7○ " + pretty(outcome.toUpperCase(Locale.ROOT));
                StringBuilder line = new StringBuilder("   ")
                        .append(badge)
                        .append(" §8· §7")
                        .append(Stamp.time(a.get("t").getAsLong()));
                // Offered: "3× Conditioned Wooden Shield" (same item merged), coloured by rarity, tier tag.
                LinkedHashMap<String, Integer> offered = new LinkedHashMap<>();
                if (a.has("offered") && a.get("offered").isJsonArray()) {
                    for (JsonElement el : a.getAsJsonArray("offered")) {
                        JsonObject o = el.getAsJsonObject();
                        int tier = o.has("tier") && !o.get("tier").isJsonNull()
                                ? o.get("tier").getAsInt()
                                : 0;
                        String label = "§" + Rarity.codeOf(RunRows.str(o, "rarity")) + nz(RunRows.str(o, "name"))
                                + (tier > 0 ? " §" + Theme.tierCode(Tier.of(tier)) + "T" + tier : "");
                        int n = o.has("count") ? Math.max(1, o.get("count").getAsInt()) : 1;
                        offered.merge(label, n, Integer::sum);
                    }
                }
                StringBuilder off = new StringBuilder();
                for (Map.Entry<String, Integer> o : offered.entrySet()) {
                    if (off.length() > 0) off.append("§8, ");
                    off.append(o.getValue() > 1 ? "§7" + o.getValue() + "× " : "")
                            .append(o.getKey());
                }
                line.append(" §8· §7Offered ").append(off.length() > 0 ? off : "§8(not seen)");
                if (a.has("reward") && a.get("reward").isJsonObject())
                    line.append(" §8→ §7Reward ").append(rewardLabel(a.getAsJsonObject("reward")));
                out.add(line.toString());
            }
        }
        for (JsonObject d : x.dungeons()) {
            out.add("");
            String chance = RunRows.str(d, "transcendenceChancePct");
            out.add("§d⚑ " + nz(RunRows.str(d, "dungeon")) + " §7x" + nz(RunRows.str(d, "lootMultiplier")) + " · "
                    + RunTracker.formatDuration(d.get("completionTimeSec").getAsLong() * 1000L)
                    + (RunRows.str(d, "players") != null
                            ? " · " + RunRows.str(d, "players")
                                    + (d.get("players").getAsInt() == 1 ? " player" : " players")
                            : ""));
            out.add("   §bWisdom " + yes(d, "wisdomDropped") + " §8(" + RunRows.str(d, "wisdomOrbs")
                    + ")   §6Transcendence " + yes(d, "transcendenceDropped")
                    + (chance != null ? " §8(" + chance + "% chance)" : ""));
            out.add("   §7Scrap §f" + RunRows.str(d, "scrap") + "   §7Drops §f" + RunRows.str(d, "gear") + " gear + "
                    + RunRows.str(d, "otherDrops") + " other   §7Gems §f" + RunRows.str(d, "rewardGems"));
            scoresLine(out, d);
            if (RunRows.str(d, "mount") != null) {
                out.add("   §d"
                        + DungeonMounts.describe(
                                RunRows.str(d, "mount"),
                                d.has("mountDuplicate")
                                        && d.get("mountDuplicate").getAsBoolean(),
                                d.has("mountShards") ? d.get("mountShards").getAsLong() : 0));
            }
            if (d.has("rewards")
                    && d.get("rewards").isJsonArray()
                    && d.getAsJsonArray("rewards").size() > 0) {
                StringBuilder rw = new StringBuilder("   §7Rewards §f");
                int i = 0;
                for (JsonElement el : d.getAsJsonArray("rewards")) {
                    JsonObject o = el.getAsJsonObject();
                    if (i++ > 0) rw.append("§8, §f");
                    rw.append(RunRows.str(o, "name"))
                            .append(" §7x")
                            .append(o.has("count") ? o.get("count").getAsInt() : 1);
                }
                out.add(rw.toString());
            }
        }
        return out;
    }

    /** "Keen Ring T1 Rare, Orb of Wisdom" from an event row's "rewards" array (hover items). */
    private String rewardList(JsonObject row) {
        if (!row.has("rewards") || !row.get("rewards").isJsonArray()) return "";
        StringBuilder sb = new StringBuilder();
        for (JsonElement el : row.getAsJsonArray("rewards")) {
            if (!el.isJsonObject()) continue;
            if (sb.length() > 0) sb.append("§8, ");
            sb.append(rewardLabel(el.getAsJsonObject()));
        }
        return sb.toString();
    }

    /**
     * The reward comes from the chat hover, which carries no DR data: rarity is read from the tooltip's last line
     * ("Common [Lv 14]") and tier from the material (DrItem.materialTier: copper T1 … gold T5).
     */
    String rewardLabel(JsonObject rw) {
        String name = nz(RunRows.str(rw, "nameClean"));
        String rarity = RunRows.str(rw, "effectiveRarity");
        if (rarity == null && rw.has("loreClean") && rw.get("loreClean").isJsonArray()) {
            for (JsonElement el : rw.getAsJsonArray("loreClean")) {
                Matcher m = RARITY_LEVEL_HEAD.matcher(el.getAsString().trim());
                if (m.find()) rarity = m.group(1).toUpperCase(Locale.ROOT);
            }
        }
        int tier =
                rw.has("tier") && !rw.get("tier").isJsonNull() ? rw.get("tier").getAsInt() : 0;
        if (tier <= 0) tier = materialTier.applyAsInt(nz(RunRows.str(rw, "id")));
        return "§" + Rarity.codeOf(rarity) + name + (tier > 0 ? " §" + Theme.tierCode(Tier.of(tier)) + "T" + tier : "")
                + (rarity != null ? " §" + Rarity.codeOf(rarity) + "§o" + Rarity.displayOf(rarity) + "§r" : "");
    }

    /**
     * MINING / FISHING block: what the server put in your inventory (ores / fish), the tool levels gained, proc counts,
     * and treasure / junk finds kept apart from those (they are finds, not drops).
     */
    private static void professionBlock(
            List<String> out,
            JsonObject r,
            String cat,
            String title,
            String foundPrefix,
            String foundCat,
            String treasureCat,
            String junkCat,
            String[][] procs,
            String tool) {
        long levels = RunRows.c(r, cat, "levelUps");
        boolean any = levels > 0
                || !RunRows.nonZero(r, foundCat).isEmpty()
                || !RunRows.nonZero(r, treasureCat).isEmpty()
                || (junkCat != null && !RunRows.nonZero(r, junkCat).isEmpty());
        for (String[] p : procs) any |= RunRows.c(r, cat, p[0]) > 0;
        if (!any) return;
        out.add("");
        out.add(title + "  §r§7" + tool + " levels gained §f" + levels + " §8· §7XP §f" + RunRows.c(r, cat, "xp"));
        list(out, r, foundCat, "   " + foundPrefix);
        StringBuilder pl = new StringBuilder("   §7Procs  ");
        int n = 0;
        for (String[] p : procs) {
            long v = RunRows.c(r, cat, p[0]);
            if (v == 0) continue;
            if (n++ > 0) pl.append("§8, ");
            pl.append("§f").append(p[1]).append(" §7x").append(v);
        }
        if (n > 0) out.add(pl.toString());
        list(out, r, treasureCat, "   §6Treasure found  ");
        if (junkCat != null) list(out, r, junkCat, "   §8Junk found  ");
    }

    /** "Gems  received 113 · paid as tax 24 · territory bonus 3" — tax and territory bonus are different lines in DR. */
    private static void gemsLine(List<String> out, JsonObject r) {
        long tax = RunRows.c(r, Gems.CAT, Gems.TAXED_TO_GUILD), terr = RunRows.c(r, Gems.CAT, Gems.TERRITORY_BONUS);
        if (tax == 0 && terr == 0) return;
        out.add("§aGems  §7received §f" + RunRows.c(r, Gems.CAT, Gems.RECEIVED) + " §8· §7paid as tax §f" + tax
                + " §8· §7territory bonus §f" + terr);
    }

    /** "Hot zone elites  12 · shards 340 (28.3 each)" for a run's hot-zone elite kills and the portal shards they dropped; null when it had none (old runs have no such counters). */
    public static String hotZoneLine(long kills, long shards) {
        if (kills <= 0 && shards <= 0) return null;
        String line = "\u00a7eHot zone elites  \u00a7f" + kills + " \u00a78\u00b7 \u00a77shards \u00a7f" + shards;
        if (kills > 0) line += " \u00a77(" + String.format(Locale.ROOT, "%.1f", shards / (double) kills) + " each)";
        return line;
    }

    private static void list(List<String> out, JsonObject r, String cat, String prefix) {
        List<Map.Entry<String, Long>> items = RunRows.nonZero(r, cat);
        if (items.isEmpty()) return;
        StringBuilder line = new StringBuilder(prefix);
        // "Orb of Wisdom x2, Orb of Chaos x1"
        for (int i = 0; i < items.size(); i++) {
            if (i > 0) line.append("§8, ");
            line.append("§f")
                    .append(pretty(items.get(i).getKey()))
                    .append(" §7x")
                    .append(items.get(i).getValue());
        }
        out.add(line.toString());
    }

    /** Run start / end reasons in plain words: zone-driven ones are "Automatic". */
    public static String reason(String r) {
        if (r == null) return "-";
        if (r.startsWith("left_safe_zone") || r.equals("entered_safe_zone")) return "Automatic";
        if (r.equals("manual")) return "Manual";
        if (r.equals("new_run")) return "New run started";
        if (r.equals("unclean_shutdown")) return "Game closed";
        if (r.equals("in_progress")) return "In progress";
        return pretty(r);
    }

    /** "T1 COMMON" -> "T1 Common", "UNCOMMON_ENCHANTED_GEAR T1" -> "Uncommon Enchanted Gear T1", "BANDIT_TROVE" -> "Bandit Trove". */
    public static String pretty(String key) {
        StringBuilder out = new StringBuilder();
        for (String tok : key.replace('_', ' ').split(" ")) {
            if (tok.isEmpty()) continue;
            if (out.length() > 0) out.append(' ');
            boolean allCaps = tok.length() > 1 && tok.equals(tok.toUpperCase(Locale.ROOT)) && tok.matches(".*[A-Z].*");
            boolean tierLike = tok.matches("T\\d") || tok.matches("[A-Z]{2}-\\d+");
            out.append(allCaps && !tierLike ? tok.charAt(0) + tok.substring(1).toLowerCase(Locale.ROOT) : tok);
        }
        return out.toString();
    }

    /** The run's duration in ms (0 when the row has none). */
    public static long dur(JsonObject row) {
        return row.has("durationMs") ? row.get("durationMs").getAsLong() : 0;
    }

    private static String yes(JsonObject d, String k) {
        return d.has(k) && d.get(k).getAsBoolean() ? "§a✔" : "§c✘";
    }

    private static String nz(String s) {
        return s == null ? "-" : s;
    }
}
