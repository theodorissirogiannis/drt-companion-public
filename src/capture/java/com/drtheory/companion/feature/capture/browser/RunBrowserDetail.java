package com.drtheory.companion.feature.capture.browser;

import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.core.io.Lang;
import com.drtheory.companion.core.text.Stamp;
import com.drtheory.companion.feature.capture.RunStore;
import com.drtheory.companion.feature.capture.RunTracker;
import com.drtheory.companion.feature.capture.dashboard.api.Dashboard;
import com.drtheory.companion.feature.capture.drops.api.DropFacts;
import com.drtheory.companion.feature.capture.model.RunDetails;
import com.drtheory.companion.platform.hudtext.RunViews;
import com.drtheory.companion.platform.text.Legacy;
import com.drtheory.companion.ui.CoreTokens;
import com.drtheory.companion.ui.FitText;
import com.drtheory.companion.ui.ScaledText;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * The selected run drawn into the run browser's detail canvas: the name, the files line, the start and end, the stat sections the
 * HUD shows (every item), then the details lines and the items it dropped. Drawing into a painter that draws nothing measures it.
 */
final class RunBrowserDetail {

    private static final int DROP_H = 22, MARGIN = 2;

    private RunBrowserDetail() {}

    /** Draws the run at the top left of {@code p}, {@code width} wide; returns the height used. */
    static int draw(
            Painter p,
            int width,
            RunStore.Entry e,
            RunDetails details,
            @Nullable RunViews views,
            int mouseX,
            int mouseY) {
        int x = MARGIN, w = width - 2 * MARGIN;
        JsonObject r = e.row;
        int cy = 0;
        p.text(Component.literal("§l" + FitText.cut(p, RunStore.nameOf(e), w, 1f)), x, cy, CoreTokens.VALUE, true);
        cy += 11;
        ScaledText.text(
                p,
                "§8" + e.id + (e.live ? Lang.get("drtcompanion.runsScreen.inProgress") : "")
                        + Lang.get("drtcompanion.runsScreen.files") + RunStore.human(RunStore.runSize(e.id))
                        + Lang.get("drtcompanion.runsScreen.runs2") + e.id + "/)",
                x,
                cy,
                CoreTokens.FAINT,
                false);
        cy += 10;
        ScaledText.text(
                p,
                Lang.get("drtcompanion.runsScreen.started")
                        + Stamp.dateTime(e.startedAt())
                        + Lang.get("drtcompanion.runsScreen.duration")
                        + RunTracker.formatDuration(RunDetails.dur(r))
                        + Lang.get("drtcompanion.runsScreen.start")
                        + RunDetails.reason(RunStore.str(r, "startReason"))
                        + Lang.get("drtcompanion.runsScreen.end")
                        + RunDetails.reason(RunStore.str(r, "endReason")),
                x,
                cy,
                CoreTokens.MUTED,
                false);
        cy += 12;
        cy += Dashboard.drawRun(p, RunStore.source(r), RunDetails.dur(r), x, cy, w);

        if (views != null) {
            List<String> extra = views.lines(new RunViews.Run(e.id, e.row));
            if (!extra.isEmpty()) {
                p.fill(x - 2, cy, w + 4, 1, CoreTokens.DIVIDER);
                cy = lines(p, extra, x, cy + 4, w);
            }
        }
        List<String> lines = details.lines(
                r,
                new RunDetails.Extras(
                        RunStore.eventsFor(e.id, "gateway_result"),
                        RunStore.eventsFor(e.id, "rift_titan"),
                        RunStore.altarsFor(e.id),
                        RunStore.dungeonsFor(e.id)));
        if (!lines.isEmpty()) {
            p.fill(x - 2, cy, w + 4, 1, CoreTokens.DIVIDER);
            ScaledText.text(p, Lang.get("drtcompanion.runsScreen.details"), x, cy + 4, CoreTokens.FAINT, false);
            cy += 14;
            cy = lines(p, lines, x, cy, w);
        }
        List<JsonObject> deaths = killedBy(e.id);
        if (!deaths.isEmpty()) {
            cy += 4;
            p.fill(x - 2, cy, w + 4, 1, CoreTokens.DIVIDER);
            ScaledText.text(p, Lang.get("drtcompanion.runsScreen.killedBy"), x, cy + 4, CoreTokens.FAINT, false);
            cy += 14;
            for (JsonObject d : deaths) {
                killer(p, d, x, cy, w, mouseX, mouseY);
                cy += DROP_H;
            }
        }
        List<JsonObject> drops = RunStore.dropsFor(e.id);
        if (!drops.isEmpty()) {
            cy += 4;
            p.fill(x - 2, cy, w + 4, 1, CoreTokens.DIVIDER);
            ScaledText.text(
                    p,
                    Lang.get("drtcompanion.runsScreen.items")
                            + drops.size()
                            + Lang.get("drtcompanion.runsScreen.gearAsDropped"),
                    x,
                    cy + 4,
                    CoreTokens.FAINT,
                    false);
            cy += 14;
            for (JsonObject d : drops) {
                drop(p, d, x, cy, w, mouseX, mouseY);
                cy += DROP_H;
            }
        }
        return cy + 6;
    }

