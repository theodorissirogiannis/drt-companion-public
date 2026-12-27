package com.drtheory.companion.feature.combat;

import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.api.v0.SettingsEntry;
import com.drtheory.companion.api.v0.SettingsPage;
import com.drtheory.companion.core.combat.Proc;
import com.drtheory.companion.core.combat.Tally;
import com.drtheory.companion.core.config.Setting;
import com.drtheory.companion.core.config.Settings;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** The combat module's settings: section {@code combat} of drtcompanion.json (the upgrade step {@code drtcompanion:core/settings-modules} copies the 3.1.x values). */
public final class CombatSettings {

    /** Combat records are kept until the player clears them; off = records that ended over 7 days ago are deleted. */
    public static final Setting<Boolean> COMBAT_KEEP = Setting.bool("combat", "combatKeep", false);

    /** The DPS meter window (layout key {@code dps}); the key it had on the HUD module's page, and shown whenever the combat module runs. */
    public static final Setting<Boolean> DPS_HUD = Setting.bool("hud", "dpsHud", true);

    /** Each of the four DPS meter lines on or off. */
    public static final Setting<Boolean>
            METER_PVE_OUT = Setting.bool("combat", "meterPveOut", true).gatedBy(DPS_HUD),
            METER_PVE_IN = Setting.bool("combat", "meterPveIn", true).gatedBy(DPS_HUD),
            METER_PVP_OUT = Setting.bool("combat", "meterPvpOut", true).gatedBy(DPS_HUD),
            METER_PVP_IN = Setting.bool("combat", "meterPvpIn", true).gatedBy(DPS_HUD);

    /** Under the meter (full detail): the main weapon and the crossbow on two lines ({@code split}) or one ({@code joined}). */
    public static final Setting<String> METER_WEAPONS = Setting.string("combat", "meterWeapons", "split");

    /** Under the meter (full detail): the main weapon, crossbow, ability and Thorns / Reflect lines, each on or off. */
    public static final Setting<Boolean>
            METER_MAIN = Setting.bool("combat", "meterMain", true).gatedBy(DPS_HUD),
            METER_CROSSBOW = Setting.bool("combat", "meterCrossbow", true).gatedBy(DPS_HUD),
            METER_ABILITY = Setting.bool("combat", "meterAbility", true).gatedBy(DPS_HUD),
            METER_SOURCES = Setting.bool("combat", "meterSources", true).gatedBy(DPS_HUD);

    /** Under the meter (full detail): the proc lines (your procs, those on you and their estimates) and the defence line. */
    public static final Setting<Boolean>
            METER_PROCS = Setting.bool("combat", "meterProcs", true).gatedBy(DPS_HUD),
            METER_DEFENCE = Setting.bool("combat", "meterDefence", true).gatedBy(DPS_HUD);

    /** Under each player's damage line in a PvP fight: that player's dodges, blocks, reflects and guards against you. */
    public static final Setting<Boolean> METER_PLAYER_DEFENCE =
            Setting.bool("combat", "meterPlayerDefence", true).gatedBy(METER_DEFENCE);

    /** The Shake It Off row under the meter: the ailments the node cleared early and the seconds it removed. */
    public static final Setting<Boolean> METER_SHAKE_IT_OFF =
            Setting.bool("combat", "meterShakeItOff", true).gatedBy(METER_PROCS);

    /** The Death Rites row under the meter: the procs that took 2 s off Death's Grasp and the seconds they saved. */
    public static final Setting<Boolean> METER_DEATH_RITES =
            Setting.bool("combat", "meterDeathRites", true).gatedBy(METER_PROCS);

    /** The Holy Blessing row under the meter: the heals estimated as doubled and the HP the doubling gave. */
    public static final Setting<Boolean> METER_HOLY_BLESSING =
            Setting.bool("combat", "meterHolyBlessing", true).gatedBy(METER_SOURCES);

    /** The procs the meter can show, each with its own switch (yours and the same one on you share it). */
    static final List<String> PROC_KEYS = List.of(
            "crit", "execute", "shatter", "cleave", "crush", "scorch", "purify", "shock", "void", "poison", "chill",
            "slow", "glow", "silence");

    /** The defences the meter can show, each with its own switch (yours and the opponent's share it). */
    static final List<String> DEFENCE_KEYS = List.of("dodge", "block", "reflect", "guard");

