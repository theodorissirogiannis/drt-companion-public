package com.drtheory.companion.core.io.migrate;

import com.drtheory.companion.core.io.AtomicFiles;
import com.drtheory.companion.core.io.Gsons;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

/**
 * 3.2.0: settings that moved into their module's own config section keep their values. Each row of {@link #MOVES} copies
 * {@code <from>.<key>} to {@code <to>.<key>} when the new key is not there yet; the old key stays (an older jar reads the
 * file as before, this one no longer reads it). The refinery's three rows were {@code ui.refineryHud / refineryOres /
 * refineryChat}. Running again changes nothing.
 */
public final class SettingsSectionStep implements MigrationStep {

    /** One moved key: the section it was in, the section it is in now and its key. */
    record Move(String from, String to, String key) {}

    static final List<Move> MOVES = List.of(
            new Move("ui", "refinery", "refineryHud"),
            new Move("ui", "refinery", "refineryOres"),
            new Move("ui", "refinery", "refineryChat"));

    /** The HUD module's settings: {@code ui.<key>} (and {@code effects.itemFindTitle}) became {@code hud.<key>}. */
    static final List<Move> HUD_MOVES = hudMoves();

    private static List<Move> hudMoves() {
        List<Move> out = new java.util.ArrayList<>();
        for (String k :
                ("slotOverlay gearHud pouchHud oreHud dropHud energyHud restyleHotbar hideVanillaStatus abilityBars"
                                + " foodWarning weaponHud hearthHud lowHpTint lowEnergyTint readyHud mobHealthHud partyNameColours"
                                + " lightPvpNames headhunterCoins plateScale partyHud objectivesHud dpsHud crossbowHud"
                                + " hideOffhandCrossbow frameXp frameFood potionHud mountHud showCoords trinketHud miniQuests"
                                + " durabilityPop detach67")
                        .split(" ")) out.add(new Move("ui", "hud", k));
        out.add(new Move("effects", "hud", "itemFindTitle"));
        return List.copyOf(out);
    }

    /** The run, combat, channel, death, dry, debug and event modules' settings: {@code capture / runs / ui.<key>} became {@code <module>.<key>}. */
    static final List<Move> MODULE_MOVES = moduleMoves();

    private static List<Move> moduleMoves() {
        List<Move> out = new java.util.ArrayList<>();
        for (String k : "chatOnAcquire hudCorner hudScale".split(" ")) out.add(new Move("ui", "capture", k));
        for (String k :
                "autoRuns dungeonRuns conquestRuns nameRuns safeRegionKeywords runResumeMinutes chestLootRadius freshDropMaxAgeSeconds"
                        .split(" ")) out.add(new Move("runs", "capture", k));
        out.add(new Move("ui", "channel", "chatChannelTag"));
        out.add(new Move("ui", "death", "deathMessages"));
        out.add(new Move("ui", "dry", "dryTracker"));
        out.add(new Move("ui", "combat", "combatKeep"));
        out.add(new Move("capture", "debug", "debugRadius"));
        out.add(new Move("map", "event", "eventMinTier"));
        return List.copyOf(out);
    }

    private final String id;
    private final String description;
    private final List<Move> moves;

    /** The 3.2.0 step of the refinery's settings. */
    public SettingsSectionStep() {
        this("drtcompanion:core/settings-refinery", "refinery settings moved into their own config section", MOVES);
    }

    SettingsSectionStep(String id, String description, List<Move> moves) {
        this.id = id;
        this.description = description;
        this.moves = moves;
    }

    /** The step of the HUD module's settings. */
    public static SettingsSectionStep hud() {
        return new SettingsSectionStep(
                "drtcompanion:core/settings-hud", "HUD settings moved into their own config section", HUD_MOVES);
    }

    /** The step of the run, combat, channel, death, dry and debug modules' settings. */
    public static SettingsSectionStep modules() {
        return new SettingsSectionStep(
                "drtcompanion:core/settings-modules",
                "module settings moved into their own config sections",
                MODULE_MOVES);
    }

    @Override
    public String id() {
        return id;
    }

    @Override
    public String description() {
        return description;
    }

    @Override
    public void apply(Context ctx) throws Exception {
        File f = ctx.configFile();
        if (!f.isFile()) return;
        JsonObject root;
        try {
            JsonElement parsed = JsonParser.parseString(Files.readString(f.toPath(), StandardCharsets.UTF_8));
            if (!parsed.isJsonObject()) return;
            root = parsed.getAsJsonObject();
        } catch (RuntimeException unreadable) {
            return; // CompanionConfig quarantines a file it cannot read
        }
        if (!convert(root, moves)) return;
        AtomicFiles.write(f, Gsons.PRETTY.toJson(root));
        ctx.log().info("settings-sections: moved settings copied to their module section");
    }

    /** Copies the moved keys in {@code root}; false when there was nothing to copy. */
    static boolean convert(JsonObject root) {
        return convert(root, MOVES);
    }

    static boolean convert(JsonObject root, List<Move> moves) {
        boolean changed = false;
        for (Move m : moves) {
            JsonElement from = root.get(m.from());
            if (from == null || !from.isJsonObject() || !from.getAsJsonObject().has(m.key())) continue;
            JsonElement to = root.get(m.to());
            if (to != null && !to.isJsonObject()) continue; // not ours to replace
            if (to == null) {
                to = new JsonObject();
                root.add(m.to(), to);
            }
            if (to.getAsJsonObject().has(m.key())) continue;
            to.getAsJsonObject().add(m.key(), from.getAsJsonObject().get(m.key()));
            changed = true;
        }
        return changed;
    }
}
