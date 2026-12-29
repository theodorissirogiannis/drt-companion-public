package com.drtheory.companion.feature.orbing.imprint;

import com.drtheory.companion.api.v0.ui.UiContribution;
import com.drtheory.companion.feature.orbing.imprint.api.AutoImprints;
import java.util.List;
import net.minecraft.client.Minecraft;

/** The {@link AutoImprints} api over the mode's static state. */
public final class AutoImprintImpl implements AutoImprints {

    public static final AutoImprintImpl INSTANCE = new AutoImprintImpl();

    private AutoImprintImpl() {}

    @Override
    public void tick(Minecraft mc) {
        AutoImprint.tick(mc);
    }

    @Override
    public void preselect(String line) {
        AutoImprint.preselect(line);
    }

    @Override
    public List<UiContribution> contributions() {
        return ImprintSidePanel.contributions();
    }
}
