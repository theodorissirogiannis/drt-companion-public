package com.drtheory.companion.feature.map.atlas;

import com.drtheory.companion.feature.map.LabelLayout;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;

/**
 * Which atlas labels show and in which order they are placed. Region names always show; sub-region names only when
 * zoomed in ({@value #NAMED_MIN_ZOOM} px per block, the webapp's "max zoom - 6"); only the main polygon of a split sub-region is labelled. A label is skipped when its box touches one already placed, so the order is the priority: regions before
 * sub-regions, larger areas first. Pure.
 */
public final class AtlasLabels {

    public static final double NAMED_MIN_ZOOM = 0.25;

    /** Whether the layer's names are drawn at this zoom (px per block). */
    public static boolean shown(AtlasLayer layer, double zoom) {
        return switch (layer) {
            case MAJOR -> true;
            case NAMED -> zoom >= NAMED_MIN_ZOOM;
        };
    }

    /** The label's lines: the name, and for a sub-region its density line ("T1 Very Low · T2 Mid") when it has one. */
    public static List<String> lines(AtlasItem it, SubRegions.Info info) {
        if (it.layer() == AtlasLayer.NAMED && info != null && info.known())
            return List.of(it.name(), SubRegions.densityText(info.tiers()));
        return List.of(it.name());
    }

    /** The items to label at this zoom, in placement priority (major first, then larger areas first, then name). */
    public static List<AtlasItem> order(List<AtlasItem> items, double zoom) {
        List<AtlasItem> out = new ArrayList<>();
        for (AtlasItem it : items) if (it.primary() && shown(it.layer(), zoom)) out.add(it);
        out.sort(Comparator.comparingInt((AtlasItem i) -> i.layer().ordinal())
                .thenComparing((a, b) -> Double.compare(b.area(), a.area()))
                .thenComparing(AtlasItem::name));
        return out;
    }

    /**
     * Places the candidates in order: each is kept only when its box {@code {x0, y0, x1, y1}} (null = off screen, skipped)
     * touches no box kept before.
     */
    public static <T> List<T> place(List<T> ordered, Function<T, int[]> box, LabelLayout layout) {
        List<T> out = new ArrayList<>();
        for (T t : ordered) {
            int[] b = box.apply(t);
            if (b != null && layout.place(b[0], b[1], b[2], b[3])) out.add(t);
        }
        return out;
    }

    private AtlasLabels() {}
}
