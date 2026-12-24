package com.drtheory.companion.platform.session;

import com.drtheory.companion.core.domain.SlainLine;
import net.minecraft.client.Minecraft;

/** Who is online, read from the tab list: the check that tells a player's kill line from a mob's. */
public final class OnlinePlayers {

    private OnlinePlayers() {}

    /** Whether a player of this name is in the tab list. */
    public static boolean isOnline(String name) {
        Minecraft mc = Minecraft.getInstance();
        return mc != null && mc.getConnection() != null && mc.getConnection().getPlayerInfo(name) != null;
    }

    /**
     * Whether the killer in a kill line is a player. A line without colour codes ({@code raw} empty or unreadable) is taken as a
     * player's, a name of several words with no tag or rank ("slain by Giant Orc") is a mob.
     */
    public static boolean killerIsPlayer(String raw) {
        return SlainLine.parse(raw)
                .map(l -> l.isPlayer(OnlinePlayers::isOnline))
                .orElse(true);
    }
}
