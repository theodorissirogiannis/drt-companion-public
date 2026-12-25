package com.drtheory.companion.feature.dungeon;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.api.v0.HudPhase;
import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.api.v0.ui.UiAnchor;
import com.drtheory.companion.api.v0.ui.UiContribution;
import com.drtheory.companion.api.v0.ui.UiLayout;
import com.drtheory.companion.api.v0.ui.UiNode;
import com.drtheory.companion.api.v0.ui.UiSurface;
import com.drtheory.companion.api.v0.ui.VanillaPart;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.feature.capture.DungeonTracker;
import com.drtheory.companion.platform.sound.ProcSounds;
import com.drtheory.companion.ui.CoreTokens;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

/**
 * "Dungeon: T5 helper", the module's HUD element (Move HUD, scalable): the active lines of {@link T5Helper}, one per row, drawn
 * only while one is active (a sample while the layout is edited). Each line follows its own switch; its sound plays once when
 * the line appears.
 */
public final class T5Hud {

    /** The contribution id; its layout key is {@code drtcompanion:dungeon/t5}. */
    static final Id ID = Id.of("dungeon", "t5");

    /** Draw position among the panels. */
    static final int ORDER = 95;

    private static final T5Helper HELPER = new T5Helper();
    private static final float TXT = 1.0F;
    private static final int ROW_H = 11, PAD = 3, MIN_W = 90;

    /** The sample shown while the layout is edited. */
    private static final List<T5Helper.Line> SAMPLE = List.of(
            new T5Helper.Line(T5Helper.Kind.GLACIALS, "Kill 5 glacials"),
            new T5Helper.Line(T5Helper.Kind.RAMPAGE, "Stay still: Rampage"));

    private T5Hud() {}

    /** The element, anchored under the top of the screen's middle. */
    static UiContribution contribution(UiLayout layout) {
        return UiContribution.of(
                        ID,
                        UiSurface.OVERLAY,
                        UiAnchor.to(VanillaPart.SCREEN, UiAnchor.Edge.TOP, UiAnchor.Edge.TOP, 0, 40),
                        ORDER,
                        () -> model(layout))
                .visibleWhen(DungeonSettings.T5_HUD)
                .inPhase(HudPhase.PANELS);
    }

    /** The helper this element and the module's tick share. */
    static T5Helper helper() {
        return HELPER;
    }

    /** The shown lines: the active ones whose switch is on. */
    static List<T5Helper.Line> shown(T5Helper h) {
        return h.lines().stream()
                .filter(l -> DungeonSettings.line(l.kind()).get())
                .toList();
    }

    /** The instruction that follows a cast sound once it has been heard ("stay still"), and when; null when none waits. */
    private static @org.jspecify.annotations.Nullable String followUp;

    private static long followUpAt;

