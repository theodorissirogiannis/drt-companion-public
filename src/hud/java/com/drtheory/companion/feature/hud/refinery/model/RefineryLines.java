package com.drtheory.companion.feature.hud.refinery.model;

import com.drtheory.companion.core.io.Lang;
import com.drtheory.companion.feature.hud.refinery.model.RefineryText.Kind;
import java.util.ArrayList;
import java.util.List;

/** The texts of the refinery HUD, from lang, as legacy {@code §}-coded lines. */
public final class RefineryLines {

    /** "1h 39m", "23m", "4m 12s", "47s". */
    public static String duration(long ms) {
        long s = Math.max(0, ms) / 1000;
        long h = s / 3600, m = s % 3600 / 60;
        if (h > 0) return h + "h " + m + "m";
        if (m >= 5) return m + "m";
        if (m > 0) return m + "m " + s % 60 + "s";
        return s + "s";
    }

    /** The name of an orb kind, "Divinity" / "Reforge". */
    public static String orbName(Kind k) {
        return Lang.get(
                k == Kind.DIVINITY ? "drtcompanion.refinery.orb.divinity" : "drtcompanion.refinery.orb.reforge");
    }

    /** One orb line: "Divinity orb ready in 23m", "Reforge orb ready ✓", or "started" while no end is known. */
    public static String orb(OrbTimers.View v) {
        String name = orbName(v.kind());
        if (v.refiner() != null) {
            if (v.ready()) return "§a" + Lang.get("drtcompanion.refinery.other.ready", name, v.refiner());
            if (!v.known()) return "§e" + Lang.get("drtcompanion.refinery.other.started", name, v.refiner());
            return "§f" + Lang.get("drtcompanion.refinery.other.running", name, v.refiner(), duration(v.leftMs()));
        }
        if (v.ready()) return "§a" + Lang.get("drtcompanion.refinery.orb.ready", name);
        if (!v.known()) return "§e" + Lang.get("drtcompanion.refinery.orb.started", name);
        return "§f" + Lang.get("drtcompanion.refinery.orb.running", name, duration(v.leftMs()));
    }

    /** One ore line: "Orichalcum: 120 left, ≈ 14m", or "Orichalcum: 212 stored (3h ago)" while no cycle length is known. */
    public static String ore(OreRates.Row r, long now) {
        if (r.timed())
            return "§7" + Lang.get("drtcompanion.refinery.ore.rate", r.ore(), r.left(now), duration(r.msLeft(now)));
        return "§7" + Lang.get("drtcompanion.refinery.ore.stored", r.ore(), r.stored(), duration(now - r.seenAt()));
    }

    /** The ore rows worth showing: at least one cycle (3 ore) still to smelt. */
    public static boolean worth(OreRates.Row r, long now) {
        return r.smelting(now);
    }

    /** Every line of the element, orbs first. */
    public static List<String> lines(List<OrbTimers.View> orbs, List<OreRates.Row> ores, boolean showOres, long now) {
        List<String> out = new ArrayList<>();
        for (OrbTimers.View v : orbs) out.add(orb(v));
        if (showOres) for (OreRates.Row r : ores) if (worth(r, now)) out.add(ore(r, now));
        return out;
    }

    private RefineryLines() {}
}
