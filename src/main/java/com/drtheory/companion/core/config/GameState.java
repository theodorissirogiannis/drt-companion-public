package com.drtheory.companion.core.config;

import com.drtheory.companion.core.io.AtomicFiles;
import com.drtheory.companion.core.io.DataLayout;
import com.drtheory.companion.core.io.FolderVersions;
import com.drtheory.companion.core.io.LogTag;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.File;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;
import org.jspecify.annotations.Nullable;

/**
 * What the mod learned or observed, kept in the {@code state/} folders of the modules and not in the config (3.1.3): the worn trinkets and their buffs,
 * fish buffs, joined rifts and gateways, learned cooldowns, crossbow magazines, spent hearthstone charges, the player's alignment and
 * account, learned augment prices, the Enchanter's orb minimums, and the named elites list. One {@link StateFile} per kind.
 *
 * <p>{@link #open} runs once at startup, right after the config is read: it binds every file to the folder and, the first time, copies
 * what an older jar kept in the config into the files, and then removes those keys from the config; only after the config is kept as
 * {@code drtcompanion.json.pre-3.1.3.bak}, and nothing else in the config changes. The two steps (1 the copy, 2 the removal) are
 * recorded in the folder's {@code migrations.json} ({@value #STEP}), so a state file the player deletes later is not filled from the
 * config again, and a config that is already clean is not touched.
 */
public final class GameState {

    /** The one-off step in {@code migrations.json}. */
    public static final String STEP = "state-from-config";

    /** The step's number: 1 is the 3.1.3 move. */
    public static final int STEP_NUMBER = 1;

    /** The step's second number: the moved keys are removed from the config. */
    public static final int STEP_NUMBER_STRIPPED = 2;

    /** The tag of the config's backup: {@code drtcompanion.json.pre-3.1.3.bak}. */
    public static final String BACKUP_TAG = "pre-3.1.3";

    /** The folder inside the data folder. */
    public static final String DIR = "state";

    private static final StateFile TRINKETS = new StateFile("trinkets");
    private static final StateFile TRINKET_BUFFS = new StateFile("trinket-buffs");
    private static final StateFile FISH_BUFFS = new StateFile("fish-buffs");
    private static final StateFile JOINED_EVENTS = new StateFile("joined-events");
    private static final StateFile COOLDOWNS = new StateFile("cooldowns");
    private static final StateFile CROSSBOWS = new StateFile("crossbows");
    private static final StateFile HEARTH = new StateFile("hearth");
    private static final StateFile PLAYER = new StateFile("player");
    private static final StateFile AUGMENT_COSTS = new StateFile("augment-costs");
    private static final StateFile ORBING = new StateFile("orbing");
    private static final StateFile NAMED_ELITES = new StateFile("named-elites");
    private static final StateFile REFINERY = new StateFile("refinery");
    private static final StateFile CHAT_CHANNEL = new StateFile("chat-channel");

    private static final List<StateFile> ALL = List.of(
            TRINKETS,
            TRINKET_BUFFS,
            FISH_BUFFS,
            JOINED_EVENTS,
            COOLDOWNS,
            CROSSBOWS,
            HEARTH,
            PLAYER,
            AUGMENT_COSTS,
            ORBING,
            NAMED_ELITES,
            REFINERY,
            CHAT_CHANNEL);

    /** The worn trinkets: {@code amulet}, {@code ring}, {@code gloves}, {@code lure}, {@code relic} to the item's name. */
    public static StateFile trinkets() {
        return TRINKETS;
    }

    /** Each trinket's buff line, by the trinket's name. */
    public static StateFile trinketBuffs() {
        return TRINKET_BUFFS;
    }

    /** Each fish's stats, by name and by "name|seconds". */
    public static StateFile fishBuffs() {
        return FISH_BUFFS;
    }

    /** The rifts and gateways joined: "kind|place" to the time (ms) joined, or "" once left. */
    public static StateFile joinedEvents() {
        return JOINED_EVENTS;
    }

    /** Learned cooldown lengths (ms), the potion count, and the ability / jump key labels DR's HUD showed. */
    public static StateFile cooldowns() {
        return COOLDOWNS;
    }

    /** The bolts each crossbow holds, learned: {@code byName} is "name=count;...". */
    public static StateFile crossbows() {
        return CROSSBOWS;
    }

    /** The times (ms) the Hearthstone's charges were spent: {@code spent} is "t1,t2,...". */
    public static StateFile hearth() {
        return HEARTH;
    }

    /** The player's alignment and the one-way hash of the account the trinkets belong to. */
    public static StateFile player() {
        return PLAYER;
    }

    /** The learned gem price of an augment roll, by "tier.mythic level". */
    public static StateFile augmentCosts() {
        return AUGMENT_COSTS;
    }

    /** The orb buff minimums the guild Enchanter sold the player ({@code reforgeMin}, {@code divinityMin}). */
    public static StateFile orbing() {
        return ORBING;
    }

    /** The named elites, {@code elites}: "Name:tier" strings. */
    public static StateFile namedElites() {
        return NAMED_ELITES;
    }