    /** Wrapped lines from {@code y}; an empty line is a gap. Returns the y below them. */
    private static int lines(Painter p, List<String> raw, int x, int y, int w) {
        int cy = y;
        for (String line : raw) {
            if (line.isEmpty()) {
                cy += 4;
                continue;
            }
            for (String l : ScaledText.wrap(Minecraft.getInstance().font, line, (int) (w / ScaledText.TEXT))) {
                ScaledText.text(p, l, x, cy, CoreTokens.VALUE, false);
                cy += 9;
            }
        }
        return cy;
    }

    /** The run's PvP deaths whose row kept the killer's weapon (events.jsonl {@code pvp_death} rows with a stack). */
    private static List<JsonObject> killedBy(String runId) {
        List<JsonObject> out = new ArrayList<>();
        for (JsonObject o : RunStore.eventsFor(runId, "chat_event"))
            if ("pvp_death".equals(RunStore.str(o, "kind")) && o.has(DropFacts.STACK)) out.add(o);
        return out;
    }

    /** One death: the weapon's icon (its tooltip on hover), its name and who held it. */
    private static void killer(Painter p, JsonObject d, int x, int y, int w, int mouseX, int mouseY) {
        ItemStack st = DropFacts.stack(d);
        String weapon = RunStore.str(d, "weapon");
        if (!st.isEmpty()) {
            p.stack(st, x, y + 1);
            if (mouseX >= x && mouseX < x + 18 && mouseY >= y && mouseY < y + DROP_H)
                p.stackTooltip(st, mouseX, mouseY);
            weapon = Legacy.of(st.getHoverName());
        }
        int tx = x + 22;
        p.text(
                Component.literal(FitText.cut(p, weapon == null ? "?" : weapon, w - 22, 1f)),
                tx,
                y + 1,
                CoreTokens.VALUE);
        p.text(
                Component.literal(FitText.cut(
                        p,
                        Lang.get("drtcompanion.runsScreen.killedByPlayer", String.valueOf(RunStore.str(d, "killer"))),
                        w - 22,
                        1f)),
                tx,
                y + 10,
                CoreTokens.FAINT);
    }

    /** One dropped item: its icon, the name in its rarity colour and a short grey line. */
    static void drop(Painter p, JsonObject d, int x, int y, int w, int mouseX, int mouseY) {
        ItemStack st = DropFacts.stack(d);
        if (!st.isEmpty()) {
            p.stack(st, x, y + 1);
            if (mouseX >= x && mouseX < x + 18 && mouseY >= y && mouseY < y + DROP_H)
                p.stackTooltip(st, mouseX, mouseY);
        }
        int tx = x + 22;
        p.text(Component.literal(FitText.cut(p, DropFacts.coloured(d), w - 22, 1f)), tx, y + 1, CoreTokens.VALUE);
        p.text(
                Component.literal(FitText.cut(p, "§7" + DropFacts.summary(d), w - 22, 1f)),
                tx,
                y + 10,
                CoreTokens.FAINT);
    }
}
