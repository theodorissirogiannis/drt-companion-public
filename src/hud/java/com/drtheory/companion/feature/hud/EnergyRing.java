package com.drtheory.companion.feature.hud;

import static com.drtheory.companion.feature.hud.EnergyHud.*;
import static com.drtheory.companion.feature.hud.HudDraw.*;
import static com.drtheory.companion.feature.hud.UnitFrame.*;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.api.v0.ui.UiNode;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.platform.hudtext.DrBarsState;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;

/** The energy / mana crescents around the crosshair. Since the 2026-11 update DR draws ENERGY / MANA as a ring in its glyph HUD (DrBarsState.energy() / mana, frame 0-40; not drawn while full). Before that (and as a fallback) ENERGY was the vanilla XP-bar progress (0-100 % of the level) and MANA the XP level number. Left crescent "(" = energy (green), right crescent ")" = mana (blue); both fill bottom-up over a dark red background and fade out once both are full. */
public final class EnergyRing {

    public static final int R = 20, GAP = 12, THICK = 3;

    private static float alpha = 0F;

    private static long last = 0;

    /** Mana has no max on the client: the highest level seen (at least 100). */
    private static int maxMana = 100;

    /** Energy as a fraction: DR's ring (full while it is not drawn), else the vanilla XP-bar progress. The crescents and the low-energy tint read it. */
    static float energy(Player p) {
        if (DrBarsState.drHud()) return DrBarsState.energy() >= 0 ? DrBarsState.energy() / 40F : 1F;
        return Math.max(0, Math.min(1, p.experienceProgress));
    }

    /** Not Move HUD elements of their own: the ring and the vignette have no layout key. */
    static final Id RING = Id.of("hud", "energy_ring");

    /** The ring's canvas: the crescents reach {@code GAP + R / 2 + THICK} left and right of the crosshair and {@code R} up and down. */
    static final int RING_W = 2 * (GAP + R / 2 + THICK + 1), RING_H = 2 * R + 2;

    static UiNode ringModel() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.player.isSpectator()) return null;
        Player p = mc.player;
        return new UiNode.Canvas("energy_ring", RING_W, RING_H, (g, w, h, pt) -> drawRing(g, p, w / 2, h / 2));
    }

    /** The two crescents round {@code (cx, cy)}, once the fade says they show. */
    static void drawRing(Painter g, Player p, int cx, int cy) {
        float energy = energy(p), mana;
        if (DrBarsState.drHud()) {
            mana = DrBarsState.mana() >= 0 ? DrBarsState.mana() / 40F : 1F;
        } else {
            maxMana = Math.max(maxMana, p.experienceLevel);
            mana = Math.max(0, Math.min(1, p.experienceLevel / (float) maxMana));
        }
        long now = System.currentTimeMillis();
        float step = last == 0 ? 0 : Math.min(0.1F, (now - last) / 1000F);
        last = now;
        boolean full = energy >= 0.99F && mana >= 1F;
        // Full → fade out over ~0.6 s; draining → fade in over ~0.15 s.
        alpha = full ? Math.max(0F, alpha - step / 0.6F) : Math.min(1F, alpha + step / 0.15F);
        if (alpha <= 0.01F) return;
        int a = (int) (alpha * 255), ea = (int) (alpha * 0xA0);
        ColourToken green = HudTokens.RING_ENERGY.withAlphaByte(a),
                blue = HudTokens.RING_MANA.withAlphaByte(a),
                empty = HudTokens.RING_EMPTY.withAlphaByte(ea);
        for (int dy = -R; dy <= R; dy++) {
            // Filled from the bottom: row fraction 0 at the bottom, 1 at the top.
            float frac = (R - dy) / (float) (2 * R);
            int bulge = (int) Math.round(Math.sqrt(R * R - dy * dy) * 0.5);
            int lx = cx - GAP - bulge, rx = cx + GAP + bulge;
            g.fill(lx - THICK, cy + dy, THICK, 1, frac <= energy ? green : empty);
            g.fill(rx, cy + dy, THICK, 1, frac <= mana ? blue : empty);
        }
    }

    /** On disconnect: the mana maximum is forgotten. */
    static void reset() {
        maxMana = 100;
    }

    private EnergyRing() {}
}
