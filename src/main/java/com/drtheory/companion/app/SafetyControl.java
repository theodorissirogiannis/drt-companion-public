package com.drtheory.companion.app;

import com.drtheory.companion.app.host.ModuleHost;
import com.drtheory.companion.app.host.ModuleInfo;
import com.drtheory.companion.app.host.ModuleState;
import com.drtheory.companion.app.host.ModuleStates;
import com.drtheory.companion.core.config.CompanionConfig;
import com.drtheory.companion.core.config.ModuleOverlay;
import com.drtheory.companion.core.config.ModuleSwitches;
import com.drtheory.companion.core.diag.Bisect;
import com.drtheory.companion.core.diag.BisectFile;
import com.drtheory.companion.core.diag.CrashStreak;
import com.drtheory.companion.core.diag.ModLog;
import com.drtheory.companion.core.diag.SafeMode;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.core.io.Lang;
import com.drtheory.companion.core.io.PlayerNotices;
import com.drtheory.companion.core.io.PlayerNotices.Level;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * The Diagnostics controls that change how the launch runs: per-module verbose logging, safe mode (all modules held off for one
 * launch, the switches in the config untouched) and the module bisect. Nothing here starts on its own: the offer of safe mode and
 * every bisect question are issues the player answers.
 */
public final class SafetyControl {

    private static final ModLog LOG = ModLog.of(Id.of("core"));

    private static @Nullable Path dir;
    private static @Nullable ModuleHost host;
    private static @Nullable Bisect bisect;

    private SafetyControl() {}

    /** Before the modules load: reads safe mode (property and flag file) and resumes a bisect that was under way. */
    static void early(Path diagDir) {
        dir = diagDir;
        SafeMode.start(diagDir);
        if (SafeMode.active()) {
            LOG.warn("safe.start", "Safe mode: every module is held off this launch");
            return;
        }
        Bisect b = new BisectFile(diagDir).read();
        if (b != null) {
            bisect = b;
            ModuleOverlay.hold(b.off());
        }
    }

    /** After the host exists: the verbose switches of the config, and the issues of safe mode and of a running bisect. */
    static void install(ModuleHost h, int crashStreak) {
        host = h;
        for (String id : verboseIds()) ModLog.verbose(Id.parse(id), true);
        if (SafeMode.active()) {
            h.health().raise(CoreIssues.safeMode(SafeMode.byProperty(), SafetyControl::leaveSafeMode));
        } else if (CrashStreak.offerSafeMode(crashStreak)) {
            h.health().raise(CoreIssues.safeOffer(SafetyControl::restartInSafeMode, SafetyControl::dismissOffer));
        }
        if (bisect != null) show(bisect);
    }

    // ---- verbose logging

    /** The module ids that have verbose logging on in the config ({@code diagnostics.verbose.<id>}). */
    static List<String> verboseIds() {
        JsonObject d = CompanionConfig.peek("diagnostics");
        List<String> out = new ArrayList<>();
        try {
            JsonElement v = d == null ? null : d.get("verbose");
            if (v != null && v.isJsonObject())
                for (Map.Entry<String, JsonElement> e : v.getAsJsonObject().entrySet())
                    if (e.getValue().isJsonPrimitive() && e.getValue().getAsBoolean()) out.add(e.getKey());
        } catch (RuntimeException malformed) {
            // an unreadable entry is off
        }
        return out;
    }

    /** The module ids with verbose logging on, for the bug report. */
    public static List<String> verboseModules() {
        return verboseIds();
    }

    /** Whether verbose logging is on for the module {@code id}. */
    public static boolean verbose(String id) {
        return verboseIds().contains(id);
    }

    /** Switches verbose logging of the module {@code id} on or off, now and in the config. */
    public static void setVerbose(String id, boolean on) {
        Id module = Id.parse(id);
        ModLog.verbose(module, on);
        JsonObject d = CompanionConfig.cat("diagnostics");
        JsonObject v =
                d.has("verbose") && d.get("verbose").isJsonObject() ? d.getAsJsonObject("verbose") : new JsonObject();
        if (on) v.addProperty(id, true);
        else v.remove(id);
        if (v.size() == 0) d.remove("verbose");
        else d.add("verbose", v);
        CompanionConfig.save();
        LOG.info("verbose.switch", "Verbose logging of {} is {}", id, on ? "on" : "off");
    }

    // ---- safe mode

    /** Whether this launch runs in safe mode. */
    public static boolean safe() {
        return SafeMode.active();
    }

