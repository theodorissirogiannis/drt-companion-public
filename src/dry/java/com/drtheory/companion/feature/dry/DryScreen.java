package com.drtheory.companion.feature.dry;

import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.api.v0.ui.UiContribution;
import com.drtheory.companion.api.v0.ui.UiInput;
import com.drtheory.companion.api.v0.ui.UiNode;
import com.drtheory.companion.api.v0.ui.UiScreenModel;
import com.drtheory.companion.core.dry.DryModel;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.core.io.Lang;
import com.drtheory.companion.ui.CleanUpScreen;
import com.drtheory.companion.ui.CoreTokens;
import com.drtheory.companion.ui.SharedTable;
import com.drtheory.companion.ui.SharedTable.Align;
import com.drtheory.companion.ui.SharedTable.Column;
import com.drtheory.companion.ui.SharedTable.Row;
import com.drtheory.companion.ui.SharedTable.Width;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.LongSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * The Dry screen as a SCREEN contribution, drawn by the UI host: how long you have gone without a drop. The list selects the loot group; the detail lists the selected group's rows with the kills (or
 * rolls) since the last drop, the drops seen and when the last one was. The counters are the current character's
 * ({@link DryLive}). "Reset group" and "Reset all" start again after a second click within four seconds.
 */
final class DryScreen implements UiInput {

    static final Id ID = Id.of("dry", "window");

    private static final int LIST_W = 200, ROW_H = 24, TABLE_ROW_H = 14;
    private static final SharedTable.Style TABLE_STYLE =
            new SharedTable.Style(CoreTokens.VALUE, CoreTokens.MUTED, CoreTokens.MUTED, CoreTokens.MUTED);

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
        UiNode detail = detail(d);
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
        String key = "detail" + selected;
        if (d == null)
            return new UiNode.Scroll(key, line(Lang.get("drtcompanion.dryScreen.joinAServerThe"), CoreTokens.FAINT));
        if (seeding.getAsBoolean())
            return new UiNode.Scroll(
                    key, line(Lang.get("drtcompanion.dryScreen.readingYourHistory"), CoreTokens.FAINT));

        long now = clock.getAsLong();
        List<Row> rows = d.rows().stream().map(r -> tableRow(r, now)).toList();
        return new SharedTable(
                        List.of(
                                new Column("", Align.LEFT, Width.FLEX, 1, false),
                                new Column(
                                        Lang.get("drtcompanion.dryScreen.dry"), Align.RIGHT, Width.CONTENT, 104, true),
                                new Column(
                                        Lang.get("drtcompanion.dryScreen.drops"),
                                        Align.RIGHT,
                                        Width.CONTENT,
                                        104,
                                        true),
                                new Column(
                                        Lang.get("drtcompanion.dryScreen.lastDrop"),
                                        Align.RIGHT,
                                        Width.CONTENT,
                                        120,
                                        true)),
                        rows,
                        TABLE_ROW_H,
                        TABLE_STYLE,
                        List.of(section().about()))
                .node(key);
    }

    private static Row tableRow(DryView.Row row, long now) {
        return new Row(
                false,
                List.of(
                        row.label(),
                        DryView.number(row.dry()),
                        DryView.number(row.drops()),
                        DryView.ago(now, row.last())),
                Map.of(
                        1, row.dry() > 0 ? CoreTokens.VALUE : CoreTokens.MUTED,
                        2, CoreTokens.MUTED,
                        3, row.last() > 0 ? CoreTokens.VALUE : CoreTokens.MUTED));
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
