package com.drtheory.companion.feature.map.obs.live.api;

import com.drtheory.companion.feature.map.obs.live.LivePos;
import com.drtheory.companion.feature.map.obs.live.PlayerKind;

/**
 * A player entity the client tracks right now ({@code yaw} in degrees as Minecraft keeps it; 0 faces +Z): a real player or,
 * when {@code npc}, one of DR's NPCs ({@link PlayerKind}); {@code name} is the player's name or the NPC's nameplate name.
 * {@code pos} is the interpolated position source and {@code skin} the entity's skin as an opaque client object (the
 * overlay draws its face); both are null in tests; {@code role} is an NPC's nameplate role ("Vendor"), else "". Pure.
 */
public record LivePlayer(
        String uuid,
        String name,
        double x,
        double y,
        double z,
        float yaw,
        LivePos pos,
        boolean npc,
        Object skin,
        String role) {

    public LivePlayer(String uuid, String name, double x, double y, double z, float yaw) {
        this(uuid, name, x, y, z, yaw, null, false, null, "");
    }

    public double xAt(float pt) {
        return pos == null ? x : pos.x(pt);
    }

    public double yAt(float pt) {
        return pos == null ? y : pos.y(pt);
    }

    public double zAt(float pt) {
        return pos == null ? z : pos.z(pt);
    }
}
