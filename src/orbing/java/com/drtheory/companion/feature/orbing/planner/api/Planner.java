package com.drtheory.companion.feature.orbing.planner.api;

import com.drtheory.companion.api.v0.ui.UiNode;
import com.drtheory.companion.feature.orbing.OrbRun;
import com.drtheory.companion.feature.orbing.PlanItemReader;
import com.drtheory.companion.feature.orbing.planner.PlannerImpl;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.world.inventory.InventoryMenu;
import org.jspecify.annotations.Nullable;

/**
 * The planner as the rest of orbing sees it: whether a plan is active or running, the tick entry points, the panel and
 * its keys. Everything else of the planner (the plan, the setup, the Divinity price state) stays inside the feature.
 */
public interface Planner {

    /** The stop reasons the planner run leaves in the run state while it waits. */
    String WAITING = "Planning, one moment", CURSOR_FULL = "Empty the cursor first";

    static Planner get() {
        return PlannerImpl.INSTANCE;
    }

    /** The Planner tab is the open tab. */
    boolean active();

    void setActive(boolean v);

    /** A planner run is going (the clicks are the planner's). */
    boolean engaged();

    /** The planner waits for its plan or the cursor before the run starts. */
    boolean armed();

    /** An Alteration sample run rides on the planner. */
    boolean sampling();

    /** Orbs used by the planner run. */
    int used();

    List<String> wanted();

    /** The cursor relative to the planner's orbs. */
    OrbRun.Cursor cursor(InventoryMenu m);

    /** Reads the marked item and aligns the plan with it, then starts (or arms) the run. */
    void prepareAndStart(InventoryMenu m, int slot);

    void start(InventoryMenu m, int slot);

    void startSample(InventoryMenu m, int slot, int count);

    void cancelWait();

    void tick(Minecraft mc, InventoryMenu m, long now);

    void tickArmed(Minecraft mc, InventoryMenu m, long now);

    void onStopped(String why);

    void onClosed(boolean wasRunning);

    /** Forgets the run's world on disconnect. */
    void reset();

    void resetSetup();

    /** The wait text the Enchanter shows while the plan is not ready, or null. */
    @Nullable
    String enchanterWait();

    /** The imprint line of the plan for {@code g}. */
    @Nullable
    String planImprintLine(PlanItemReader.Gear g);

    /** Records the owner's own imprint price for a tier and rarity (gems). */
    void setImprintPrice(int tier, String rarity, int gems);

    /** The Planner tab's panel for the survival inventory {@code m}; starts the planning in the background. */
    UiNode panel(InventoryMenu m);

    /** A key press on the Planner tab; true when the planner took it. */
    boolean press(String key, InventoryMenu m);
}
