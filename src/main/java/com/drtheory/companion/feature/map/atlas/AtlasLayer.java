package com.drtheory.companion.feature.map.atlas;

/**
 * The two display layers of the merged region data (the webapp's vocabulary): regions and sub-regions. Territories are no layer
 * of their own: their data is part of the sub-regions. Colours, stroke widths and alphas are the webapp's. Pure (no Minecraft types).
 */
public enum AtlasLayer {
    MAJOR("major", "Regions", 0xE0BC74, 2, 0xCC, 0xE8D3A1),
    NAMED("named", "Sub-regions", 0xB4C6A2, 1, 0x6E, 0xB5C3AA);

    /** The layer's id in a search candidate's kind. */
    public final String id;

    public final String label;
    /** The layer colour (RGB). */
    public final int rgb;
    /** Outline thickness in GUI pixels (the webapp's 1.7 and 1 rounded) and its alpha (0.8 and 0.43). */
    public final int stroke, strokeAlpha;

    public final int labelRgb;

    AtlasLayer(String id, String label, int rgb, int stroke, int strokeAlpha, int labelRgb) {
        this.id = id;
        this.label = label;
        this.rgb = rgb;
        this.stroke = stroke;
        this.strokeAlpha = strokeAlpha;
        this.labelRgb = labelRgb;
    }

    /** The fill alpha, the webapp's 0.035. */
    public static final int FILL_ALPHA = 9;

    public static AtlasLayer byId(String id) {
        for (AtlasLayer l : values()) if (l.id.equals(id)) return l;
        return null;
    }
}
