package com.drtheory.companion.feature.capture.conquest.api;

import com.drtheory.companion.feature.capture.conquest.ConquestRuns;
import com.drtheory.companion.feature.capture.conquest.WorldEvents;
import com.drtheory.companion.platform.input.ChatLine;
import com.drtheory.companion.platform.item.ItemRecord;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

/** The world-event and conquest tracking as the rest of capture sees it: chat, particles, altar clicks, item hooks, the gateway window. */
public final class ConquestEvents {

    /** When the open rift / gateway of {@code kind} ends: {end ms, 1 if from a broadcast}, or null. */
    public static long[] expiry(String kind) {
        return WorldEvents.expiry(kind);
    }

    /** A chat line: true when consumed. */
    public static boolean onLine(ChatLine line) {
        return WorldEvents.onLine(line);
    }

    public static void onParticle(String type, double x, double y, double z, int count) {
        WorldEvents.onParticle(type, x, y, z, count);
    }

    public static void altarClick(BlockPos pos) {
        WorldEvents.altarClick(pos);
    }

    /** The "Group: ..." line after a titan kill: whether that titan was ours. */
    public static void titanGroup(boolean mine) {
        WorldEvents.titanGroup(mine);
    }

    /** A rift boss died. */
    public static void riftBossKilled(String mob) {
        WorldEvents.riftBossKilled(mob);
    }

    /** An item left the inventory with no menu open. */
    public static void itemLeft(Minecraft mc, ItemRecord r, int count) {
        WorldEvents.itemLeft(mc, r, count);
    }

    /** True for 15 s after a joined gateway ended. */
    public static boolean gatewayRewardWindow() {
        return WorldEvents.gatewayRewardWindow();
    }

    /** Called by the run tracker every tick: feeds the conquest run state. */
    public static void tick(ConquestRunState state) {
        ConquestRuns.tick(state);
    }

    /** The player's own guild tag, for the board's "mine". */
    public static String myGuild() {
        return ConquestRuns.myGuild();
    }

    /** Forgets the altar ritual (world reset). */
    public static void resetAltar() {
        WorldEvents.resetAltar();
    }

    /** Forgets events that expired long ago. */
    public static void tick() {
        WorldEvents.tick();
    }

    private ConquestEvents() {}
}
