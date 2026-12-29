package com.drtheory.companion.feature.orbing;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.api.v0.ServiceRef;
import com.drtheory.companion.api.v0.ui.CanvasDraw;
import com.drtheory.companion.api.v0.ui.UiContribution;
import com.drtheory.companion.api.v0.ui.UiInput;
import com.drtheory.companion.api.v0.ui.UiNode;
import com.drtheory.companion.api.v0.ui.UiScreenModel;
import com.drtheory.companion.core.domain.orbing.BonusRules;
import com.drtheory.companion.core.domain.upgrade.UpgradeAttempt;
import com.drtheory.companion.core.domain.upgrade.UpgradeLog;
import com.drtheory.companion.core.domain.upgrade.UpgradeStats;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.core.io.Lang;
import com.drtheory.companion.core.text.Stamp;
import com.drtheory.companion.core.wipe.ArchiveView;
import com.drtheory.companion.core.wipe.Kind;
import com.drtheory.companion.core.wipe.StatsScope;
import com.drtheory.companion.core.wipe.Wipe;
import com.drtheory.companion.core.wipe.WipeRows;
import com.drtheory.companion.platform.item.ItemSnbt;
import com.drtheory.companion.platform.run.UpgradeHistory;
import com.drtheory.companion.platform.session.Session;
import com.drtheory.companion.ui.CleanUpScreen;
import com.drtheory.companion.ui.CoreTokens;
import com.drtheory.companion.ui.FitText;
import com.drtheory.companion.ui.ListScreenParts;
import com.drtheory.companion.ui.ListScreenParts.TwoClick;
import com.drtheory.companion.ui.ListScreenParts.WipeWatch;
import com.drtheory.companion.ui.SharedTable;
import com.drtheory.companion.ui.SharedTable.Align;
import com.drtheory.companion.ui.SharedTable.Column;
import com.drtheory.companion.ui.SharedTable.Row;
import com.drtheory.companion.ui.SharedTable.Width;
import com.mojang.blaze3d.platform.InputConstants;
import java.io.File;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * The Orbing screen shows orb odds, statistics and runs, including read-only Chaos loss rows.
 * Live and archived upgrade records remain in capture's shared storage.
 */
final class OrbingScreen implements UiInput {

    static final Id ID = Id.of("orbing", "screen");

    static final int ROW_H = 24, LIST_W = 200;
    private static final int TABLE_ROW_H = 14;
    private static final SharedTable.Style TABLE_STYLE =
            new SharedTable.Style(CoreTokens.VALUE, CoreTokens.MUTED, CoreTokens.VALUE, CoreTokens.FAINT);
    private static final String RENAME_KEY = "rename_field", TAB = "tab:";

    /** What the screen reads and changes. */
    interface Store {
        /** The live and archived runs (and lost items) and the statistics that count (all wipes, or the live ones only). */
        Loaded load();

        void delete(long t);

        void rename(long t, String name);
    }

    /** One read of the log. */
    record Loaded(OrbStats stats, WipeRows<OrbLog.Run> view, UpgradeStats upgrades) {}

    private final Store store;
    private final Runnable cleanUp;
    private final TwoClick confirm;
    private final WipeWatch watch = new WipeWatch();
    private Loaded data = new Loaded(
            new OrbStats(List.of()), new WipeRows<>(List.of(), List.of(), w -> List.of()), new UpgradeStats(List.of()));
    private boolean loaded;
    private OrbPage page = OrbPage.RUNS;
    private int selected;
    private boolean renaming;
    private String renameText = "";

    OrbingScreen(LongSupplier clock, Store store, Runnable cleanUp) {
        this.store = store;
        this.cleanUp = cleanUp;
        this.confirm = new TwoClick(clock);
    }

    /** The screen of the running game. */
    static OrbingScreen running(ServiceRef<UpgradeHistory> upgrades) {
        return new OrbingScreen(System::currentTimeMillis, new LogStore(upgrades), () -> {
            Minecraft mc = Minecraft.getInstance();
            mc.gui.setScreen(new CleanUpScreen(mc.gui.screen(), OrbLog.cleanUp()));
        });
    }

