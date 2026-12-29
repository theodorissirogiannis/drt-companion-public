package com.drtheory.companion.feature.map.view;

import com.drtheory.companion.feature.map.obs.api.Pending;
import com.drtheory.companion.feature.map.obs.api.PendingCycle;
import com.drtheory.companion.feature.map.obs.chests.api.Chest;
import com.drtheory.companion.feature.map.obs.chests.api.ChestLayer;
import java.util.ArrayList;
import java.util.List;

/**
 * What the "Next pending" walk ({@link PendingCycle}) visits in a world: the chests whose type is not known yet (plain spawners are not
 * chests). The list is built when asked (a key press: one pass over the chests, never per frame).
 */
public final class PendingTargets {

    public static List<PendingCycle.Target> of(String world) {
        List<PendingCycle.Target> out = new ArrayList<>();
        if (world == null) return out;
        for (Chest c : ChestLayer.chests(world)) {
            if (Pending.chest(c) != null)
                out.add(new PendingCycle.Target("c:" + c.x + "," + c.y + "," + c.z, c.x + 0.5, c.z + 0.5));
        }
        return out;
    }

    private PendingTargets() {}
}
