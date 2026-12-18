package com.drtheory.companion.feature.refinery;

import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.feature.hud.parse.DrPanels;
import com.drtheory.companion.feature.refinery.model.OrbTimers;
import com.drtheory.companion.feature.refinery.model.OreRates;
import com.drtheory.companion.feature.refinery.model.RefineryLines;
import com.drtheory.companion.feature.refinery.model.RefineryText.Kind;
import java.util.List;

/**
 * The refinery's block for the objectives stack: "Divinity orb ready in 23m", "Reforge orb ready ✓", and the ore rows, as the rows of
 * an entry titled "Refinery". The app draws it under the objectives (PanelsHud). Nothing is returned while nothing is running.
 */
public final class RefineryHud {

    /** The entry to draw, or null when the element is off or has nothing to show; {@code sample} gives the Move HUD / Preview lines. */
    public static DrPanels.Objective entry(boolean sample, long now) {
        if (!Settings.REFINERY_HUD.get()) return null;
        List<String> lines = sample
                ? sample(now)
                : RefineryLines.lines(
                        Refinery.orbs().views(now, Refinery.me(net.minecraft.client.Minecraft.getInstance())),
                        Refinery.ores().rows(),
                        Settings.REFINERY_ORES.get(),
                        now);
        return entry(lines);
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
                Settings.REFINERY_ORES.get(),
                now);
    }

    private RefineryHud() {}
}