    /** One switch per proc and per defence under the meter (yours and the same one on you, or the opponent's, share it). */
    public static final Setting<Boolean>
            PROC_CRIT = Setting.bool("combat", "meterProcCrit", true).gatedBy(METER_PROCS),
            PROC_EXECUTE = Setting.bool("combat", "meterProcExecute", true).gatedBy(METER_PROCS),
            PROC_SHATTER = Setting.bool("combat", "meterProcShatter", true).gatedBy(METER_PROCS),
            PROC_CLEAVE = Setting.bool("combat", "meterProcCleave", true).gatedBy(METER_PROCS),
            PROC_CRUSH = Setting.bool("combat", "meterProcCrush", true).gatedBy(METER_PROCS),
            PROC_SCORCH = Setting.bool("combat", "meterProcScorch", true).gatedBy(METER_PROCS),
            PROC_PURIFY = Setting.bool("combat", "meterProcPurify", true).gatedBy(METER_PROCS),
            PROC_SHOCK = Setting.bool("combat", "meterProcShock", true).gatedBy(METER_PROCS),
            PROC_VOID = Setting.bool("combat", "meterProcVoid", true).gatedBy(METER_PROCS),
            PROC_POISON = Setting.bool("combat", "meterProcPoison", true).gatedBy(METER_PROCS),
            PROC_CHILL = Setting.bool("combat", "meterProcChill", true).gatedBy(METER_PROCS),
            PROC_SLOW = Setting.bool("combat", "meterProcSlow", true).gatedBy(METER_PROCS),
            PROC_GLOW = Setting.bool("combat", "meterProcGlow", true).gatedBy(METER_PROCS),
            PROC_SILENCE = Setting.bool("combat", "meterProcSilence", true).gatedBy(METER_PROCS),
            DEFENCE_DODGE = Setting.bool("combat", "meterDefenceDodge", true).gatedBy(METER_DEFENCE),
            DEFENCE_BLOCK = Setting.bool("combat", "meterDefenceBlock", true).gatedBy(METER_DEFENCE),
            DEFENCE_REFLECT =
                    Setting.bool("combat", "meterDefenceReflect", true).gatedBy(METER_DEFENCE),
            DEFENCE_GUARD = Setting.bool("combat", "meterDefenceGuard", true).gatedBy(METER_DEFENCE);

    private static final Map<String, Setting<Boolean>> SHOW = new LinkedHashMap<>();

    static {
        SHOW.put("crit", PROC_CRIT);
        SHOW.put("execute", PROC_EXECUTE);
        SHOW.put("shatter", PROC_SHATTER);
        SHOW.put("cleave", PROC_CLEAVE);
        SHOW.put("crush", PROC_CRUSH);
        SHOW.put("scorch", PROC_SCORCH);
        SHOW.put("purify", PROC_PURIFY);
        SHOW.put("shock", PROC_SHOCK);
        SHOW.put("void", PROC_VOID);
        SHOW.put("poison", PROC_POISON);
        SHOW.put("chill", PROC_CHILL);
        SHOW.put("slow", PROC_SLOW);
        SHOW.put("glow", PROC_GLOW);
        SHOW.put("silence", PROC_SILENCE);
        SHOW.put("dodge", DEFENCE_DODGE);
        SHOW.put("block", DEFENCE_BLOCK);
        SHOW.put("reflect", DEFENCE_REFLECT);
        SHOW.put("guard", DEFENCE_GUARD);
    }

    private static String cap(String k) {
        return Character.toUpperCase(k.charAt(0)) + k.substring(1);
    }

    /** The proc's key without its side ({@code out.crit} and {@code in.crit} are {@code crit}; {@code my.guard.gain} is {@code guard}). */
    static String baseKey(Proc p) {
        String k = p.key().substring(p.key().indexOf('.') + 1);
        int dot = k.indexOf('.');
        return (dot < 0 ? k : k.substring(0, dot)).toLowerCase(Locale.ROOT);
    }

    /** Whether the meter's lines show {@code p}: its group (procs or defence) is on and so is its own switch. */
    static boolean shown(Proc p) {
        boolean defence = p.name().startsWith("MY_") || p.name().startsWith("OPP_");
        if (!(defence ? METER_DEFENCE : METER_PROCS).get()) return false;
        Setting<Boolean> own = SHOW.get(baseKey(p));
        return own == null || own.get();
    }