    /** Registers the screen's contribution. */
    static void register(ModuleContext ctx) {
        OrbingScreen s = running(ctx.services().ref(UpgradeHistory.class));
        ctx.ui().contribute(UiContribution.screen(ID, 0, s::model, s));
    }

    // ------------------------------------------------------------------ data

    private WipeRows<OrbLog.Run> view() {
        if (!loaded || watch.changed()) {
            data = store.load();
            loaded = true;
            clamp();
        }
        return data.view();
    }

    private void clamp() {
        selected = Math.max(0, Math.min(selected, data.view().size() - 1));
    }

    private WipeRows.@Nullable Row<OrbLog.Run> row() {
        WipeRows<OrbLog.Run> v = view();
        return v.size() == 0 ? null : v.rows().get(Math.min(selected, v.size() - 1));
    }

    /** The selected run; null on a group row or an empty list. */
    private OrbLog.@Nullable Run sel() {
        WipeRows.Row<OrbLog.Run> r = row();
        return r == null ? null : r.item();
    }

    /** Only live runs can be deleted or renamed; an archived one is read-only. */
    private boolean editable() {
        WipeRows.Row<OrbLog.Run> r = row();
        return page == OrbPage.RUNS
                && r != null
                && !r.isGroup()
                && !r.archived()
                && !r.item().isLoss();
    }

    // ------------------------------------------------------------------ model

    UiScreenModel model() {
        WipeRows<OrbLog.Run> v = view();
        List<UiScreenModel.Tab> tabs = new ArrayList<>();
        for (OrbPage p : OrbPage.values()) tabs.add(new UiScreenModel.Tab(TAB + p.name(), Component.literal(p.label)));
        UiNode body = switch (page) {
            case ODDS -> oddsBody();
            case STATS ->
                resultTable(
                                "Count",
                                OrbUpgradeRows.stats(data.upgrades()),
                                data.stats().header())
                        .node("stats");
            case RUNS -> runsBody(v);
        };
        return new UiScreenModel(
                Component.translatable("drtcompanion.tab.orbing"), tabs, TAB + page.name(), "orbing", body, footer());
    }

    /** The Chaos odds and both bonus-weight tables scroll together. */
    private static UiNode oddsBody() {
        List<UiNode> out = new ArrayList<>();
        out.add(resultTable("Odds", OrbUpgradeRows.odds(), List.of()).canvas("odds/chaos"));
        var tables = OrbUpgradeRows.weightTables(BonusRules.get());
        for (int i = 0; i < tables.size(); i++) weightTable(out, "odds/weights/" + i, tables.get(i));
        return new UiNode.Scroll("odds", new UiNode.Panel(null, out));
    }

    private static SharedTable resultTable(String valueHeader, List<String[]> source, List<String> intro) {
        List<Column> columns = List.of(
                new Column("Result", Align.LEFT, Width.FLEX, 1, false),
                new Column(valueHeader, Align.RIGHT, Width.CONTENT, 120, true));
        List<Row> rows = new ArrayList<>();
        for (String[] entry : source)
            rows.add(entry[1] == null ? Row.section(entry[0]) : Row.values(entry[0], entry[1]));
        return new SharedTable(columns, rows, TABLE_ROW_H, TABLE_STYLE, intro);
    }

    /** The kind columns and notes from the bonus rules, with stat names spanning a wider first column. */
    private static void weightTable(List<UiNode> out, String key, OrbUpgradeRows.WeightTable t) {
        List<Column> columns = new ArrayList<>();
        columns.add(new Column("Stat", Align.LEFT, Width.FLEX, 2, false));
        for (String kind : t.columns()) columns.add(new Column(kind, Align.RIGHT, Width.FLEX, 1, true));
        List<Row> rows = new ArrayList<>();
        for (OrbUpgradeRows.WeightTable.Row weight : t.rows()) {
            List<String> cells = new ArrayList<>();
            cells.add(weight.label());
            cells.addAll(weight.cells());
            rows.add(new Row(false, cells));
        }
        for (String note : t.notes()) rows.add(Row.section(note));
        out.add(new UiNode.Spacer(4));
        out.add(new SharedTable(columns, rows, TABLE_ROW_H, TABLE_STYLE, List.of("§l" + t.title())).canvas(key));
    }

