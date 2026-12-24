package com.drtheory.companion.feature.dry;

import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.api.v0.ui.UiContribution;
import com.drtheory.companion.api.v0.ui.UiInput;
import com.drtheory.companion.api.v0.ui.UiNode;
import com.drtheory.companion.api.v0.ui.UiScreenModel;
import com.drtheory.companion.core.dry.DryModel;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.core.io.Lang;
import com.drtheory.companion.feature.capture.DryLive;
import com.drtheory.companion.ui.CleanUpScreen;
import com.drtheory.companion.ui.CoreTokens;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.LongSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * The Dry screen as a SCREEN contribution, drawn by the UI host: how long you have gone without a drop. The list has four
 * groups (tiers, tier and rarity, named elites, dungeons); the detail lists the selected group's rows with the kills (or
 * rolls) since the last drop, the drops seen and when the last one was. The counters are the current character's
 * ({@link DryLive}). "Reset group" and "Reset all" start again after a second click within four seconds.
 */
final class DryScreen implements UiInput {

    static final Id ID = Id.of("dry", "window");

    /** The gap between columns and the height of the two heading lines, in pixels (the columns are as wide as their text). */
    static final int COL_GAP = 8, HEADING_H = 24, LIST_W = 200, ROW_H = 24, LINE_H = 10;

    static final long ARM_MS = 4000L;
    private static final DryView.Section[] SECTIONS = DryView.Section.values();

    /** What the screen shows of the current character: the selected group's rows and every group's summary line. */
    record Data(List<DryView.Row> rows, String[] summaries) {}

    private final LongSupplier clock;
    private final Function<DryView.Section, @Nullable Data> source;
    private final Consumer<DryView.Section> resetGroup;
    private final Runnable resetAll;
    private final Runnable cleanUp;
    private final java.util.function.BooleanSupplier seeding;
    private int selected;
    private @Nullable String armed;
    private long armedAt;

    DryScreen(
            LongSupplier clock,
            Function<DryView.Section, @Nullable Data> source,
            java.util.function.BooleanSupplier seeding,
            Consumer<DryView.Section> resetGroup,
            Runnable resetAll,
            Runnable cleanUp) {
        this.clock = clock;
        this.source = source;
        this.seeding = seeding;
        this.resetGroup = resetGroup;
        this.resetAll = resetAll;
        this.cleanUp = cleanUp;
    }

    /** The screen of the running game. */
    static DryScreen running() {
        return new DryScreen(
                System::currentTimeMillis,
                DryScreen::read,
                DryLive::seeding,
                s -> DryCleanUp.reset(s),
                () -> new DryCleanUp(() -> {}).deleteAll(),
                () -> {
                    Minecraft mc = Minecraft.getInstance();
                    mc.gui.setScreen(new CleanUpScreen(mc.gui.screen(), new DryCleanUp(() -> {})));
                });
    }

    private static @Nullable Data read(DryView.Section s) {
        Object[] got = DryLive.read(
                (DryModel m) -> {
                    String[] sums = new String[SECTIONS.length];
                    for (int i = 0; i < sums.length; i++) sums[i] = DryView.summary(m, SECTIONS[i]);
                    return new Object[] {DryView.rows(m, s), sums};
                },
                null);
        if (got == null) return null;
        @SuppressWarnings("unchecked")
        List<DryView.Row> rows = (List<DryView.Row>) got[0];
        return new Data(rows, (String[]) got[1]);
    }

    /** Registers the screen's contribution. */
    static void register(ModuleContext ctx) {
        DryScreen s = running();
        ctx.ui().contribute(UiContribution.screen(ID, 0, s::model, s));
    }

    DryView.Section section() {
        return SECTIONS[Math.min(selected, SECTIONS.length - 1)];
    }

    private boolean armedFor(String what) {
        return armed != null && armed.equals(what) && clock.getAsLong() - armedAt < ARM_MS;
    }

    private boolean confirm(String what) {
        if (armedFor(what)) {
            armed = null;
            return true;
        }
        armed = what;
        armedAt = clock.getAsLong();
        return false;
    }

    UiScreenModel model() {
        Data d = source.apply(section());
        List<UiNode.ListView.Row> rows = new ArrayList<>();
        for (int i = 0; i < SECTIONS.length; i++) rows.add(row(i, d));
        UiNode detail = new UiNode.Scroll("detail" + selected, detail(d));
        boolean live = d != null;
        UiNode.Button reset = new UiNode.Button(
                        "reset_group",
                        Component.literal(
                                armedFor("group" + selected)
                                        ? Lang.get("drtcompanion.dryScreen.confirm")
                                        : Lang.get("drtcompanion.dryScreen.resetGroup")))
                .withTooltip(Component.literal(Lang.get("drtcompanion.dryScreen.startsTheSelectedGroup")));
        UiNode.Button all = new UiNode.Button(
                "reset_all",
                Component.literal(
                        armedFor("all")
                                ? Lang.get("drtcompanion.dryScreen.confirm")
                                : Lang.get("drtcompanion.dryScreen.resetAll")));
        UiNode.Button clean = new UiNode.Button(
                        "clean_up", Component.literal(Lang.get("drtcompanion.dryScreen.cleanUp")))
                .withTooltip(Component.literal(Lang.get("drtcompanion.dryScreen.resetTheRowsWhose")));
        UiNode.Button close =
                new UiNode.Button(UiScreenModel.CLOSE, Component.literal(Lang.get("drtcompanion.dryScreen.close")));
        return new UiScreenModel(
                Component.translatable("drtcompanion.tab.dry"),
                List.of(),
                null,
                "dry",
                new UiNode.Split(new UiNode.ListView("sections", rows, selected, ROW_H), LIST_W, detail),
                live ? List.of(clean, reset, all, close) : List.of(clean, close));
    }

