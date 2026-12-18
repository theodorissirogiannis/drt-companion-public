package com.drtheory.companion.app.menu;

import com.drtheory.companion.app.ChatHistoryLive;
import com.drtheory.companion.app.SessionControl;
import com.drtheory.companion.app.menu.SettingsTable.Category;
import com.drtheory.companion.app.menu.SettingsTable.Row;
import com.drtheory.companion.core.config.CompanionConfig;
import com.drtheory.companion.core.config.Setting;
import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.core.domain.ProcKind;
import com.drtheory.companion.core.domain.ProcPlace;
import com.drtheory.companion.core.io.Lang;
import com.drtheory.companion.core.sound.CustomSounds;
import com.drtheory.companion.feature.hud.HudLayout;
import com.drtheory.companion.feature.hud.HudPos;
import com.drtheory.companion.feature.hud.PlayerState;
import com.drtheory.companion.feature.hud.StatPanel;
import com.drtheory.companion.feature.map.AdvancedMapSettings;
import com.drtheory.companion.feature.map.CaveMode;
import com.drtheory.companion.feature.map.NameMode;
import com.drtheory.companion.feature.map.view.MapLayerToggles;
import com.drtheory.companion.feature.map.view.MiniMapConfig;
import com.drtheory.companion.feature.orbing.OrbSettings;
import com.drtheory.companion.platform.session.Session;
import com.drtheory.companion.platform.sound.ProcSounds;

/** What the Settings screen's rows read and change: the stored switch of a row, a click on a toggle or a stepper. */
final class SettingsActions {

    private SettingsActions() {}

    /** The stored switch (a module being off doesn't change it). */
    static boolean on(Row r) {
        if (r.setting() != null) return r.setting().stored();
        String key = r.key();
        MapLayerToggles.Layer ml = MapLayerToggles.ofRow(key);
        if (ml != null) return MapLayerToggles.on(ml);
        if (key.startsWith("mm.")) return MiniMapConfig.on(minimapFlag(key));
        AdvancedMapSettings adv = AdvancedMapSettings.ofRow(key);
        if (adv != null) return adv.on();
        if (key.equals("capture")) return Session.capturing();
        if (key.equals("hud")) return Session.hudEnabled();
        throw new IllegalArgumentException(key);
    }

    private static MiniMapConfig.Flag minimapFlag(String key) {
        for (MiniMapConfig.Flag f : MiniMapConfig.Flag.values()) if (("mm." + f.id).equals(key)) return f;
        throw new IllegalArgumentException(key);
    }

    static void toggle(Row r) {
        if (r.setting() != null) {
            boolean v = !r.setting().stored();
            CompanionConfig.update(r.setting(), v);
            if (r.setting() == Settings.MODULE_DEBUG) {
                CompanionConfig.update(Settings.DEBUG_LOGGING, v); // the 3.1.2 key, kept equal for a rollback
                Session.chat(Lang.get(v ? "drtcompanion.menu.debugOn" : "drtcompanion.menu.debugOff"));
            }
            return;
        }
        String key = r.key();
        MapLayerToggles.Layer ml = MapLayerToggles.ofRow(key);
        if (ml != null) {
            MapLayerToggles.set(ml, !MapLayerToggles.on(ml));
            return;
        }
        if (key.startsWith("mm.")) {
            MiniMapConfig.Flag f = minimapFlag(key);
            MiniMapConfig.set(f, !MiniMapConfig.on(f));
            return;
        }
        AdvancedMapSettings adv = AdvancedMapSettings.ofRow(key);
        if (adv != null) {
            adv.set(!adv.on());
            return;
        }
        if (key.equals("capture")) {
            SessionControl.toggleCapture();
            return;
        }
        if (key.equals("hud")) {
            Session.setHudEnabled(!Session.hudEnabled());
            CompanionConfig.update(Settings.HUD_ENABLED, Session.hudEnabled());
            return;
        }
        throw new IllegalArgumentException(key);
    }

    /** The master switch of a tab: its first kind-4 row (null master = always on). */
    static boolean masterOn(Category c) {
        if (c.master() == null) return true;
        for (Row r : c.rows()) if (r.kind() == 4 && r.key().equals(c.master())) return on(r);
        throw new IllegalArgumentException(c.master());
    }

    private static long trinketsResetAt;

    /** The Settings button: forgets the worn trinkets and tells the player how they come back. */
    static void resetTrinkets() {
        PlayerState.clearTrinkets();
        trinketsResetAt = System.currentTimeMillis();
        Session.chat(Lang.get("drtcompanion.menu.trinketsCleared", PlayerState.REFRESH_HINT));
    }

    private static long chatClearedAt;

    /** The Settings button: deletes the kept main chat and guild lines. */
    static void clearChatHistory() {
        ChatHistoryLive.clear();
        chatClearedAt = System.currentTimeMillis();
    }

    /** Whether the clear-chat button was clicked in the last 6 s (the row then says so). */
    static boolean chatClearedRecently(long now) {
        return chatClearedAt != 0 && now - chatClearedAt < 6000L;
    }

    /** Whether the reset button was clicked in the last 6 s (the row then shows the hint). */
    static boolean trinketsResetRecently(long now) {
        return trinketsResetAt != 0 && now - trinketsResetAt < 6000L;
    }

