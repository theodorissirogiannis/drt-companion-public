package com.drtheory.companion.core.config;

import static com.drtheory.companion.core.config.Setting.bool;
import static com.drtheory.companion.core.config.Setting.integer;
import static com.drtheory.companion.core.config.Setting.moduleSwitch;
import static com.drtheory.companion.core.config.Setting.string;

import com.drtheory.companion.core.domain.ProcKind;
import com.drtheory.companion.core.domain.ProcPlace;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The settings table of config/drtcompanion.json: one {@link Setting} per typed key.
 */
public final class Settings {

    /** Modules (Settings tabs), stored as {@code modules.<id>.enabled} (the old keys became these in the 3.2.0 step {@code drtcompanion:core/modules-map}): switching one off acts as if all of its parts were off, without changing them (a gated setting answers false; {@link Setting#stored()} and CompanionConfig.raw() give the stored value). */
    public static final Setting<Boolean> MODULE_HUD = moduleSwitch("drtcompanion:hud", true);

    public static final Setting<Boolean> MODULE_CHATS = moduleSwitch("drtcompanion:hud/chat_feed", true);
    public static final Setting<Boolean> MODULE_AUGMENT = moduleSwitch("drtcompanion:augment", true);
    public static final Setting<Boolean> MODULE_ORBING = moduleSwitch("drtcompanion:orbing", true);
    public static final Setting<Boolean> MODULE_SHOPPING = moduleSwitch("drtcompanion:shopping", true);

    public static final Setting<Boolean> MODULE_PROTECTION = moduleSwitch("drtcompanion:protection", true);

    public static final Setting<Boolean> MODULE_WIKI = moduleSwitch("drtcompanion:wiki", true);
    /**
     * modules.drtcompanion:debug: the Debug module, off by default. Off, no capture stream writes (DebugStreams); the streams' own switches keep
     * their values. A file from 3.1.2 or older that had {@code capture.debugLogging} on starts with the module on (the 3.2.0 modules-map step).
     */
    public static final Setting<Boolean> MODULE_DEBUG = moduleSwitch("drtcompanion:debug", false);
    /** debug.entities: entities.jsonl, every entity within {@code debug.radius} (seen / changed / gone). */
    public static final Setting<Boolean> DEBUG_ENTITIES = bool("debug", "entities", true);
    /** debug.containers: containers.jsonl, every container screen with all slots. */
    public static final Setting<Boolean> DEBUG_CONTAINERS = bool("debug", "containers", true);
    /** debug.hud: hud.jsonl, the sidebar scoreboard, the tab list header / footer and the boss bars. */
    public static final Setting<Boolean> DEBUG_HUD = bool("debug", "hud", true);
    /** debug.actionBar: actionbar.jsonl, the action-bar lines. */
    public static final Setting<Boolean> DEBUG_ACTION_BAR = bool("debug", "actionBar", true);
    /** debug.dialogs: dialogs.jsonl, the server dialogs (smiths, Enchanter) with their widgets and clicks. */
    public static final Setting<Boolean> DEBUG_DIALOGS = bool("debug", "dialogs", true);
    /** debug.particles: the particle rows of particles.jsonl. */
    public static final Setting<Boolean> DEBUG_PARTICLES = bool("debug", "particles", true);
    /** debug.sounds: the sound rows of particles.jsonl. */
    public static final Setting<Boolean> DEBUG_SOUNDS = bool("debug", "sounds", true);
    /** debug.probes: the vault particle, chest probe, chest state and unknown fish variant rows of particles.jsonl. */
    public static final Setting<Boolean> DEBUG_PROBES = bool("debug", "probes", true);
    /** debug.channels: channels.jsonl, the plugin channels the server sends. */
    public static final Setting<Boolean> DEBUG_CHANNELS = bool("debug", "channels", true);
    /** debug.perf: perf.jsonl, the map's per-subsystem timings (and the timing line on the map screen). */
    public static final Setting<Boolean> DEBUG_PERF = bool("debug", "perf", true);
    /** debug.events: the notes other features add to hud.jsonl (off-hand state, hot zones, map clicks, unknown ores, spawn checks). */
    public static final Setting<Boolean> DEBUG_EVENTS = bool("debug", "events", true);

    /**
     * capture.saveToDisk: "Save runs to disk", on by default (capture is passive: the whole point is to catch real
     * drops). Off, the live facts still flow but no run file, day log or run list is written ({@code Session.saving()}
     * follows it). The 3.2.4 step {@code drtcompanion:core/capture-required} turns the old Capture switch off into this.
     */
    public static final Setting<Boolean> SAVE_TO_DISK = bool("capture", "saveToDisk", true);