    /**
     * The guild village's refinery: per orb kind ({@code divinity.}, {@code reforge.}) the {@code phase} ("running" / "ready"), the
     * {@code end} time (ms), the last seen full duration {@code full} (ms) and whether the end is {@code exact}; per ore
     * ({@code ore.<Name>.}) the {@code n} stored, {@code max}, the time {@code at} (ms) it was seen, and the measured rate.
     */
    public static StateFile refinery() {
        return REFINERY;
    }

    /** The chat channel typed messages go to by default: {@code current} and {@code previous} ("LOCAL", "GLOBAL", "GUILD", "PARTY"). */
    public static StateFile chatChannel() {
        return CHAT_CHANNEL;
    }

    private static final UnaryOperator<String> WHOLE = k -> k;

    /** One section of the config and where it goes. */
    private record Move(String section, StateFile to, UnaryOperator<String> keys) {
        static Move whole(String section, StateFile to) {
            return new Move(section, to, WHOLE);
        }
    }

    private static final List<Move> MOVES = List.of(
            Move.whole("trinkets", TRINKETS),
            Move.whole("trinketBuffs", TRINKET_BUFFS),
            Move.whole("fishBuffs", FISH_BUFFS),
            Move.whole("joinedEvents", JOINED_EVENTS),
            Move.whole("cooldowns", COOLDOWNS),
            Move.whole("crossbowMagazine", CROSSBOWS),
            Move.whole("hearth", HEARTH),
            Move.whole("player", PLAYER),
            new Move("augment", AUGMENT_COSTS, k -> k.startsWith("cost.") ? k.substring("cost.".length()) : null),
            new Move("orbing", ORBING, k -> k.equals("reforgeMin") || k.equals("divinityMin") ? k : null));

    /**
     * Binds every state file to the {@code state/} folder of its module ({@link DataLayout#stateOwner}), then runs the one-off copy from the config. {@code config} and {@code configRoot}
     * are the config file and its parsed tree when it was read; null when there was none to read (a new install, or an unreadable file,
     * which is kept aside: nothing is copied and the step is not recorded, so a repaired file is copied next time).
     */
    public static void open(File dataDir, @Nullable File config, @Nullable JsonObject configRoot, boolean readable) {
        for (StateFile f : ALL) f.bind(DataLayout.stateDir(dataDir, DataLayout.stateOwner(f.fileName())));
        File core = DataLayout.coreDir(dataDir);
        int done = readable ? FolderVersions.step(core, STEP) : STEP_NUMBER_STRIPPED;
        if (done >= STEP_NUMBER_STRIPPED) {
            seedNamedElites();
            return;
        }
        boolean haveConfig = config != null && configRoot != null && config.isFile() && hasAnything(configRoot);
        if (haveConfig && !AtomicFiles.keepTaggedBackup(config, BACKUP_TAG)) {
            seedNamedElites();
            return; // no backup, no move and no clean-up: the next launch tries again
        }
        boolean copied = false;
        if (haveConfig) {
            if (done < STEP_NUMBER) copied = copyFromConfig(configRoot);
            strip(configRoot);
        }
        seedNamedElites();
        FolderVersions.stampSteps(core, Map.of(STEP, STEP_NUMBER_STRIPPED));
        if (copied)
            org.slf4j.LoggerFactory.getLogger("DRT Companion")
                    .info(LogTag.CORE + "Game data moved from the config to the {}/ folders of the modules", DIR);
    }

    private static boolean copyFromConfig(JsonObject configRoot) {
        boolean copied = false;
        for (Move m : MOVES) {
            JsonElement s = configRoot.get(m.section());
            if (s != null && s.isJsonObject() && !m.to().existedOnDisk())
                copied |= m.to().adopt(s.getAsJsonObject(), m.keys()) > 0;
        }
        JsonElement elites = configRoot.get("namedElites");
        if (elites != null && elites.isJsonArray() && !NAMED_ELITES.existedOnDisk())
            copied |= NAMED_ELITES.adoptElement("elites", elites);
        return copied;
    }

    /** Removes the moved keys from the config tree: whole sections, and only the moved keys of {@code augment} and {@code orbing}. */
    private static void strip(JsonObject configRoot) {
        for (Move m : MOVES) {
            JsonElement s = configRoot.get(m.section());
            if (s == null || !s.isJsonObject()) continue;
            if (m.keys() == WHOLE) configRoot.remove(m.section());
            else s.getAsJsonObject().keySet().removeIf(k -> m.keys().apply(k) != null);
        }
        JsonElement elites = configRoot.get("namedElites");
        if (elites != null && elites.isJsonArray()) configRoot.remove("namedElites");
    }

    private static boolean hasAnything(JsonObject root) {
        if (root.has("namedElites")) return true;
        for (Move m : MOVES) if (root.has(m.section())) return true;
        return false;
    }

    /** A new install, or a state folder without the list, starts with the built-in named elites. */
    private static void seedNamedElites() {
        JsonElement e = NAMED_ELITES.element("elites");
        if (e != null && e.isJsonArray()) return;
        NAMED_ELITES.setElement("elites", NamedElites.defaults());
    }

    /** For tests: every state file back to empty and not bound to a folder. */
    public static void unbindAll() {
        for (StateFile f : ALL) f.unbind();
    }

    private GameState() {}
}