    private UiNode runsBody(WipeRows<OrbLog.Run> v) {
        List<UiNode.ListView.Row> rows = new ArrayList<>();
        UiNode.ListView.Row busy = ListScreenParts.busyRow();
        if (busy != null) rows.add(busy);
        int offset = rows.size();
        for (int i = 0; i < v.size(); i++) rows.add(row(i, v.rows().get(i)));
        UiNode list = v.size() == 0
                ? line(Lang.get("drtcompanion.orbingScreen.markAnItemIn"), CoreTokens.FAINT)
                : new UiNode.ListView("runs", rows, selected + offset, ROW_H);
        return new UiNode.Split(list, LIST_W, detailPane());
    }

    private List<UiNode.Button> footer() {
        List<UiNode.Button> out = new ArrayList<>();
        if (renaming) {
            out.add(new UiNode.Button("save", Component.literal(Lang.get("drtcompanion.listScreen.save"))));
            out.add(new UiNode.Button("cancel", Component.literal(Lang.get("drtcompanion.listScreen.cancel"))));
            return out;
        }
        out.add(new UiNode.Button("clean_up", Component.literal(Lang.get("drtcompanion.orbingScreen.cleanUp"))));
        out.add(ListScreenParts.scopeButton());
        if (editable()) {
            out.add(new UiNode.Button("rename", Component.literal(Lang.get("drtcompanion.listScreen.rename"))));
            out.add(new UiNode.Button(
                    "delete",
                    Component.literal(
                            confirm.armedFor(String.valueOf(sel().t))
                                    ? Lang.get("drtcompanion.orbingScreen.confirm")
                                    : Lang.get("drtcompanion.orbingScreen.delete"))));
        }
        out.add(new UiNode.Button(UiScreenModel.CLOSE, Component.literal(Lang.get("drtcompanion.listScreen.close"))));
        return out;
    }

    private UiNode.ListView.Row row(int i, WipeRows.Row<OrbLog.Run> r) {
        String key = "row:" + i;
        if (r.isGroup()) {
            Wipe w = r.wipe();
            return ListScreenParts.groupRow(
                    key,
                    w.name(),
                    "up to " + w.date() + " · " + r.count() + Lang.get("drtcompanion.orbingScreen.runs"),
                    r.open());
        }
        OrbLog.Run run = r.item();
        Supplier<ItemStack> stack = lazyStack(run.snbt);
        return new UiNode.ListView.Row(
                key, new UiNode.Canvas(key, UiNode.Canvas.FILL, ROW_H, CanvasDraw.hover((p, w, h, pt, mx, my) -> {
                    ItemStack st = stack.get();
                    boolean icon = !st.isEmpty();
                    if (icon) {
                        p.stack(st, 3, 4);
                        if (mx >= 0 && mx < w && my >= 0 && my < h) p.stackTooltip(st, mx, my);
                    }
                    int x = icon ? 24 : 6;
                    String title = titleOf(run, st);
                    String sub = subOf(run);
                    p.text(Component.literal(FitText.cut(p, title, w - x - 4, 1F)), x, 3, CoreTokens.VALUE);
                    p.text(Component.literal(FitText.cut(p, sub, w - x - 4, 1F)), x, 13, CoreTokens.MUTED);
                })));
    }

    /** The decoded item of a stored tag, read once when first drawn (it needs the client's registries). */
    static Supplier<ItemStack> lazyStack(String snbt) {
        ItemStack[] cache = new ItemStack[1];
        return () -> {
            if (cache[0] == null) cache[0] = snbt.isEmpty() ? ItemStack.EMPTY : ItemSnbt.decode(snbt);
            return cache[0];
        };
    }

    private static String titleOf(OrbLog.Run run, ItemStack st) {
        if (run.isLoss())
            return OrbLossRows.title(run, st.isEmpty() ? "" : st.getHoverName().getString());
        return (run.success() ? "§a✔ §f" : "§c✘ §f") + OrbStats.runTitle(run);
    }

