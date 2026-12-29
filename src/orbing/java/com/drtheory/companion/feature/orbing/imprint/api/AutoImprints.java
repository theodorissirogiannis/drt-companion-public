package com.drtheory.companion.feature.orbing.imprint.api;

import com.drtheory.companion.api.v0.ui.UiContribution;
import com.drtheory.companion.feature.orbing.imprint.AutoImprintImpl;
import java.util.List;
import net.minecraft.client.Minecraft;

/**
 * Auto imprint as the rest of orbing sees it: the tick, the preselected line and the side panel. Everything else of the
 * mode (the run, the cap, the panel) stays inside the feature.
 */
public interface AutoImprints {

    static AutoImprints get() {
        return AutoImprintImpl.INSTANCE;
    }

    /** The per-tick driver of the imprint run. */
    void tick(Minecraft mc);

    /** Remembers the bonus line the planner or the orbing run is working on as the imprint target. */
    void preselect(String line);

    /** The side panel contributions of the imprint page. */
    List<UiContribution> contributions();
}
