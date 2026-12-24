package com.drtheory.companion.api.v0;

import java.util.List;

/**
 * The service the host provides to the map: the active pack sources, in precedence order (ascending order number,
 * ties in registration order). A module that contributes a source is not in the list while it is switched off.
 */
public interface MapPackSources {

    /** The sources of the active modules, first one wins. */
    List<MapPackSource> active();
}
