package com.drtheory.companion.feature.hud;

import static com.drtheory.companion.feature.hud.EnergyRing.*;
import static com.drtheory.companion.feature.hud.HudDraw.*;
import static com.drtheory.companion.feature.hud.UnitFrame.*;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.api.v0.HudPhase;
import com.drtheory.companion.api.v0.ui.DataPalettes;
import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.api.v0.ui.UiAnchor;
import com.drtheory.companion.api.v0.ui.UiContribution;
import com.drtheory.companion.api.v0.ui.UiNode;
import com.drtheory.companion.api.v0.ui.UiSurface;
import com.drtheory.companion.api.v0.ui.VanillaPart;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.feature.hud.status.api.StatusHud;
import com.drtheory.companion.hud.ProfessionXp;
import com.drtheory.companion.platform.hudtext.DrBarsState;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;

/** The energy elements as contributions, in the order they draw, and the low-HP vignette and low-food bar. The crescents are {@link EnergyRing}, the HP / XP frame {@link UnitFrame}, the rows under it {@link StatusRows}. */
public final class EnergyHud {

    /** The elements' layout keys and contribution ids. */
    static final Id PLAYER_ID = Id.of("hud", "player");

    static final Id BUFFS_ID = Id.of("hud", "buffs");

    static final Id PROFESSION_ID = Id.of("hud", "profession");

    static final Id FOOD_ID = Id.of("hud", "food");

    static final Id TINT = Id.of("hud", "screen_tint");

    /** The low-food bar's canvas, and the room it takes ({@code 1 px} frame round the 90 + 14 px bar). */
    static final int FOOD_W = 90 + 14 + 1, FOOD_H = 5 + 3;

    /** The energy elements as contributions, in the order they draw. */
    static List<UiContribution> contributions() {
        // The default anchor, for a host that does not ask the sources below.
        UiAnchor frame = UnitFrame.frameAnchor(0);
        UiAnchor food = UiAnchor.to(
                VanillaPart.CROSSHAIR, UiAnchor.Edge.CENTER, UiAnchor.Edge.TOP_LEFT, -(90 / 2 + 7), R + 8 - 2);
        UiAnchor ring = UiAnchor.to(VanillaPart.CROSSHAIR, UiAnchor.Edge.CENTER, UiAnchor.Edge.CENTER, 0, 0);
        return List.of(
                // The one full-frame contribution: the vignette covers the whole screen and takes no input; with the
                // ring
                // it is fixed, not a Move HUD element.
                UiContribution.of(TINT, UiSurface.OVERLAY, UiAnchor.fill(), 53, EnergyHud::tintModel)
                        .asFixed()
                        .inPhase(HudPhase.PANELS),
                UiContribution.of(PLAYER_ID, UiSurface.OVERLAY, frame, 54, StatusHud::playerModel)
                        .withAnchor(() -> UnitFrame.frameAnchor(UnitFrame.measuredGrowth()))
                        .inPhase(HudPhase.PANELS),
                UiContribution.of(BUFFS_ID, UiSurface.OVERLAY, frame, 55, StatusHud::buffsModel)
                        .withAnchor(() -> UnitFrame.frameAnchor(StatusHud.measuredGrowth()))
                        .inPhase(HudPhase.PANELS),
                UiContribution.of(FOOD_ID, UiSurface.OVERLAY, food, 56, EnergyHud::foodModel)
                        .inPhase(HudPhase.PANELS),
                UiContribution.of(RING, UiSurface.OVERLAY, ring, 57, EnergyRing::ringModel)
                        .visibleWhen(HudSettings.ENERGY_HUD)
                        .asFixed()
                        .inPhase(HudPhase.PANELS),
                UiContribution.of(PROFESSION_ID, UiSurface.OVERLAY, frame, 58, StatusHud::professionModel)
                        .withAnchor(() -> UnitFrame.frameAnchor(UnitFrame.measuredGrowth()))
                        .inPhase(HudPhase.PANELS));
    }

