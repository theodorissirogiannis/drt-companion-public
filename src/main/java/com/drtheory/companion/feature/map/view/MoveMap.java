package com.drtheory.companion.feature.map.view;

import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.feature.map.model.MoveFade;
import com.drtheory.companion.platform.MoveKeys;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * The full map while the player moves ("Move with the map open"). The map screen closes when the player starts to move, so the
 * game has its normal controls, crosshair, camera and attacks; {@link #render} draws the small map on the HUD (bottom right, 25 %
 * opacity) from the parked screen, and {@link #tick} reopens that same screen, with its view and state, once the player has stood
 * still for 2 s. Only a map that closed this way reopens: another screen opening in the meantime (Esc, chat, inventory) forgets it.
 */
public final class MoveMap {

    private static final MoveFade FADE = new MoveFade();
    private static GuiMap parked;

    /** Called by the map screen when the player moves: closes it and keeps it for the HUD and the reopening. */
    static void park(Minecraft mc, GuiMap map) {
        parked = map;
        FADE.start(System.currentTimeMillis());
        mc.gui.setScreen(null);
    }

    /** The client tick: reopens the parked map after the player stood still, or forgets it when another screen is up. */
    public static void tick(Minecraft mc) {
        if (parked == null) return;
        if (mc.player == null || mc.gui.screen() != null || !Settings.MAP_MOVE.get()) {
            reset();
            return;
        }
        long now = System.currentTimeMillis();
        FADE.sample(MoveKeys.moving(mc), now);
        if (FADE.reopenDue(now)) {
            GuiMap map = parked;
            reset();
            mc.gui.setScreen(map);
        }
    }

    /** The HUD element: the parked map as a small map, nothing while no map is parked. */
    public static void render(GuiGraphicsExtractor g, DeltaTracker delta) {
        if (parked == null) return;
        parked.drawHud(g, delta.getGameTimeDeltaPartialTick(false));
    }

    public static void reset() {
        parked = null;
        FADE.reset();
    }

    private MoveMap() {}
}
