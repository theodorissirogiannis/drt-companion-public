package com.drtheory.companion.feature.combat;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.api.v0.ui.UiContribution;
import com.drtheory.companion.api.v0.ui.UiInput;
import com.drtheory.companion.api.v0.ui.UiNode;
import com.drtheory.companion.api.v0.ui.UiScreenModel;
import com.drtheory.companion.core.combat.CombatStore;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.core.io.DataDirs;
import com.drtheory.companion.core.io.DataLayout;
import com.drtheory.companion.core.io.Lang;
import com.drtheory.companion.core.text.ByteSize;
import com.drtheory.companion.ui.CleanUpScreen;
import com.drtheory.companion.ui.CoreTokens;
import com.drtheory.companion.ui.ListScreenParts.TwoClick;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.LongConsumer;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * The Combat screen as a SCREEN contribution, drawn by the UI host: the play sessions newest first, each with its PvE
 * total, its boss fights and its PvP fights, and the selected record's details (damage, the effects' estimates, procs, potion
 * healing, per opponent). Data: drt-companion/combat.jsonl, read again each time the screen is opened. "Delete" and "Delete
 * session" ask for a second click within four seconds.
 */
final class CombatScreen implements UiInput {

    static final Id ID = Id.of("combat", "window");

    /** The height of one detail line, of a list row and the width of the list. */
    static final int LINE_H = 10, ROW_H = 24, LIST_W = 200;

    /** The list is read again after this long, so a clean-up window's deletions show when it closes. */
    static final long REFRESH_MS = 3000L;

    /** What the screen shows: the rows of the list and the size of the file. */
    record Loaded(List<CombatView.Item> items, String size) {}

    private final LongSupplier clock;
    private final Supplier<Loaded> loader;
    private final Consumer<String> deleteRecord;
    private final LongConsumer deleteSession;
    private final Runnable cleanUp;
    private final TwoClick confirm;
    private @Nullable Loaded loaded;
    private long loadedAt;
    private int selected;

    CombatScreen(
            LongSupplier clock,
            Supplier<Loaded> loader,
            Consumer<String> deleteRecord,
            LongConsumer deleteSession,
            Runnable cleanUp) {
        this.clock = clock;
        this.loader = loader;
        this.deleteRecord = deleteRecord;
        this.deleteSession = deleteSession;
        this.cleanUp = cleanUp;
        this.confirm = new TwoClick(clock);
    }

    /** The screen of the running game. */
    static CombatScreen running() {
        return new CombatScreen(
                System::currentTimeMillis,
                () -> {
                    File base = DataDirs.of(DataLayout.COMBAT);
                    if (base == null) return new Loaded(List.of(), "");
                    return new Loaded(
                            CombatView.items(CombatStore.load(base)),
                            ByteSize.human(CombatStore.sizeOnDisk(base))
                                    + Lang.get("drtcompanion.combatScreen.onDisk"));
                },
                id -> {
                    File base = DataDirs.of(DataLayout.COMBAT);
                    if (base == null) return;
                    CombatStore.delete(base, id);
                    CombatStore.await();
                },
                session -> {
                    File base = DataDirs.of(DataLayout.COMBAT);
                    if (base == null) return;
                    CombatStore.deleteSession(base, session);
                    CombatStore.await();
                },
                () -> {
                    Minecraft mc = Minecraft.getInstance();
                    mc.gui.setScreen(new CleanUpScreen(mc.gui.screen(), new CombatCleanUp(() -> {})));
                });
    }

    /** Registers the screen's contribution. */
    static void register(ModuleContext ctx) {
        CombatScreen s = running();
        ctx.ui().contribute(UiContribution.screen(ID, 0, s::model, s).asFullWindow());
    }

    private Loaded data() {
        Loaded l = loaded;
        if (l == null || clock.getAsLong() - loadedAt > REFRESH_MS) {
            l = loader.get();
            loaded = l;
            loadedAt = clock.getAsLong();
            selected = Math.min(selected, Math.max(0, l.items().size() - 1));
        }
        return l;
    }

    private void reload() {
        loaded = null;
    }

    private CombatView.@Nullable Item sel() {
        List<CombatView.Item> items = data().items();
        return items.isEmpty() ? null : items.get(Math.min(selected, items.size() - 1));
    }