    /** One tick: reads the level, advances the helper and plays the sounds of the lines that appeared. */
    static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (!DungeonSettings.T5_HUD.get() || mc.level == null) return;
        if (!inTierFive()) {
            if (!HELPER.lines().isEmpty() || followUp != null) reset();
            return;
        }
        long now = System.currentTimeMillis();
        for (T5Helper.Kind k : HELPER.update(T5Scan.scan(mc), now)) {
            boolean sound =
                    DungeonSettings.line(k).get() && DungeonSettings.sound(k).get();
            LOGGER.info("[dungeon] {} warning shown{}", k, sound ? ", sound on" : "");
            if (sound) beep(mc, k, now);
        }
        if (followUp != null && now >= followUpAt) {
            String f = followUp;
            followUp = null;
            if (HELPER.lines().stream()
                    .anyMatch(l -> l.kind() == T5Helper.Kind.RAMPAGE || l.kind() == T5Helper.Kind.CYCLONE)) play(mc, f);
        }
    }

    /**
     * A warning's sounds: glacials and crystals their own; Rampage and Cyclone their name when cast ({@link #STAY_STILL_VOICE}: then "stay still" once
     * the name has been heard); Cyclone's run-away moment "run away" at once (a waiting "stay still" is dropped).
     */
    private static void beep(Minecraft mc, T5Helper.Kind k, long now) {
        String first = soundOf(k, HELPER.cyclonePhase());
        String then = followUpOf(k, HELPER.cyclonePhase());
        if (k == T5Helper.Kind.CYCLONE) followUp = null;
        long heard = play(mc, first);
        if (then != null) {
            followUp = then;
            followUpAt = now + Math.max(0, heard);
        }
    }

    /** Plays {@code sounds/dungeon/<name>.ogg}; the orb pickup when it cannot be played. Returns how long it is heard (ms). */
    private static long play(Minecraft mc, String name) {
        String file = "assets/drtcompanion/sounds/dungeon/" + name + ".ogg";
        long ms = ProcSounds.playBundledMillis(file);
        if (ms >= 0) return ms;
        LOGGER.info("[dungeon] {} could not be played, the orb sound plays instead", file);
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.EXPERIENCE_ORB_PICKUP, 1.0F, 1.0F));
        return 0;
    }

    /** The sound a warning starts with: Rampage and Cyclone their name when cast, Cyclone's run-away moment "run away". */
    static String soundOf(T5Helper.Kind k, T5Helper.Phase cyclone) {
        return switch (k) {
            case GLACIALS -> "glacials";
            case CRYSTALS -> "crystals";
            case RAMPAGE -> "rampage";
            case CYCLONE -> cyclone == T5Helper.Phase.RUN_AWAY ? "run_away" : "cyclone";
        };
    }

    /**
     * Whether "stay still" follows the Rampage and Cyclone name sounds. Off: the voice started too late to help. Not a setting; the
     * code path and {@code stay_still.ogg} stay for a later switch.
     */
    private static final boolean STAY_STILL_VOICE = false;

    /** The instruction played after the start sound has been heard, or null. */
    static @org.jspecify.annotations.Nullable String followUpOf(T5Helper.Kind k, T5Helper.Phase cyclone) {
        return followUpOf(k, cyclone, STAY_STILL_VOICE);
    }

    static @org.jspecify.annotations.Nullable String followUpOf(
            T5Helper.Kind k, T5Helper.Phase cyclone, boolean voice) {
        if (!voice) return null;
        return switch (k) {
            case RAMPAGE -> "stay_still";
            case CYCLONE -> cyclone == T5Helper.Phase.RUN_AWAY ? null : "stay_still";
            default -> null;
        };
    }

    private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger("DRT Companion dungeon");

    static void chat(String clean) {
        if (DungeonSettings.T5_HUD.get() && inTierFive()) HELPER.onChat(clean, System.currentTimeMillis());
    }

    /** The warnings run only inside a tier 5 dungeon (an end crystal in the safe zone is no warning). */
    private static boolean inTierFive() {
        return DungeonTracker.activeTier() == 5;
    }

    static void reset() {
        HELPER.reset();
        followUp = null;
    }

    private static UiNode model(UiLayout layout) {
        if (Minecraft.getInstance().player == null) return null;
        List<T5Helper.Line> lines = layout.editing() ? SAMPLE : shown(HELPER);
        if (lines.isEmpty()) return null;
        int w = MIN_W;
        for (T5Helper.Line l : lines)
            w = Math.max(w, 2 * PAD + Minecraft.getInstance().font.width(l.text()));
        int width = w, h = lines.size() * ROW_H + 2 * PAD - 2;
        return new UiNode.Canvas("dungeon-t5", width, h, (p, cw, ch, pt) -> draw(p, lines, width, h));
    }

    private static void draw(Painter p, List<T5Helper.Line> lines, int w, int h) {
        p.fill(0, 0, w, h, CoreTokens.SCRIM_75);
        int y = PAD;
        for (T5Helper.Line l : lines) {
            ColourToken c = l.kind() == T5Helper.Kind.GLACIALS || l.kind() == T5Helper.Kind.CRYSTALS
                    ? CoreTokens.AMBER
                    : CoreTokens.RED_SOFT;
            p.text(Component.literal(l.text()), PAD, y, c, true);
            y += ROW_H;
        }
    }
}
