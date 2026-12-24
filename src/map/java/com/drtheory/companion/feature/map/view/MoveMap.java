package com.drtheory.companion.feature.map.view;

import com.drtheory.companion.api.v0.HudPhase;
import com.drtheory.companion.api.v0.ui.UiAnchor;
import com.drtheory.companion.api.v0.ui.UiContribution;
import com.drtheory.companion.api.v0.ui.UiNode;
import com.drtheory.companion.api.v0.ui.UiSurface;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.feature.map.MapSettings;
import com.drtheory.companion.feature.map.model.MapFrame;
import com.drtheory.companion.feature.map.model.MoveFade;
import com.drtheory.companion.platform.MoveKeys;
import java.util.function.LongSupplier;
import net.minecraft.client.Minecraft;
import org.jspecify.annotations.Nullable;

/**
 * The full map while the player moves ("Move with the map open"). The map screen closes when the player starts to move, so the
 * game has its normal controls, crosshair, camera and attacks; the {@link #contribution() HUD canvas} draws the small map (bottom
 * right, 25 % opacity) from the parked map, and {@link #tick} reopens the map screen, with its view and state, once the player has
 * stood still for 2 s. Only a map that closed this way reopens: another screen opening in the meantime (Esc, chat, inventory)
 * forgets it.
 */
public final class MoveMap {

    /** The HUD canvas's contribution id. */
    public static final Id ID = Id.of("map", "movemap");

    /** Where the HUD canvas draws among the overlays (after the other foreground elements). */
    static final int ORDER = 160;

    /** The host keeps 4 px from the screen edge; the small map sits {@value MapFrame#COMPACT_MARGIN} px from it. */
    private static final int HOST_GAP = MapFrame.COMPACT_MARGIN - 4;

    private static final MoveFade FADE = new MoveFade();
    private static @Nullable GuiMap parked;
    private static LongSupplier clock = System::currentTimeMillis;
    private static Runnable reopen = GuiMap::open;

    /** Called by the map screen when the player moves: closes it and keeps it for the HUD and the reopening. */
    static void park(Minecraft mc, GuiMap map) {
        park(map, () -> mc.gui.setScreen(null));
    }

    static void park(GuiMap map, Runnable closeScreen) {
        map.closed();
        parked = map;
        FADE.start(clock.getAsLong());
        closeScreen.run();
    }

    /** The client tick: ticks the map screen, then reopens the parked map after the player stood still, or forgets it when another screen is up. */
    public static void tick(Minecraft mc) {
        GuiMap running = GuiMap.running();
        if (running != null) running.tick(mc);
        if (parked == null) return;
        boolean here = mc.player != null && mc.gui.screen() == null;
        step(here, MapSettings.MAP_MOVE.get(), here && MoveKeys.moving(mc));
    }

    /** One step of {@link #tick}: {@code here} = in a world with no screen up; {@code moving} = a movement key is held. */
    static void step(boolean here, boolean setting, boolean moving) {
        if (parked == null) return;
        if (!here || !setting) {
            reset();
            return;
        }
        long now = clock.getAsLong();
        FADE.sample(moving, now);
        if (FADE.reopenDue(now)) {
            reset();
            reopen.run();
        }
    }

    /**
     * The small map as a fixed overlay canvas in the bottom right corner, 8 px from the edges: {@value MapFrame#COMPACT_PERCENT} % of the
     * map screen's map area; no model while no map is parked.
     */
    public static UiContribution contribution() {
        return UiContribution.of(
                        ID,
                        UiSurface.OVERLAY,
                        new UiAnchor(UiAnchor.Edge.BOTTOM_RIGHT, -HOST_GAP, -HOST_GAP),
                        ORDER,
                        MoveMap::model)
                .inPhase(HudPhase.FOREGROUND)
                .asFixed();
    }

    private static @Nullable UiNode model() {
        GuiMap map = parked;
        if (map == null) return null;
        MapFrame f = MapFrame.compactOf(map.frame());
        if (f.vw() <= 0 || f.vh() <= 0) return null;
        return new UiNode.Canvas("movemap", f.vw(), f.vh(), (g, w, h, pt) -> map.drawHud(g, w, h, pt));
    }

    /** Whether a map is parked (the small map shows). */
    static boolean parked() {
        return parked != null;
    }

    public static void reset() {
        parked = null;
        FADE.reset();
    }

    /** Test seam: the clock and the reopening. */
    static void use(LongSupplier time, Runnable reopening) {
        clock = time;
        reopen = reopening;
    }

    /** Test seam: the real clock and reopening again. */
    static void useDefaults() {
        clock = System::currentTimeMillis;
        reopen = GuiMap::open;
    }

    private MoveMap() {}
}
