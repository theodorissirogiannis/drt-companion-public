package com.drtheory.companion.feature.orbing;

import java.util.ArrayDeque;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.world.inventory.InventoryMenu;

/**
 * What the planner reads and drives of the orb run: the click, wait and return machinery, the marked item and the run's
 * log. One narrow view, so {@link Planner} does not reach into {@link OrbRunner}.
 */
public interface OrbingState {

    /** Rows the run log shows. */
    int LOG_ROWS = OrbRunner.LOG_ROWS;

    String stopReason();

    void beginReturn();

    void beginRun(int limit);

    void clearRunLines();

    boolean clickSlot(Minecraft mc, InventoryMenu m, int slot, String why);

    void delay(long until);

    String endFlight(long now);

    int findMarked(InventoryMenu m);

    void finishRun(String why);

    void flight();

    boolean inFlight();

    void itemDone();

    ArrayDeque<String> log();

    void logLine(String line);

    String markedName();

    String markedSnbt();

    long nextAt();

    boolean returning();

    List<String> runLines();

    void setOrigin(int slot);

    void setStopReason(String why);

    int shownLimit();

    void stopRun(String why);
}
