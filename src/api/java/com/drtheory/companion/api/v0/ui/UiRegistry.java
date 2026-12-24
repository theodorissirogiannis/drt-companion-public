package com.drtheory.companion.api.v0.ui;

import com.drtheory.companion.core.id.Id;
import java.util.List;
import net.minecraft.client.gui.screens.Screen;
import org.jspecify.annotations.Nullable;

/**
 * What a host sees of the contributions: a read-only view of the running modules' contributions, ordered. A module that is
 * off contributes nothing here. Experimental (API v0).
 */
public interface UiRegistry {

    /** The contributions of {@code surface}, by ascending order (ties in registration order). */
    List<UiContribution> contributions(Id surface);

    /** The SCREEN_SIDE contributions whose screen predicate accepts {@code screen} (every one when {@code screen} is null). */
    List<UiContribution> sidePanels(@Nullable Screen screen);

    /** Whether {@code c} shows now: its visibility setting is on (or it has none). A host draws only visible ones. */
    boolean isVisible(UiContribution c);

    /** Returns true once after its owner called {@code markDirty(id)}: the model must be rebuilt now. */
    boolean takeDirty(Id id);

    /** Whether a vanilla part is replaced now (a host that draws a replacement can ask; the core already hides the part). */
    boolean isReplaced(Id part);

    /** Tells the mod the player moved {@code contribution}: publishes {@code UiLayoutChanged}. */
    void layoutChanged(Id contribution);

    /** Tells the mod the scale of {@code contribution} changed: publishes {@code UiScaleChanged}. */
    void scaleChanged(Id contribution);
}