    public static final Setting<Integer> AUTOSAVE_SECONDS = integer("capture", "autosaveSeconds", 15);
    /** The 3.1.2 single switch, kept in the file for a rollback and no longer read: the Debug module ({@link #MODULE_DEBUG}) mirrors it. */
    public static final Setting<Boolean> DEBUG_LOGGING = bool("capture", "debugLogging", false);
    /** Debug sessions older than {@link #DEBUG_KEEP_DAYS} days are deleted when the game starts (the open session never). */
    public static final Setting<Boolean> DEBUG_PRUNE_AUTO = bool("capture", "debugPruneAuto", true);
    /** The age in days from which a debug session is old: used by the launch clean-up and the "delete older than N days" button in Settings. */
    public static final Setting<Integer> DEBUG_KEEP_DAYS = integer("capture", "debugKeepDays", 7, 1, 365);
    /** The most the debug sessions may take together, in MB: when they pass it the oldest closed sessions are deleted (never the open one); 0 = no cap. */
    public static final Setting<Integer> DEBUG_MAX_MB = integer("capture", "debugMaxMb", 2048, 0, 1_000_000);
    /** Closed day and debug logs older than two days are compressed to {@code .jsonl.gz} when the game starts (every reader opens either form). */
    public static final Setting<Boolean> COMPRESS_LOGS = bool("capture", "compressLogs", true);

    public static final Setting<Boolean> HUD_ENABLED = bool("ui", "hudEnabled", true);
    /** The "» MENU" button in the restyled player inventory's side column (opens the mod's menu). */
    public static final Setting<Boolean> INVENTORY_MENU_BUTTON = bool("ui", "inventoryMenuButton", true);
    /** Gap (scaled px) between the HUD and the screen edges. */
    public static final Setting<Integer> HUD_MARGIN = integer("ui", "hudMargin", 8);
    /** The id of the active colour theme ({@code drt_classic}, a bundled or a player's {@code config/drtcompanion-themes/<id>.json}). */
    public static final Setting<String> THEME = string("ui", "theme", "drt_classic");
    /** A custom accent ({@code #RRGGBB}) over any theme; empty uses the theme's own. */
    public static final Setting<String> THEME_ACCENT = string("ui", "themeAccent", "");
    /** Cycle the accent's hue (about 6 s a cycle). */
    public static final Setting<Boolean> THEME_CHROMA = bool("ui", "themeChroma", false);
    /**
     * Beta: how much the combat HUD says. {@code basic} (default): each DPS meter shows its DPS and median hit; {@code full}: the meter's
     * total and the estimate, proc, weapon-split and PvP lines under it. Replaces the 3.1.1 switch {@code combatLines} (on is {@code full});
     * a file that has only the old key is read as that (see {@link #migrateCombatDetail}).
     */
    public static final Setting<String> COMBAT_DETAIL = string("ui", "combatDetail", "basic");
    /** Beta: count a proc from its sound when DR's combat message for it is off in /toggles (the accuracy sound always counts). */
    public static final Setting<Boolean> COMBAT_SOUNDS = bool("ui", "combatSounds", false);

    /** Dedicated chat sections: the mod's own lines / DR's EXP lines leave the main chat. */
    public static final Setting<Boolean> CHAT_SECTION_DRT =
            bool("ui", "chatSectionDrt", true).gatedBy(MODULE_CHATS);

