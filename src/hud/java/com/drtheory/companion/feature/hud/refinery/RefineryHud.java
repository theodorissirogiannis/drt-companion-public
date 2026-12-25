package com.drtheory.companion.feature.hud.refinery;

import com.drtheory.companion.core.io.Lang;
import com.drtheory.companion.feature.hud.refinery.model.OrbTimers;
import com.drtheory.companion.feature.hud.refinery.model.OreRates;
import com.drtheory.companion.feature.hud.refinery.model.RefineryLines;
import com.drtheory.companion.feature.hud.refinery.model.RefineryText.Kind;
import com.drtheory.companion.platform.hudtext.parse.DrPanels;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * The refinery's block for the objectives stack: "Divinity orb ready in 23m", "Reforge orb ready ✓", and the ore rows, as the rows of
 * an entry titled "Refinery". The HUD module draws it under the objectives (PanelsHud), through the {@code ObjectivesEntry} service. Nothing is returned while nothing is running.
 */
public final class RefineryHud {

    /** The entry to draw, or null when the element is off or has nothing to show; {@code sample} gives the Move HUD / Preview lines. */
    public static DrPanels.@Nullable Objective entry(boolean sample, long now) {
        if (!RefinerySettings.HUD.get()) return null;
        List<String> lines = sample
                ? sample(now)
                : RefineryLines.lines(
                        Refinery.orbs().views(now, Refinery.me(net.minecraft.client.Minecraft.getInstance())),
                        Refinery.ores().rows(),
                        RefinerySettings.ORES.get(),
                        now);
        return entry(lines);
    }

    /** The bakery's block ("Bakery": "Restock in 1h 29m" / "Restocked ✓"), or null when it is off or has no timer. */
    public static DrPanels.@Nullable Objective bakeryEntry(boolean sample, long now) {
        if (!RefinerySettings.BAKERY.get()) return null;
        String line = sample
                ? Lang.get("drtcompanion.bakery.restock", "1h 12m")
                : Refinery.bakery().line(now);
        if (line == null) return null;
        DrPanels.Objective o = entry(List.of(line));
        o.title = "Bakery";
        return o;
    }

    static DrPanels.Objective entry(List<String> lines) {
        if (lines.isEmpty()) return null;
        DrPanels.Objective o = new DrPanels.Objective();
        o.title = "Refinery";
        o.kind = DrPanels.Kind.REFINERY;
        for (String l : lines) o.rows.add(new Object[] {"text", l});
        return o;
    }

    /** What Move HUD and Preview show. */
    static List<String> sample(long now) {
        return RefineryLines.lines(
                List.of(
                        new OrbTimers.View(Kind.DIVINITY, false, true, 23 * 60_000L),
                        new OrbTimers.View(Kind.REFORGE, true, true, 0, "Alex")),
                List.of(new OreRates.Row("Orichalcum", 120, 288, now, now + 40 * 150_000L, 150_000L, true)),
                RefinerySettings.ORES.get(),
                now);
    }

    private RefineryHud() {}
}
