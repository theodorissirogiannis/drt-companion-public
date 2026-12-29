package com.drtheory.companion.feature.hud;

import static com.drtheory.companion.platform.hudtext.parse.BarRules.ELITE;
import static com.drtheory.companion.platform.hudtext.parse.BarRules.PANEL;
import static com.drtheory.companion.platform.hudtext.parse.BarRules.PASS;
import static com.drtheory.companion.platform.hudtext.parse.BarRules.QUEST;
import static com.drtheory.companion.platform.hudtext.parse.BarRules.STATUS;

import com.drtheory.companion.core.text.Strip;
import com.drtheory.companion.feature.hud.objectives.api.ObjectiveToggles;
import com.drtheory.companion.platform.hudtext.DrBarsReader;
import com.drtheory.companion.platform.hudtext.DrBarsState;
import com.drtheory.companion.platform.hudtext.parse.BarRules;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.gui.components.LerpingBossEvent;

/**
 * What DRT draws of DR's boss bars, and which of them vanilla must then leave alone (BossHealthOverlayMixin keeps vanilla
 * from drawing the bars this takes over). Reading the bars is the core's ({@link DrBarsReader}, {@link DrBarsState}): it
 * runs with this module off too; this class only decides, per bar, whether the DRT HUD draws it:
 *  - region tab, HP bar, enemy cards, quests, named elites, party and objectives panels: per the switches (see
 *    {@link ObjectiveToggles} and {@link HudSettings});
 *  - the status row only while DRT draws its own hunger bar and crescents;
 *  - rift, Infernal Gateway, conquest, anything DRT does not understand: left to vanilla.
 */
public final class BossBars {

    /**
     * Whether DRT draws this bar itself (BossHealthOverlayMixin then keeps vanilla from drawing it). DR glyph bars DRT
     * doesn't understand, and the status row while DRT's own hunger bar / crescents are off, stay DR's.
     */
    public static boolean handles(UUID id, LerpingBossEvent e) {
        if (!restyled()) return false;
        DrBarsReader.Bar b = DrBarsReader.bar(id, e);
        if (!b.p.glyphs) return takesPlain(Strip.strip(e.getName().getString()).trim());
        switch (b.kind) {
            case PASS:
                return false;
            case STATUS:
                return statusHidden();
            case PANEL:
                return (!b.panel.party || HudSettings.PARTY_HUD.get())
                        && (!b.panel.objectives || HudSettings.OBJECTIVES_HUD.get())
                        && (b.panel.party || b.panel.objectives);
            default:
                return ObjectiveToggles.drtDraws(b.kind, b.right, ObjectiveToggles.Switches.current());
        }
    }

    /**
     * Whether DRT draws a plain-text bar itself: the player bar ("Lv 28 Rogue - HP …"), quests and named elites. Anything else
     * (rift, gateway, conquest …) stays vanilla's. A text that mentions a conquest is never taken.
     */
    static boolean takesPlain(String clean) {
        if (clean.isEmpty()) return true; // nameless bars were always hidden
        if (BarRules.mentionsConquest(List.of(clean))) return false;
        if (DrBarsReader.PLAYER.matcher(clean).matches()) return true;
        int k = BarRules.nameKind(clean);
        return (k == QUEST || k == ELITE) && ObjectiveToggles.drtDraws(k, "", ObjectiveToggles.Switches.current());
    }

    /** DR's status row (food, effects, ring) is hidden while DRT draws hunger, crescents and the effects strip. */
    public static boolean statusHidden() {
        return restyled() && HudSettings.ENERGY_HUD.get() && HudSettings.HIDE_VANILLA_STATUS.get();
    }

    public static boolean restyled() {
        return HudSettings.RESTYLE_BOSS_BARS.get();
    }

    /** The slot timers and the status-effect log follow what the core read this tick (the HUD module's own state). */
    public static void tick() {
        DrSlots.update(DrBarsState.slots(), DrBarsState.keys(), DrBarsState.drHud());
        EffectLog.seen("self", null, DrBarsState.effects());
    }

    /** On disconnect: the slot timers are forgotten (the core forgets the read model). */
    public static void reset() {
        DrSlots.reset();
    }

    private BossBars() {}
}