    /** Debug session age stepper: +1 (Shift 7), right-click -1. */
    static void stepKeepDays(boolean right, boolean shift) {
        int step = shift ? 7 : 1;
        CompanionConfig.update(Settings.DEBUG_KEEP_DAYS, Settings.DEBUG_KEEP_DAYS.get() + (right ? -step : step));
    }

    /** Debug size cap stepper: +256 MB (Shift 1 GB), right-click -256 MB; 0 = no cap. */
    static void stepDebugCap(boolean right, boolean shift) {
        int step = shift ? 1024 : 256;
        CompanionConfig.update(Settings.DEBUG_MAX_MB, Settings.DEBUG_MAX_MB.get() + (right ? -step : step));
    }

    /** Debug entity radius stepper: +8 (Shift 32), right-click -8. */
    static void stepDebugRadius(boolean right, boolean shift) {
        int step = shift ? 32 : 8;
        CompanionConfig.update(Settings.DEBUG_RADIUS, Settings.DEBUG_RADIUS.get() + (right ? -step : step));
    }

    static void stepNames(boolean right) {
        NameMode m = NameMode.parse(Settings.MAP_NAMES.get());
        CompanionConfig.update(Settings.MAP_NAMES, (right ? m.previous() : m.next()).id());
    }

    static void stepCaves(boolean right) {
        CaveMode m = CaveMode.parse(Settings.MAP_CAVES.get());
        CompanionConfig.update(Settings.MAP_CAVES, (right ? m.next().next() : m.next()).id());
    }

    static void stepElement(String key, boolean right) {
        HudPos.El el = HudPos.get(key);
        if (el != null)
            HudPos.setMode(el, right ? el.mode().previous() : el.mode().next());
    }

    static void stepOrb(String key, boolean right, boolean shift) {
        if (key.equals("defaultLimit")) {
            CompanionConfig.setInt(
                    "orbing", "defaultLimit", OrbSettings.stepLimit(OrbSettings.defaultLimit(), !right, shift));
        } else {
            OrbSettings.cycleMinimum(key, right);
        }
    }

    static void stepMinimap(String key, boolean right) {
        MiniMapConfig.stepChoice(key, right ? -1 : 1);
    }

    /** The enemy health card size after a click: 25 up (right-click down) in 75..200, wrapping round. */
    static int nextPlateScale(int current, boolean right) {
        int v = current + (right ? -25 : 25);
        return v > 200 ? 75 : v < 75 ? 200 : v;
    }

    /** The rift / gateway minimum tier after a click: up one (right-click down) in 1..5, wrapping round. */
    static int nextEventTier(int current, boolean right) {
        int v = current + (right ? -1 : 1);
        return v > 5 ? 1 : v < 1 ? 5 : v;
    }

    static void stepEventTier(boolean right) {
        CompanionConfig.update(Settings.EVENT_MIN_TIER, nextEventTier(Settings.EVENT_MIN_TIER.get(), right));
    }

    /** The Play button of a proc sound row: plays the kind's sound event now. */
    static void playProcSound(String kindId) {
        ProcSounds.play(ProcKind.byId(kindId));
    }

    /** The sound files the player has put in the sounds folder. */
    static java.util.List<String> soundFiles() {
        return CustomSounds.list(ProcSounds.folder());
    }

    /** A click on a "sound file" row: the next file (right-click: the previous one); the bundled sound comes between the ends. */
    static void stepSoundFile(String kindId, boolean right) {
        Setting<String> s = Settings.procSoundFile(ProcKind.byId(kindId));
        CompanionConfig.update(s, CustomSounds.step(soundFiles(), s.stored(), right));
    }

    /** A click on a "DR's proc line" row: the next place (right-click: the previous one). */
    static void stepProcLine(String kindId, boolean right) {
        Setting<String> s = Settings.procLine(ProcKind.byId(kindId));
        ProcPlace p = ProcPlace.parse(s.stored());
        CompanionConfig.update(s, (right ? p.previous() : p.next()).id());
    }

    /** Basic and Full swap places on a click (either button). */
    static void stepCombatDetail() {
        CompanionConfig.update(Settings.COMBAT_DETAIL, Settings.combatFull() ? "basic" : "full");
    }

    static void stepPlate(boolean right) {
        CompanionConfig.update(Settings.PLATE_SCALE, nextPlateScale(Settings.PLATE_SCALE.get(), right));
    }

    /**
     * A click on a Stats panel section or cell: switches it when it can be switched. True when the preset buttons have to
     * be rebuilt (the layout was a preset and is now custom).
     */
    static boolean toggleStatsRow(Row r) {
        if (r.kind() == 2 || HudLayout.sectionOn(r.section())) {
            if (r.kind() == 2) HudLayout.setSection(r.key(), !HudLayout.sectionOn(r.key()));
            else HudLayout.setItem(r.section(), r.key(), !HudLayout.itemSwitch(r.section(), r.key()));
            boolean wasCustom = HudLayout.CUSTOM.equals(HudLayout.activePreset());
            HudLayout.saveCustom(StatPanel.sections(SettingsTable.zeroSource(), 0, true));
            return !wasCustom;
        }
        return false;
    }
}