    private UiNode.ListView.Row row(int i, @Nullable Data d) {
        String sub = d == null || d.summaries()[i] == null ? "" : d.summaries()[i];
        return new UiNode.ListView.Row(
                "sec:" + i,
                new UiNode.Grid(1, List.of(line(SECTIONS[i].title(), CoreTokens.VALUE), line(sub, CoreTokens.MUTED))));
    }

    private static UiNode line(String text, com.drtheory.companion.api.v0.ColourToken token) {
        Component c = Component.literal(text);
        return new UiNode.Line(() -> c, () -> Component.empty(), token, null);
    }

    private UiNode detail(@Nullable Data d) {
        if (d == null) return line(Lang.get("drtcompanion.dryScreen.joinAServerThe"), CoreTokens.FAINT);
        if (seeding.getAsBoolean())
            return line(Lang.get("drtcompanion.dryScreen.readingYourHistory"), CoreTokens.FAINT);
        List<DryView.Row> rows = d.rows();
        DryView.Section s = section();
        long now = clock.getAsLong();
        return new UiNode.Canvas(
                "table",
                UiNode.Canvas.FILL,
                HEADING_H + rows.size() * LINE_H,
                (p, w, h, pt) -> table(p, w, s, rows, now));
    }

    /**
     * The columns sit at the pane's right edge, each as wide as its widest text (heading, or "12 days ago") and a gap:
     * "Last drop" touches the edge, "Drops" and "Dry" follow to its left. The widths are measured with the painter's font.
     */
    private static void table(Painter p, int w, DryView.Section s, List<DryView.Row> rows, long now) {
        String dry = Lang.get("drtcompanion.dryScreen.dry"),
                drops = Lang.get("drtcompanion.dryScreen.drops"),
                lastH = Lang.get("drtcompanion.dryScreen.lastDrop");
        int lastW = Math.max(width(p, lastH), width(p, "99 days ago")) + COL_GAP,
                dropsW = width(p, drops) + COL_GAP,
                dryW = width(p, dry) + COL_GAP;
        for (DryView.Row r : rows) {
            lastW = Math.max(lastW, width(p, DryView.ago(now, r.last())) + COL_GAP);
            dropsW = Math.max(dropsW, width(p, DryView.number(r.drops())) + COL_GAP);
            dryW = Math.max(dryW, width(p, DryView.number(r.dry())) + COL_GAP);
        }
        int lastX = w - 2, dropsRight = lastX - lastW, dryRight = dropsRight - dropsW, labelRight = dryRight - dryW;
        text(p, cut(p, s.about(), lastX), 0, 0, CoreTokens.MUTED);
        right(p, dry, dryRight, 12, CoreTokens.MUTED);
        right(p, drops, dropsRight, 12, CoreTokens.MUTED);
        right(p, lastH, lastX, 12, CoreTokens.MUTED);
        int y = HEADING_H;
        for (DryView.Row r : rows) {
            text(p, cut(p, r.label(), labelRight), 0, y, CoreTokens.VALUE);
            right(p, DryView.number(r.dry()), dryRight, y, r.dry() > 0 ? CoreTokens.VALUE : CoreTokens.MUTED);
            right(p, DryView.number(r.drops()), dropsRight, y, CoreTokens.MUTED);
            right(p, DryView.ago(now, r.last()), lastX, y, r.last() > 0 ? CoreTokens.VALUE : CoreTokens.MUTED);
            y += LINE_H;
        }
    }

    private static int width(Painter p, String s) {
        return p.width(Component.literal(s));
    }

    private static void text(Painter p, String s, int x, int y, com.drtheory.companion.api.v0.ColourToken t) {
        p.text(Component.literal(s), x, y, t);
    }

    private static void right(Painter p, String s, int rightEdge, int y, com.drtheory.companion.api.v0.ColourToken t) {
        text(p, s, rightEdge - width(p, s), y, t);
    }

    /** {@code s} cut with an ellipsis to {@code max} pixels. */
    static String cut(Painter p, String s, int max) {
        if (width(p, s) <= max) return s;
        String t = s;
        while (!t.isEmpty() && width(p, t + "...") > max) t = t.substring(0, t.length() - 1);
        return t + "...";
    }

    @Override
    public boolean click(String key, double x, double y, int button) {
        if (key.startsWith("sec:")) {
            selected = Math.min(SECTIONS.length - 1, Integer.parseInt(key.substring(4)));
            return true;
        }
        switch (key) {
            case "clean_up" -> cleanUp.run();
            case "reset_group" -> {
                if (source.apply(section()) != null && confirm("group" + selected)) resetGroup.accept(section());
            }
            case "reset_all" -> {
                if (source.apply(section()) != null && confirm("all")) resetAll.run();
            }
            default -> {
                return false;
            }
        }
        return true;
    }
}