    private static String subOf(OrbLog.Run run) {
        if (run.isLoss()) return "§7" + Stamp.dateTime(run.t) + " §8· §c" + run.result;
        return "§7" + Stamp.dateTime(run.t) + " §8· §f" + run.used + " §7" + run.orbLabel();
    }

    private UiNode detailPane() {
        List<UiNode> out = new ArrayList<>();
        for (String s : data.stats().header()) out.add(line(s, CoreTokens.VALUE));
        out.add(new UiNode.Spacer(6));
        WipeRows.Row<OrbLog.Run> r = row();
        if (r != null && r.isGroup()) {
            Wipe w = r.wipe();
            out.add(line("§l" + w.name(), CoreTokens.VALUE));
            out.add(line(
                    Lang.get("drtcompanion.orbingScreen.archivedWipeUpTo") + w.date() + ", " + r.count()
                            + Lang.get("drtcompanion.orbingScreen.runsClickTheRow"),
                    CoreTokens.FAINT));
        } else if (r != null) {
            OrbLog.Run run = r.item();
            if (renaming) {
                out.add(line(Lang.get("drtcompanion.orbingScreen.name"), CoreTokens.MUTED));
                out.add(new UiNode.Field(RENAME_KEY, renameState()));
            }
            for (String[] l : run.isLoss() ? lossDetails(run) : data.stats().runDetails(run)) {
                Component left = Component.literal(l[0]);
                Component right = l[1] == null ? Component.empty() : Component.literal(l[1]);
                out.add(new UiNode.Line(() -> left, () -> right, CoreTokens.VALUE, CoreTokens.VALUE));
            }
            if (!run.isLoss()) {
                out.add(new UiNode.Spacer(4));
                out.add(line("§7" + OrbStats.oddsVsActual(run), CoreTokens.VALUE));
            }
        }
        return new UiNode.Scroll("detail:" + selected + renaming, new UiNode.Panel(null, out));
    }

    /** The details of a lost item as {label, value} rows. */
    private static List<String[]> lossDetails(OrbLog.Run run) {
        UpgradeAttempt a = run.loss;
        ItemStack st = lazyStack(run.snbt).get();
        List<String[]> out = new ArrayList<>();
        out.add(new String[] {
            "§c✘ " + (st.isEmpty() ? run.item : "§f" + st.getHoverName().getString()), null
        });
        out.add(new String[] {"§7When", "§f" + Stamp.dateTime(run.t)});
        out.add(new String[] {"§7Item", "§f" + OrbLossRows.meta(a)});
        out.add(new String[] {"§7Lost", "§c" + run.result});
        out.add(new String[] {"§8Lost items are read-only here: they feed the chaos table.", null});
        return out;
    }

    private UiNode.FieldState renameState() {
        return new UiNode.FieldState() {
            @Override
            public String text() {
                return renameText;
            }

            @Override
            public void set(String text) {
                renameText = text.length() > 48 ? text.substring(0, 48) : text;
            }
        };
    }

    private static UiNode line(String text, ColourToken token) {
        Component c = Component.literal(text);
        return new UiNode.Line(() -> c, Component::empty, token, null);
    }

    // ------------------------------------------------------------------ input

    private void select(int i) {
        WipeRows<OrbLog.Run> v = view();
        selected = i;
        renaming = false;
        confirm.clear();
        WipeRows.Row<OrbLog.Run> r = v.rows().get(i);
        if (r.isGroup()) {
            v.toggle(r.wipe().id());
            clamp();
        }
    }

    private void startRename() {
        if (!editable()) return;
        String n = sel().name;
        renaming = true;
        renameText = n == null ? "" : n;
    }

    private void saveRename() {
        if (editable()) store.rename(sel().t, renameText);
        renaming = false;
        loaded = false;
    }

    private void deleteRun() {
        if (!editable()) return;
        long t = sel().t;
        if (!confirm.confirm(String.valueOf(t))) return;
        store.delete(t);
        loaded = false;
    }

