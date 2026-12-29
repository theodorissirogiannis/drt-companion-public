package com.drtheory.companion.feature.hud.nameplates;

import com.drtheory.companion.feature.hud.MobHealthHud;
import com.drtheory.companion.platform.hudtext.DrHudText;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

/**
 * DR's nameplates (text displays riding a mob or player) carry a cell health bar under "Name [Lv N]" in combat.
 * While DRT's enemy-health option is on, such a nameplate is laid out empty: NameplateBars draws the name and a
 * DRT-style health bar at the entity's head on the HUD instead. The entity's own text is untouched, so DRT still reads
 * the HP from it. Out of combat (no health line) DR's nameplate shows as usual, except that a party member's name is purple and a
 * guild member's cyan when they are lawful ({@link PartyNames}), and that in PvP combat a member's plate is laid out empty too: only their
 * name stays, drawn by NameplateBars.
 */
public final class NameplateText {

    private NameplateText() {}

    /** How the plate of a player is treated: the party / guild lookup and the two switches (H2, H3). */
    record Names(Function<PartyNames.Identity, PartyNames.Kind> kind, boolean colours, boolean light) {
        static final Names OFF = new Names(id -> PartyNames.Kind.NONE, false, false);
    }

    /** The text vanilla lays out for a text display riding {@code vehicle} (null when it rides nothing). */
    public static Component laidOut(Component text, Entity vehicle) {
        Minecraft mc = Minecraft.getInstance();
        boolean other = vehicle instanceof Player && vehicle != mc.player;
        Names names = other && MobHealthHud.enabled()
                ? new Names(PartyNames::kindOf, PartyNames.coloursOn(), PartyNames.lightInPvp())
                : Names.OFF;
        Component out = laidOut(text, NameplateBars.covers(vehicle), DrHudText::plate, names);
        return withIcons(text, out, vehicle);
    }

    /** {@code out} (the laid-out {@code text}) with the class icons of {@link PlateIcons}; an emptied plate gets none (its card does). */
    private static Component withIcons(Component text, Component out, Entity vehicle) {
        try {
            if (out.getString().isEmpty()) return out;
            String flat = text.getString();
            return PlateIcons.splice(out, PlateIcons.icons(vehicle, DrHudText.plate(text), flat), PlateIcons.first());
        } catch (RuntimeException e) { // runs inside world rendering: never a crash
            return out;
        }
    }

    static Component laidOut(Component text, boolean covered, Function<Component, DrHudText.Plate> plate) {
        return laidOut(text, covered, plate, Names.OFF);
    }

    static Component laidOut(Component text, boolean covered, Function<Component, DrHudText.Plate> plate, Names names) {
        try {
            if (names.colours() || names.light()) {
                PartyNames.Identity id = PartyNames.identity(text);
                PartyNames.Kind kind =
                        id == null ? PartyNames.Kind.NONE : names.kind().apply(id);
                if (kind != PartyNames.Kind.NONE) {
                    // PvP: no plate at all for a member, NameplateBars draws the name.
                    if (names.light()) return Component.empty();
                    int rgb = PartyNames.recolour(kind, id.nameRgb());
                    Component plain = coveredText(text, covered, plate);
                    return rgb < 0 || plain != text ? plain : PartyNames.restyled(text, id.start(), id.end(), rgb);
                }
            }
        } catch (RuntimeException e) { // runs inside world rendering: never a crash
            return coveredText(text, covered, plate);
        }
        return coveredText(text, covered, plate);
    }

    private static Component coveredText(Component text, boolean covered, Function<Component, DrHudText.Plate> plate) {
        if (!covered) return text;
        DrHudText.Plate pl;
        try {
            pl = plate.apply(text);
        } catch (
                RuntimeException
                        e) { // runs inside world rendering: a plate DRT can't read stays DR's own, never a crash
            return text;
        }
        if (pl == null || !pl.hasHealth()) return text;
        // DRT draws this one's name + health bar on the HUD at its head (NameplateBars): hide DR's plate meanwhile.
        return Component.empty();
    }
}