    public static final Setting<Boolean> CHAT_SECTION_EXP =
            bool("ui", "chatSectionExp", true).gatedBy(MODULE_CHATS);
    /** DR's damage lines ("611 DMG -> X", "-5 HP (X)") and combat notices ("* CRIT *") in their own DMG section. */
    public static final Setting<Boolean> CHAT_SECTION_DMG =
            bool("ui", "chatSectionDmg", true).gatedBy(MODULE_CHATS);
    /** Guild chat ("<TAG> …", any guild) in its own window above the classic chat. */
    public static final Setting<Boolean> CHAT_SECTION_GUILD =
            bool("ui", "chatSectionGuild", true).gatedBy(MODULE_CHATS);
    /** Party chat ("<P> …") in its own window above the guild one. */
    public static final Setting<Boolean> CHAT_SECTION_PARTY =
            bool("ui", "chatSectionParty", true).gatedBy(MODULE_CHATS);
    /** Private messages ("FROM …" / "TO …", every player) in one window above the party one. */
    public static final Setting<Boolean> CHAT_SECTION_MESSAGES =
            bool("ui", "chatSectionMessages", true).gatedBy(MODULE_CHATS);
    /** Keep the main chat and the guild section until the player clears them; off = days older than 7 are deleted. */
    public static final Setting<Boolean> CHAT_KEEP_HISTORY = bool("ui", "chatKeepHistory", false);
    /** A timestamp ("[14:05]", grey) in front of every chat line: the main chat and the DRT, DMG, EXP and guild sections. */
    public static final Setting<Boolean> CHAT_TIMESTAMPS =
            bool("ui", "chatTimestamps", true).gatedBy(MODULE_CHATS);
    /** The timestamps show seconds too ("[14:05:09]"). */
    public static final Setting<Boolean> CHAT_TIMESTAMP_SECONDS = bool("ui", "chatTimestampSeconds", false);
    /** Diagnostics: list the slowest contributions of the last window (and write nothing); default off. */
    public static final Setting<Boolean> MEASURE_PERF = bool("diagnostics", "measurePerf", false);
    /** effects.soundItemFind: a sound when DR prints an Item Find proc. */
    public static final Setting<Boolean> PROC_SOUND_ITEM_FIND = bool("effects", "soundItemFind", true);
    /** effects.soundGemFind: off by default, Gem Find procs are by far the most frequent. */
    public static final Setting<Boolean> PROC_SOUND_GEM_FIND = bool("effects", "soundGemFind", false);
    /** effects.soundKeyFind: a sound on a Key Find proc (vault key or key fragment). */
    public static final Setting<Boolean> PROC_SOUND_KEY_FIND = bool("effects", "soundKeyFind", true);
    /** effects.soundLootBuff: a sound when a player's Loot Buff gives you a drop. */
    public static final Setting<Boolean> PROC_SOUND_LOOT_BUFF = bool("effects", "soundLootBuff", true);
    /** effects.soundFile<Kind>: a file of config/drtcompanion/sounds/ (.ogg or .wav) that replaces the bundled sound; empty = the bundled sound. */
    public static final Setting<String> PROC_SOUND_FILE_ITEM_FIND = string("effects", "soundFileItemFind", "");

    public static final Setting<String> PROC_SOUND_FILE_GEM_FIND = string("effects", "soundFileGemFind", "");
    public static final Setting<String> PROC_SOUND_FILE_KEY_FIND = string("effects", "soundFileKeyFind", "");
    public static final Setting<String> PROC_SOUND_FILE_LOOT_BUFF = string("effects", "soundFileLootBuff", "");
    /** effects.lineItemFind: where DR's Item Find line goes: "main", "drt" or "hidden". */
    public static final Setting<String> PROC_LINE_ITEM_FIND = string("effects", "lineItemFind", "main");

    public static final Setting<String> PROC_LINE_GEM_FIND = string("effects", "lineGemFind", "main");
    public static final Setting<String> PROC_LINE_KEY_FIND = string("effects", "lineKeyFind", "main");
    public static final Setting<String> PROC_LINE_LOOT_BUFF = string("effects", "lineLootBuff", "main");
    /** Party / alignment bonus and relic modifier lines. */
    public static final Setting<String> PROC_LINE_OTHER = string("effects", "lineOther", "main");

    /** The sound switch of a proc kind (null for a kind without a sound). */
    public static Setting<Boolean> procSound(ProcKind k) {
        return switch (k) {
            case ITEM_FIND -> PROC_SOUND_ITEM_FIND;
            case GEM_FIND -> PROC_SOUND_GEM_FIND;
            case KEY_FIND -> PROC_SOUND_KEY_FIND;
            case LOOT_BUFF -> PROC_SOUND_LOOT_BUFF;
            case OTHER, TREASURE_FIND, JUNK_FIND, DOUBLE_FIND, TRIPLE_FIND -> null;
        };
    }

    /** The custom sound file setting of a proc kind (null for a kind without a sound). */
    public static Setting<String> procSoundFile(ProcKind k) {
        return switch (k) {
            case ITEM_FIND -> PROC_SOUND_FILE_ITEM_FIND;
            case GEM_FIND -> PROC_SOUND_FILE_GEM_FIND;
            case KEY_FIND -> PROC_SOUND_FILE_KEY_FIND;
            case LOOT_BUFF -> PROC_SOUND_FILE_LOOT_BUFF;
            case OTHER, TREASURE_FIND, JUNK_FIND, DOUBLE_FIND, TRIPLE_FIND -> null;
        };
    }

    /** The "where does DR's line go" setting of a proc kind. */
    public static Setting<String> procLine(ProcKind k) {
        return switch (k) {
            case ITEM_FIND -> PROC_LINE_ITEM_FIND;
            case GEM_FIND -> PROC_LINE_GEM_FIND;
            case KEY_FIND -> PROC_LINE_KEY_FIND;
            case LOOT_BUFF -> PROC_LINE_LOOT_BUFF;
            case OTHER, TREASURE_FIND, JUNK_FIND, DOUBLE_FIND, TRIPLE_FIND -> PROC_LINE_OTHER;
        };
    }

    /** Where DR's line of this proc kind goes now: the main chat when the Chats module is off. */
    public static ProcPlace procPlace(ProcKind k) {
        return MODULE_CHATS.get() ? ProcPlace.parse(procLine(k).get()) : ProcPlace.MAIN;
    }