    /** "Restart in safe mode": the next launch (only) starts with every module off; the player restarts the game. */
    public static void restartInSafeMode() {
        Path d = dir;
        if (d == null) return;
        boolean ok = SafeMode.requestNextLaunch(d);
        new CrashStreak(d).reset();
        clear(CoreIssues.SAFE_OFFER);
        notice("safe.next", ok ? "drtcompanion.notice.safeNext" : "drtcompanion.notice.safeFailed");
    }

    /** "Leave safe mode": clears the flag; the modules come back at the next normal launch. */
    public static void leaveSafeMode() {
        Path d = dir;
        if (d != null) SafeMode.cancelRequest(d);
        notice(
                "safe.leave",
                SafeMode.byProperty() ? "drtcompanion.notice.safeLeaveProperty" : "drtcompanion.notice.safeLeave");
    }

    private static void dismissOffer() {
        Path d = dir;
        if (d != null) new CrashStreak(d).reset();
        clear(CoreIssues.SAFE_OFFER);
    }

    // ---- bisect

    /** Whether a bisect is under way. */
    public static boolean bisecting() {
        return bisect != null;
    }

    /** "Find the module causing a problem": starts the search over the modules that run now. */
    public static void startBisect() {
        ModuleHost h = host;
        Path d = dir;
        if (h == null || d == null) return;
        if (SafeMode.active()) {
            notice("bisect.safe", "drtcompanion.notice.bisectSafe");
            return;
        }
        if (bisect != null) {
            show(bisect);
            return;
        }
        List<String> on = new ArrayList<>();
        Map<String, List<String>> deps = new HashMap<>();
        for (ModuleInfo m : ModuleStates.infos()) {
            Id id = m.id();
            if (id == null || ModuleHost.CORE.equals(id) || m.state() != ModuleState.ACTIVE) continue;
            var required = ModuleStates.descriptor(id);
            if (required != null && required.required()) continue; // a required module is never a suspect
            on.add(id.toString());
            List<String> d2 = new ArrayList<>();
            for (Id r : ModuleStates.requires(id)) d2.add(r.toString());
            var desc = ModuleStates.descriptor(id);
            Id parent = desc == null ? null : desc.parent();
            if (parent != null) d2.add(parent.toString());
            deps.put(id.toString(), d2);
        }
        if (on.size() < 2) {
            notice("bisect.few", "drtcompanion.notice.bisectFew");
            return;
        }
        apply(Bisect.start(on, deps));
    }

    private static void answer(boolean stillThere) {
        Bisect b = bisect;
        if (b != null) apply(b.answer(stillThere));
    }

    /** "Stop": nothing is held off, the file goes, and the modules are as the switches say. */
    static void stopBisect() {
        Path d = dir;
        if (d != null) new BisectFile(d).delete();
        bisect = null;
        ModuleOverlay.clear();
        clear(CoreIssues.BISECT);
        switchesChanged();
    }

    private static void apply(Bisect b) {
        Path d = dir;
        bisect = b;
        if (d != null) new BisectFile(d).write(b);
        ModuleOverlay.hold(b.off());
        switchesChanged();
        show(b);
        LOG.info(
                "bisect.step",
                "Bisect step {}: {} suspects, {} held off",
                b.step(),
                b.suspects().size(),
                b.off().size());
    }

    private static void show(Bisect b) {
        ModuleHost h = host;
        if (h == null) return;
        if (b.done()) {
            String culprit = b.culprit();
            if (culprit == null) {
                stopBisect();
                return;
            }
            Path d = dir;
            // the search is over: the modules are back; the answer stays until the player acts on it
            if (d != null) new BisectFile(d).write(b);
            ModuleOverlay.clear();
            switchesChanged();
            h.health()
                    .raise(CoreIssues.bisectFound(
                            com.drtheory.companion.app.host.ModuleNames.of(Id.parse(culprit)),
                            () -> {
                                ModuleSwitches.set(culprit, false);
                                stopBisect();
                            },
                            SafetyControl::stopBisect));
            return;
        }
        h.health()
                .raise(CoreIssues.bisectAsk(
                        b.step(),
                        b.suspects().size(),
                        b.off().size(),
                        () -> answer(true),
                        () -> answer(false),
                        SafetyControl::stopBisect));
    }

    private static void switchesChanged() {
        ModuleHost h = host;
        if (h != null) h.switchesChanged();
    }

    private static void clear(Id issue) {
        ModuleHost h = host;
        if (h != null) h.health().clear(issue);
    }

    private static void notice(String key, String langKey) {
        PlayerNotices.shared().show(key, Level.WARN, Lang.get(langKey));
    }
}
