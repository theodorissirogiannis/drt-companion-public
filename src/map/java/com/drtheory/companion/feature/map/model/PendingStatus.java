package com.drtheory.companion.feature.map.model;

import com.drtheory.companion.feature.map.obs.api.PendingCycle;

/** The "Next pending" walk's last result and the click area of the status line. */
public final class PendingStatus {

    private PendingCycle.Pick pick;
    private long pickAt;
    private final int[] area = new int[4];

    public void record(PendingCycle.Pick p, long now) {
        pick = p;
        pickAt = now;
    }

    /** "pending chest 3/159 · 42 blocks" while a walk is on (20 s after the last press), else "". */
    public String line(long now) {
        if (pick == null || now - pickAt > PendingCycle.RESET_MS) return "";
        return "pending chest " + pick.rank() + "/" + pick.total() + " · " + Math.round(pick.distance()) + " blocks";
    }

    public void clearArea() {
        area[2] = area[0];
    }

    public void setArea(int x0, int y0, int x1, int y1) {
        area[0] = x0;
        area[1] = y0;
        area[2] = x1;
        area[3] = y1;
    }

    public boolean hit(double x, double y) {
        return area[2] > area[0] && x >= area[0] && x < area[2] && y >= area[1] && y < area[3];
    }
}
