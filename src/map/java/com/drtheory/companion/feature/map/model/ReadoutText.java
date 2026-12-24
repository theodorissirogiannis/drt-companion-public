package com.drtheory.companion.feature.map.model;

import com.drtheory.companion.core.domain.world.MapLayers;
import com.drtheory.companion.feature.map.MapPresets;

/** The strings of the map screen's cursor readout line. */
public final class ReadoutText {

    private ReadoutText() {}

    public static String fmtZoom(double z) {
        return z >= 1 ? Integer.toString((int) z) : "1/" + (int) Math.round(1 / z);
    }

    /** "Surface", "Caves", "Y 208–223", with "(auto)" while Auto picked it. */
    public static String layerText(String layer, String mode, MapPresets.View presetView) {
        if (presetView != null) return presetView.label();
        return MapLayers.label(layer) + (ChipBar.AUTO.equals(mode) ? " (auto)" : "");
    }

    /** The block position and the surface y ("?" when unknown). */
    public static String head(int bx, int bz, Integer surfaceY) {
        return "§fx " + bx + "  z " + bz + "  §7y " + (surfaceY == null ? "?" : surfaceY.toString());
    }

    /** The development view's region part: {@code names} null = none there, {@code levels} empty = none shown. */
    public static String devRegion(String names, String levels) {
        return "  §8|  §b" + (names == null ? "§7no dev region here" : names + " §7(dev)")
                + (levels.isEmpty() ? "" : "  §8|  §7levels: §f" + levels);
    }

    /** The observed / painted region part; {@code label} null = no sample. */
    public static String region(String label, boolean painted) {
        return "  §8|  §b" + (label == null ? "§7no region sample here" : label + (painted ? " §7(painted)" : ""));
    }

    /** The colour of line {@code i} of the dev tooltip (title, detail, minor), as {@code 0xRRGGBB}. */
    public static int devLineColour(int i) {
        return i % 3 == 0 ? 0xFFFFFF : i % 3 == 1 ? 0xE5E7EB : 0x9CA3AF;
    }
}