    public static boolean shown(Minecraft mc) {
        return mc.player != null && !mc.player.isSpectator();
    }

    static UiNode foodModel() {
        Minecraft mc = Minecraft.getInstance();
        if (!shown(mc) || !centreFoodShown(mc.player)) return null;
        Player p = mc.player;
        return new UiNode.Canvas("food", FOOD_W, FOOD_H, (g, w, h, pt) -> hungerBar(g, p, 0, 2, 90 + 14));
    }

    static UiNode tintModel() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.player.isSpectator()) return null;
        Player p = mc.player;
        // A full-frame canvas: the one thing here that is the whole screen.
        return new UiNode.Canvas(
                "screen_tint", UiNode.Canvas.FRAME, UiNode.Canvas.FRAME, (g, w, h, pt) -> screenTint(g, p, w, h));
    }

    // ------------------------------------------------------------------ low HP

    /**
     * Low HP or energy: a soft vignette around the screen edges (energy: the bottom edge only), see {@link ScreenTint}. HP comes from DR's Lv / HP boss
     * bar (x / X HP), vanilla health as a fallback; energy from the same source as the crescents.
     */
    static void screenTint(Painter g, Player p, int w, int h) {
        if (p.isDeadOrDying()) return;
        float hp = hpShare(p);
        ScreenTint.Tint t = ScreenTint.pick(
                HudSettings.LOW_HP_TINT.get(),
                hp,
                HudSettings.LOW_ENERGY_TINT.get(),
                energy(p),
                System.currentTimeMillis());
        if (t == null) return;
        int rgb = t.rgb(), maxA = t.maxAlpha();
        int bands = 16, step = Math.max(2, Math.min(w, h) / 48);
        for (int i = 0; i < bands; i++) {
            float f = 1F - i / (float) bands;
            int a = (int) (maxA * f * f);
            if (a <= 0) continue;
            ColourToken c = DataPalettes.tint(rgb, a);
            int o = i * step;
            g.fill(o, h - o - step, w - 2 * o, step, c); // bottom
            if (t.bottomOnly()) continue;
            g.fill(o, o, w - 2 * o, step, c); // top
            g.fill(o, o + step, step, h - 2 * o - 2 * step, c); // left
            g.fill(w - o - step, o + step, step, h - 2 * o - 2 * step, c); // right
        }
    }

    // ------------------------------------------------------------------ low food / fish buff

    /**
     * Height the low-food bar takes under the crosshair for real (0 when food is above 10 or the feature is off). Things placed under it (the
     * cooldown bars, the Ready icons, the hunger row of the frame) use this, never the editor's sample bar, so they sit in the editor where they sit in the game.
     */
    public static int centreFoodHeight(Player p) {
        boolean low = lowFood(p.getFoodData().getFoodLevel(), DrBarsState.drHud(), DrBarsState.energy());
        return HudSettings.HIDE_VANILLA_STATUS.get() && HudSettings.FOOD_WARNING.get() && low ? HUNGER_H + 8 : 0;
    }

    /**
     * Whether the food level calls for the low-food bar under the crosshair: 10 food or below, but not while energy is empty (DR empties
     * the food bar then, so its 0 says nothing about hunger). {@code ring} is DR's energy ring frame (0..40, -1 while not drawn).
     */
    static boolean lowFood(int food, boolean drHud, int ring) {
        return food <= 10 && !(drHud && ring == 0);
    }

    /** Whether the low-food bar is drawn: for real, or as a sample in the Move HUD editor. */
    static boolean centreFoodShown(Player p) {
        return centreFoodHeight(p) > 0
                || (HudView.editing() && HudSettings.HIDE_VANILLA_STATUS.get() && HudSettings.FOOD_WARNING.get());
    }

    /** On disconnect: the mana maximum and the profession progress seen so far are forgotten. */
    public static void reset() {
        EnergyRing.reset();
        ProfessionXp.reset();
    }

    private EnergyHud() {}
}
