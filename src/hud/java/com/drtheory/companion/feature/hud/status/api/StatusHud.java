package com.drtheory.companion.feature.hud.status.api;

import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.api.v0.ui.UiContribution;
import com.drtheory.companion.api.v0.ui.UiNode;
import com.drtheory.companion.feature.hud.status.AbilityTimers;
import com.drtheory.companion.feature.hud.status.BuffBar;
import com.drtheory.companion.feature.hud.status.ReadyIcons;
import com.drtheory.companion.feature.hud.status.StatusRows;
import com.drtheory.companion.feature.hud.status.WeaponHud;
import com.drtheory.companion.feature.hud.status.skills.PassiveWatch;
import com.drtheory.companion.platform.hudtext.DrHudText;
import com.drtheory.companion.platform.input.ActionBarLine;

/** The status rows (passives, buffs, ailments, effects), ability bars and ready icons as the rest of the HUD module sees them. */
public final class StatusHud {

    private StatusHud() {}

    /** Draws one effect icon at {@code x}, {@code y} and returns its width. */
    public static int drawEffect(Painter g, DrHudText.Effect e, int x, int y) {
        return StatusRows.drawEffect(g, e, x, y);
    }

    /** The player frame's model (the unit frame with the status rows under it). */
    public static UiNode playerModel() {
        return StatusRows.playerModel();
    }

    /** The buffs element's model. */
    public static UiNode buffsModel() {
        return StatusRows.buffsModel();
    }

    /** The profession bar's model. */
    public static UiNode professionModel() {
        return StatusRows.professionModel();
    }

    /** How far the status rows grow the unit frame, as last measured. */
    public static int measuredGrowth() {
        return StatusRows.measuredGrowth();
    }

    /** Whether a PvP fight is on, by the ability timers. */
    public static boolean pvpActive(long now) {
        return AbilityTimers.pvpActive(now);
    }

    /** The ability bars' contribution. */
    public static UiContribution abilityBars() {
        return AbilityTimers.contribution();
    }

    /** The ready icons' contribution. */
    public static UiContribution readyIcons() {
        return ReadyIcons.contribution();
    }

    /** The weapon HUD's contribution. */
    public static UiContribution weapon() {
        return WeaponHud.contribution();
    }

    /** Forgets the ability timers. */
    public static void resetAbilityTimers() {
        AbilityTimers.reset();
    }

    /** An action-bar line, for the ability timers. */
    public static boolean onActionBar(ActionBarLine line) {
        return AbilityTimers.onActionBar(line);
    }

    /** A raw action-bar string, for the ability timers. */
    public static String onActionBar(String raw) {
        return AbilityTimers.onActionBar(raw);
    }

    /** A chat line of an ability use. */
    public static void onChat(String clean, String me) {
        AbilityTimers.onChat(clean, me);
    }

    /** A buff the player started. */
    public static void startBuff(String kind, String name, int seconds) {
        BuffBar.start(kind, name, seconds);
    }

    /** Forgets the passives. */
    public static void resetPassives() {
        PassiveWatch.reset();
    }

    /** The player died. */
    public static void killPassives() {
        PassiveWatch.kill();
    }

    /** A combat chat line, for the passives. */
    public static void combatLine(String clean) {
        PassiveWatch.combatLine(clean);
    }
}