    @Override
    public boolean click(String key, double x, double y, int button) {
        if (key.startsWith(TAB)) {
            OrbPage p = OrbPage.valueOf(key.substring(TAB.length()));
            if (p != page) {
                page = p;
                renaming = false;
                confirm.clear();
            }
            return true;
        }
        if (key.startsWith("row:")) {
            int i = Integer.parseInt(key.substring(4));
            if (i < view().size()) select(i);
            return true;
        }
        switch (key) {
            case ListScreenParts.BUSY_KEY -> {}
            case ListScreenParts.SCOPE_KEY -> {
                StatsScope.toggle();
                loaded = false;
            }
            case "clean_up" -> cleanUp.run();
            case "rename" -> startRename();
            case "delete" -> deleteRun();
            case "save" -> saveRename();
            case "cancel" -> renaming = false;
            default -> {
                return false;
            }
        }
        return true;
    }

    /** Enter in the name field saves it. */
    @Override
    public boolean key(String key, int keyCode, int modifiers) {
        if (RENAME_KEY.equals(key)
                && (keyCode == InputConstants.KEY_RETURN || keyCode == InputConstants.KEY_NUMPADENTER)) {
            saveRename();
            return true;
        }
        return false;
    }

    /** The lists are read again the next time the screen opens (after the clean-up window, too). */
    @Override
    public void closed() {
        loaded = false;
        renaming = false;
        confirm.clear();
    }

    /** The runs and the lost-item rows of {@code attempts}, newest first. */
    static List<OrbLog.Run> withLosses(List<OrbLog.Run> runs, List<UpgradeAttempt> attempts) {
        List<OrbLog.Run> out = new ArrayList<>(runs);
        out.addAll(OrbLossRows.rows(attempts));
        out.sort(Comparator.comparingLong((OrbLog.Run r) -> r.t).reversed());
        return out;
    }

    // ------------------------------------------------------------------ the running game's store

    /** {@link OrbLog} behind the screen's {@link Store}. */
    private static final class LogStore implements Store {
        private final ServiceRef<UpgradeHistory> upgrades;

        LogStore(ServiceRef<UpgradeHistory> upgrades) {
            this.upgrades = upgrades;
        }

        /** The live runs and the archived wipes' groups; the statistics count the live runs, or every wipe's with "All wipes". */
        @Override
        public Loaded load() {
            File dir = Session.baseDir();
            List<OrbLog.Run> live = OrbLog.load();
            List<OrbLog.Run> counted = new ArrayList<>(live);
            if (StatsScope.allWipes()) counted.addAll(ArchiveView.all(dir, Kind.ORBING, f -> OrbLog.load(f.toPath())));
            List<UpgradeAttempt> liveUp = loadUpgrades();
            List<UpgradeAttempt> countedUp = new ArrayList<>(liveUp);
            if (StatsScope.allWipes())
                countedUp.addAll(ArchiveView.all(dir, Kind.UPGRADES, f -> UpgradeLog.load(f.toPath())));
            return new Loaded(
                    new OrbStats(counted),
                    new WipeRows<>(
                            withLosses(new OrbStats(live).runsNewestFirst(), liveUp),
                            ArchiveView.groups(dir, Kind.ORBING),
                            w -> withLosses(
                                    new OrbStats(OrbLog.load(ArchiveView.file(dir, w.id(), Kind.ORBING.file())
                                                    .toPath()))
                                            .runsNewestFirst(),
                                    UpgradeLog.load(ArchiveView.file(dir, w.id(), Kind.UPGRADES.file())
                                            .toPath()))),
                    new UpgradeStats(countedUp));
        }

        /** The live wipe's upgrade attempts (capture's {@link UpgradeHistory}); none while nothing provides it or before the data folder is known. */
        private List<UpgradeAttempt> loadUpgrades() {
            UpgradeHistory history = upgrades.find();
            return history == null ? List.of() : history.attempts();
        }

        @Override
        public void delete(long t) {
            OrbLog.deleteRun(t);
        }

        @Override
        public void rename(long t, String name) {
            OrbLog.renameRun(t, name);
        }
    }
}