    /** Every setting in the order the file has always been read (a fresh file gets its keys in this order). */
    private static final List<Setting<?>> SYNC_ORDER = List.of(
            AUTOSAVE_SECONDS,
            DEBUG_LOGGING,
            HUD_ENABLED,
            HUD_MARGIN,
            INVENTORY_MENU_BUTTON,
            THEME,
            THEME_ACCENT,
            THEME_CHROMA,
            COMBAT_DETAIL,
            COMBAT_SOUNDS,
            CHAT_SECTION_DRT,
            CHAT_SECTION_EXP,
            CHAT_SECTION_DMG,
            CHAT_SECTION_GUILD,
            CHAT_SECTION_PARTY,
            CHAT_SECTION_MESSAGES,
            CHAT_KEEP_HISTORY,
            CHAT_TIMESTAMPS,
            CHAT_TIMESTAMP_SECONDS,
            PROC_SOUND_ITEM_FIND,
            PROC_SOUND_GEM_FIND,
            PROC_SOUND_KEY_FIND,
            PROC_SOUND_LOOT_BUFF,
            PROC_SOUND_FILE_ITEM_FIND,
            PROC_SOUND_FILE_GEM_FIND,
            PROC_SOUND_FILE_KEY_FIND,
            PROC_SOUND_FILE_LOOT_BUFF,
            PROC_LINE_ITEM_FIND,
            PROC_LINE_GEM_FIND,
            PROC_LINE_KEY_FIND,
            PROC_LINE_LOOT_BUFF,
            PROC_LINE_OTHER,
            MODULE_HUD,
            MODULE_CHATS,
            MODULE_AUGMENT,
            MODULE_ORBING,
            MODULE_SHOPPING,
            MODULE_PROTECTION,
            MODULE_WIKI,
            MODULE_DEBUG,
            SAVE_TO_DISK,
            DEBUG_PRUNE_AUTO,
            DEBUG_KEEP_DAYS,
            DEBUG_MAX_MB,
            COMPRESS_LOGS,
            DEBUG_ENTITIES,
            DEBUG_CONTAINERS,
            DEBUG_HUD,
            DEBUG_ACTION_BAR,
            DEBUG_DIALOGS,
            DEBUG_PARTICLES,
            DEBUG_SOUNDS,
            DEBUG_PROBES,
            DEBUG_CHANNELS,
            DEBUG_PERF,
            DEBUG_EVENTS);

    /** The settings the modules registered ({@link #register}), after the host's own in every list. */
    private static final java.util.concurrent.CopyOnWriteArrayList<Setting<?>> MODULE_SETTINGS =
            new java.util.concurrent.CopyOnWriteArrayList<>();

    /**
     * Adds a setting a module declares (its page of the Settings screen names it): it is read from the file with the others
     * from now on, and at once when the file is already loaded (a module registers after the config was read). Registering
     * the same setting again does nothing.
     */
    public static void register(Setting<?> setting) {
        if (SYNC_ORDER.contains(setting) || !MODULE_SETTINGS.addIfAbsent(setting)) return;
        if (CompanionConfig.loaded()) setting.sync();
    }

    /** Every setting, in the order the file has always been read, then the modules' in registration order. */
    public static List<Setting<?>> all() {
        List<Setting<?>> out = new java.util.ArrayList<>(SYNC_ORDER);
        out.addAll(MODULE_SETTINGS);
        return List.copyOf(out);
    }

    static void syncAll() {
        migrateCombatDetail();
        for (Setting<?> s : SYNC_ORDER) s.sync();
        for (Setting<?> s : MODULE_SETTINGS) s.sync();
    }

    /** A file with the 3.1.1 {@code ui.combatLines} and no {@code ui.combatDetail}: on is "full", off is "basic". The old key stays. */
    static void migrateCombatDetail() {
        com.google.gson.JsonObject ui = CompanionConfig.cat("ui");
        if (ui.has("combatDetail") || !ui.has("combatLines")) return;
        try {
            ui.addProperty("combatDetail", ui.get("combatLines").getAsBoolean() ? "full" : "basic");
        } catch (RuntimeException notABoolean) {
            // an old switch that is not a boolean never counted: the default stays
        }
    }

    /** Whether the combat HUD shows the full detail. */
    public static boolean combatFull() {
        return "full".equals(COMBAT_DETAIL.get());
    }

    /** The values as they are now, to put back with {@link #restore} (tests that load a config). */
    static Map<Setting<?>, Object> snapshot() {
        Map<Setting<?>, Object> out = new LinkedHashMap<>();
        for (Setting<?> s : all()) out.put(s, s.stored());
        return out;
    }

    static void restore(Map<Setting<?>, Object> saved) {
        saved.forEach(Setting::restore);
    }

    private Settings() {}
}