    /** Whether the meter's lines show the damage line of the weapon kind or source {@code kind} ({@link Tally#KINDS}, {@link Tally#SOURCES}). */
    static boolean kindShown(String kind) {
        return switch (kind) {
            case Tally.MAIN -> METER_MAIN.get();
            case Tally.CROSSBOW -> METER_CROSSBOW.get();
            case Tally.ABILITY -> METER_ABILITY.get();
            default -> METER_SOURCES.get();
        };
    }

    /** Whether the meter's lines show the estimate line of the proc {@code key} ({@code execute}, {@code scorch}). */
    static boolean estimateShown(String key) {
        String proc = key.endsWith("Opp") ? key.substring(0, key.length() - 3) : key; // chillOpp: your chill on them
        Setting<Boolean> own = SHOW.get(proc);
        if (own == null) return true; // strength and resistance are no procs
        return METER_PROCS.get() && own.get();
    }

    /** The module's settings, for the host to register. */
    public static Setting<?>[] all() {
        List<Setting<?>> all = new ArrayList<>(List.of(
                COMBAT_KEEP,
                DPS_HUD,
                METER_PVE_OUT,
                METER_PVE_IN,
                METER_PVP_OUT,
                METER_PVP_IN,
                METER_WEAPONS,
                METER_MAIN,
                METER_CROSSBOW,
                METER_ABILITY,
                METER_SOURCES,
                METER_PROCS,
                METER_DEFENCE,
                METER_PLAYER_DEFENCE,
                METER_SHAKE_IT_OFF,
                METER_DEATH_RITES,
                METER_HOLY_BLESSING));
        all.addAll(SHOW.values());
        return all.toArray(new Setting<?>[0]);
    }

    /** The module's own tab of the Settings screen (it was a group of the Capture tab while combat needed the run module). */
    static SettingsPage page() {
        List<SettingsEntry> rows = new ArrayList<>(List.of(
                new SettingsEntry.Header("combatLog"),
                new SettingsEntry.Choice("combatDetail", Settings.COMBAT_DETAIL, List.of("basic", "full")),
                new SettingsEntry.Toggle("combatKeep", COMBAT_KEEP),
                new SettingsEntry.Toggle("dpsHud", DPS_HUD),
                new SettingsEntry.Toggle("combatSounds", Settings.COMBAT_SOUNDS),
                new SettingsEntry.Header("meterLines"),
                new SettingsEntry.Toggle("meterPveOut", METER_PVE_OUT),
                new SettingsEntry.Toggle("meterPveIn", METER_PVE_IN),
                new SettingsEntry.Toggle("meterPvpOut", METER_PVP_OUT),
                new SettingsEntry.Toggle("meterPvpIn", METER_PVP_IN),
                new SettingsEntry.Toggle("meterMain", METER_MAIN),
                new SettingsEntry.Toggle("meterCrossbow", METER_CROSSBOW),
                new SettingsEntry.Choice("meterWeapons", METER_WEAPONS, List.of("split", "joined")),
                new SettingsEntry.Toggle("meterAbility", METER_ABILITY),
                new SettingsEntry.Toggle("meterSources", METER_SOURCES),
                new SettingsEntry.Toggle("meterProcs", METER_PROCS),
                new SettingsEntry.Toggle("meterDefence", METER_DEFENCE),
                new SettingsEntry.Toggle("meterPlayerDefence", METER_PLAYER_DEFENCE),
                new SettingsEntry.Toggle("meterShakeItOff", METER_SHAKE_IT_OFF),
                new SettingsEntry.Toggle("meterDeathRites", METER_DEATH_RITES),
                new SettingsEntry.Toggle("meterHolyBlessing", METER_HOLY_BLESSING),
                new SettingsEntry.Header("meterProcList")));
        for (String k : PROC_KEYS) rows.add(new SettingsEntry.Toggle("meterProc" + cap(k), SHOW.get(k)));
        rows.add(new SettingsEntry.Header("meterDefenceList"));
        for (String k : DEFENCE_KEYS) rows.add(new SettingsEntry.Toggle("meterDefence" + cap(k), SHOW.get(k)));
        return SettingsPage.tab(CombatDrtModule.ID, CombatDrtModule.ID, null, "modules", 15, rows);
    }

    /** Registers the settings and the page with the host. */
    public static void register(ModuleContext ctx) {
        ctx.settings().register(all());
        ctx.settings().page(page());
    }

    private CombatSettings() {}
}
