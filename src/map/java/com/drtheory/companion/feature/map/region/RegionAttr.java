package com.drtheory.companion.feature.map.region;

import com.drtheory.companion.core.domain.world.MapLayers;
import com.drtheory.companion.feature.map.atlas.Alignment;
import java.util.Locale;

/**
 * What the development view knows about a region, sub-region or landmark by name (plan region-dev-view D7, D8, D10): its kind, its
 * alignment (sub-regions only) and the layer it lies on. Immutable, pure.
 */
public record RegionAttr(Kind kind, Alignment alignment, Layer layer) {

    /** Region: the area itself. Sub-region: as DR's HUD shows. Landmark: a named place the HUD does not show as a sub-region (Dev view only). */
    public enum Kind {
        REGION("Region", "region"),
        SUB_REGION("Sub-region", "sub_region"),
        LANDMARK("Landmark", "landmark");
        public final String label, id;

        Kind(String label, String id) {
            this.label = label;
            this.id = id;
        }

        public static Kind of(String id) {
            for (Kind k : values()) if (k.id.equals(id)) return k;
            return null;
        }
    }

    /** Where a sub-region lies: the map's own Surface / Caves layers, or both (a sub-region that spans over and under ground). */
    public enum Layer {
        SURFACE(MapLayers.SURFACE),
        CAVES(MapLayers.CAVE),
        BOTH("both");

        public final String id;

        Layer(String id) {
            this.id = id;
        }

        public String label() {
            return this == BOTH ? "Surface and Cave" : MapLayers.label(id);
        }

        /** Surface, Caves, Both, Surface ... */
        public Layer next() {
            return values()[(ordinal() + 1) % values().length];
        }

        public static Layer of(String id) {
            for (Layer l : values()) if (l.id.equals(id)) return l;
            return null;
        }
    }

    /** The attributes of a name nobody set: a region for an area, a sub-region for a sub-region, no alignment, both layers. */
    public static RegionAttr defaults(String sub) {
        return new RegionAttr(sub == null || sub.isBlank() ? Kind.REGION : Kind.SUB_REGION, null, Layer.BOTH);
    }

    public boolean isDefault(String sub) {
        return equals(defaults(sub));
    }

    /** The alignment that counts: only a sub-region has one. */
    public Alignment effectiveAlignment() {
        return kind == Kind.SUB_REGION ? alignment : null;
    }

    public RegionAttr withKind(Kind k) {
        return new RegionAttr(k, alignment, layer);
    }

    public RegionAttr withAlignment(Alignment a) {
        return new RegionAttr(kind, a, layer);
    }

    public RegionAttr withLayer(Layer l) {
        return new RegionAttr(kind, alignment, l);
    }

    /** "Sub-region · Surface · Lawful" for the hover. */
    public String summary() {
        Alignment a = effectiveAlignment();
        return kind.label + " · " + layer.label() + (a == null ? "" : " · " + a.label);
    }

    public static String alignmentId(Alignment a) {
        return a == null ? null : a.name().toLowerCase(Locale.ROOT);
    }

    public static Alignment alignmentOf(String id) {
        if (id == null) return null;
        for (Alignment a : Alignment.values()) if (a.name().equalsIgnoreCase(id)) return a;
        return null;
    }
}
