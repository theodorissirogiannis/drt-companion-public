package com.drtheory.companion.feature.hud.nameplates.api;

import com.drtheory.companion.api.v0.ServiceRef;
import com.drtheory.companion.api.v0.ui.UiContribution;
import com.drtheory.companion.feature.hud.nameplates.NameplateBars;
import com.drtheory.companion.feature.hud.nameplates.NameplateText;
import com.drtheory.companion.feature.hud.nameplates.PartyNames;
import com.drtheory.companion.feature.hud.nameplates.PartyPlace;
import com.drtheory.companion.feature.hud.nameplates.PlateIcons;
import com.drtheory.companion.platform.hudtext.parse.DrPanels;
import com.drtheory.companion.platform.map.PlaceNames;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;

/** The nameplate cards, plate icons, party names and party markers as the rest of the HUD module sees them. */
public final class Nameplates {

    /** The line the panel preview shows for a member's place. */
    public static final String PREVIEW_PLACE_LINE = PartyPlace.PREVIEW_LINE;

    private Nameplates() {}

    /** The cards over the entities: a fixed full-frame canvas, its entities projected by the host. */
    public static UiContribution contribution() {
        return NameplateBars.contribution();
    }

    /** Lays out a plate's text for the nameplate hook; {@code vehicle} is the entity the plate rides on. */
    public static Component laidOut(Component text, Entity vehicle) {
        return NameplateText.laidOut(text, vehicle);
    }

    /** Sets the targeted entity (or none) whose plate shows the target icons. */
    public static void target(@Nullable Entity now) {
        PlateIcons.target(now);
    }

    /** Forgets the target and the icon state. */
    public static void resetIcons() {
        PlateIcons.reset();
    }

    /** Allies near {@code me} within {@code radius}: {how many, how many of them below 50 % HP}. */
    public static int[] alliesNear(Player me, double radius) {
        return PartyNames.alliesNear(me, radius);
    }

    /** Enemies near {@code me} within {@code radius}. */
    public static int enemiesNear(Player me, double radius) {
        return PartyNames.enemiesNear(me, radius);
    }

    /** Hands the party-place lines the place-name service. */
    public static void bindPlaces(ServiceRef<PlaceNames> places) {
        PartyPlace.bind(places);
    }

    /** Forgets the party members' places. */
    public static void resetPlaces() {
        PartyPlace.reset();
    }

    /** Degrees clockwise from straight ahead to the member, or NaN when there is no direction to show. */
    public static double placeAngle(Minecraft mc, DrPanels.Member m) {
        return PartyPlace.angle(mc, m);
    }

    /** The place line for a party member, or null. */
    public static @Nullable String placeLine(Minecraft mc, DrPanels.Member m, long now) {
        return PartyPlace.line(mc, m, now);
    }
}
