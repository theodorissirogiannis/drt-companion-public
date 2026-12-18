package com.drtheory.companion.feature.map.atlas;

/**
 * The region button's modes, as the webapp's: Regions: Off, Regions (the default), Sub-Regions; plus Dev, the development view of the paint tool
 * (plan region-dev-view), offered only while the paint tool is enabled in the settings. Dev draws none of the atlas layers.
 */
public enum RegionMode {
    OFF("Regions: Off", "off"),
    REGIONS("Regions", "regions"),
    SUB_REGIONS("Sub-Regions", "sub_regions"),
    DEV("Regions: Dev", "dev");
    public final String label, id;

    RegionMode(String label, String id) {
        this.label = label;
        this.id = id;
    }

    /** The mode a click on the button leads to without the Dev state: Off, Regions, Sub-Regions, Off ... */
    public RegionMode next() {
        return next(false);
    }

    /** As {@link #next()}; with {@code dev} the cycle has the Dev state too: Off, Regions, Sub-Regions, Dev, Off ... */
    public RegionMode next(boolean dev) {
        RegionMode n = values()[(ordinal() + 1) % values().length];
        return n == DEV && !dev ? OFF : n;
    }

    /** The mode of a stored id; anything else is the default, {@link #REGIONS}. */
    public static RegionMode of(String id) {
        for (RegionMode m : values()) if (m.id.equals(id)) return m;
        return REGIONS;
    }

    /** Whether the layer's outlines are drawn in this mode. */
    public boolean draws(AtlasLayer layer) {
        return layer == AtlasLayer.MAJOR ? this == REGIONS : layer == AtlasLayer.NAMED && this == SUB_REGIONS;
    }
}