    UiScreenModel model() {
        Loaded d = data();
        CombatView.Item s = sel();
        boolean record = s != null && !s.header();
        List<UiNode.ListView.Row> rows = new ArrayList<>();
        for (int i = 0; i < d.items().size(); i++) rows.add(row(i, d.items().get(i)));
        UiNode list = d.items().isEmpty()
                ? line(Lang.get("drtcompanion.combatScreen.noCombatYetFight"), CoreTokens.FAINT)
                : new UiNode.ListView("items", rows, selected, ROW_H);
        List<UiNode.Button> footer = new ArrayList<>();
        footer.add(new UiNode.Button("clean_up", Component.literal(Lang.get("drtcompanion.combatScreen.cleanUp")))
                .withTooltip(Component.literal(Lang.get("drtcompanion.combatScreen.sizeOnDiskDelete"))));
        if (s != null)
            footer.add(new UiNode.Button(
                            "delete_session",
                            Component.literal(
                                    confirm.armedFor("session" + s.session())
                                            ? Lang.get("drtcompanion.combatScreen.confirm")
                                            : Lang.get("drtcompanion.combatScreen.deleteSession")))
                    .withTooltip(Component.literal(Lang.get("drtcompanion.combatScreen.deletesEveryRecordOf"))));
        if (record)
            footer.add(new UiNode.Button(
                    "delete",
                    Component.literal(
                            confirm.armedFor(s.record().id)
                                    ? Lang.get("drtcompanion.combatScreen.confirm")
                                    : Lang.get("drtcompanion.combatScreen.delete"))));
        footer.add(
                new UiNode.Button(UiScreenModel.CLOSE, Component.literal(Lang.get("drtcompanion.combatScreen.close"))));
        return new UiScreenModel(
                Component.translatable("drtcompanion.tab.combat")
                        .append(Component.literal(d.size().isEmpty() ? "" : "  " + d.size())),
                List.of(),
                null,
                "combat",
                new UiNode.Split(list, LIST_W, detail(s)),
                footer);
    }

    private static UiNode.ListView.Row row(int i, CombatView.Item it) {
        String indent = it.header() ? "" : "  ";
        return new UiNode.ListView.Row(
                "item:" + i,
                new UiNode.Grid(
                        1,
                        List.of(
                                line(indent + it.title(), CoreTokens.VALUE),
                                line(indent + it.sub(), CoreTokens.MUTED))));
    }

    private static UiNode line(String text, ColourToken token) {
        Component c = Component.literal(text);
        return new UiNode.Line(() -> c, Component::empty, token, null);
    }

    private UiNode detail(CombatView.@Nullable Item s) {
        if (s == null || s.header())
            return line(Lang.get("drtcompanion.combatScreen.pickARecordPve"), CoreTokens.FAINT);
        List<String[]> lines = CombatView.details(s.record());
        return new UiNode.Scroll(
                "detail" + selected,
                new UiNode.Canvas(
                        "details",
                        UiNode.Canvas.FILL,
                        detailHeight(lines),
                        (p, w, h, pt) ->
                                draw(p, w, DetailColumns.layout(t -> p.width(Component.literal(t)), lines, w - 2))));
    }

    /**
     * What the full-window frame, the list and the pane's chrome take from the screen's width, with room to spare: the height is
     * counted at the screen's width less this. A Canvas has a fixed height, so a narrower guess only leaves blank room at the end.
     */
    private static final int PANE_SLACK = 20 + LIST_W + 40;

    /** The narrowest pane width the height assumes when the screen's width is unknown (tests). */
    private static final int MIN_PANE_W = 120;

    private static int paneWidth(Minecraft mc) {
        return mc.getWindow() == null
                ? MIN_PANE_W
                : Math.max(MIN_PANE_W, mc.getWindow().getGuiScaledWidth() - PANE_SLACK);
    }

    private static int detailHeight(List<String[]> lines) {
        Minecraft mc = Minecraft.getInstance();
        int rows = mc == null || mc.font == null
                ? lines.size()
                : DetailColumns.layout(mc.font::width, lines, paneWidth(mc)).size();
        return rows * LINE_H + 4;
    }

    private static final Component BAR = Component.literal("|");

    /** The label of each line at the left; the value columns at the pane's right edge, the last touching it. */
    private static void draw(Painter p, int w, List<DetailColumns.Row> rows) {
        int y = 0;
        for (DetailColumns.Row r : rows) {
            if (!r.label().isEmpty()) p.text(Component.literal(r.label()), 0, y, CoreTokens.VALUE);
            for (DetailColumns.Cell c : r.cells()) {
                Component v = Component.literal(c.text());
                p.text(v, c.right() - p.width(v), y, CoreTokens.VALUE);
            }
            for (int x : r.dividers()) p.text(BAR, x - p.width(BAR) / 2, y, CoreTokens.FAINT);
            y += LINE_H;
        }
    }

    @Override
    public boolean click(String key, double x, double y, int button) {
        if (key.startsWith("item:")) {
            selected = Integer.parseInt(key.substring(5));
            confirm.clear();
            return true;
        }
        CombatView.Item s = sel();
        switch (key) {
            case "clean_up" -> cleanUp.run();
            case "delete_session" -> {
                if (s != null && confirm.confirm("session" + s.session())) {
                    deleteSession.accept(s.session());
                    reload();
                    selected = 0;
                }
            }
            case "delete" -> {
                if (s != null && !s.header() && confirm.confirm(s.record().id)) {
                    deleteRecord.accept(s.record().id);
                    reload();
                }
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    /** The list is read again the next time the screen opens (after the clean-up window, too). */
    @Override
    public void closed() {
        reload();
        confirm.clear();
    }
}
