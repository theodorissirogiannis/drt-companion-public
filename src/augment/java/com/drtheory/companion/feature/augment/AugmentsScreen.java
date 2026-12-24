package com.drtheory.companion.feature.augment;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.api.v0.ui.UiContribution;
import com.drtheory.companion.api.v0.ui.UiInput;
import com.drtheory.companion.api.v0.ui.UiNode;
import com.drtheory.companion.api.v0.ui.UiScreenModel;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.core.io.DataDirs;
import com.drtheory.companion.core.io.DataLayout;
import com.drtheory.companion.core.io.Failures;
import com.drtheory.companion.core.io.Lang;
import com.drtheory.companion.core.text.Stamp;
import com.drtheory.companion.core.wipe.ArchiveView;
import com.drtheory.companion.core.wipe.Kind;
import com.drtheory.companion.core.wipe.StatsScope;
import com.drtheory.companion.core.wipe.Wipe;
import com.drtheory.companion.core.wipe.WipeRows;
import com.drtheory.companion.ui.CleanUpScreen;
import com.drtheory.companion.ui.CoreTokens;
import com.drtheory.companion.ui.ListScreenParts;
import com.drtheory.companion.ui.ListScreenParts.TwoClick;
import com.drtheory.companion.ui.ListScreenParts.WipeWatch;
import com.mojang.blaze3d.platform.InputConstants;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.LongSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * The Augments screen as a SCREEN contribution, drawn by the UI host, in three parts picked with the tabs at its top:
 * <ul>
 * <li>Odds: the smith's odds box (the same rows) for the last item seen in a smith, with the adjustable reroll cost.</li>
 * <li>Statistics: what augmenting has cost and rolled, from drt-companion/augments.jsonl. Left: totals (rolls, gems) and the
 * rarity of every augment. Right: roll combinations grouped.</li>
 * <li>Runs: every augment run with its details; Delete and Rename live here.</li>
 * </ul>
 * The log is read off the client thread; the screen shows that until the first read ends. The lists are read again when an
 * archive or restore ends, after a delete or rename, when the scope changes and when the screen opens.
 */
final class AugmentsScreen implements UiInput {

    static final Id ID = Id.of("augment", "screen");

    static final int ROW_H = 24, LIST_W = 200;
    private static final String RENAME_KEY = "rename_field", COST_KEY = "cost_field", TAB = "tab:";

    /** The part last open, kept while switching between the DRT window's tabs (the screen lives as long as the game). */
    private @Nullable AugmentPage remembered;

    /** One read of the log. */
    record Loaded(AugmentStats stats, WipeRows<AugmentLog.Run> view) {
        static Loaded empty() {
            return new Loaded(
                    new AugmentStats(List.of(), List.of()), new WipeRows<>(List.of(), List.of(), w -> List.of()));
        }
    }

    /** The Odds page's content: the last item seen in a smith and its rows. */
    record Odds(@Nullable String item, int bonusStats, boolean mythic, List<String[]> rows, long cost) {}

    /** What the screen reads and changes. */
    interface Store {
        /** Reads the log off the client thread; an unreadable log gives an empty history. */
        CompletableFuture<Loaded> load(boolean allWipes);

        void delete(long t);

        void rename(long t, String name);

        Odds odds();

        void setCost(int gems);

        /** Whether an item has been seen in a smith this session (the Odds page is the default then). */
        default boolean itemSeen() {
            return odds().item() != null;
        }
    }

    private final Store store;
    private final Runnable cleanUp;
    private final TwoClick confirm;
    private final WipeWatch watch = new WipeWatch();
    private @Nullable Loaded data;
    private boolean requested;
    private int loadGen;
    private @Nullable AugmentPage page;
    private int selected;
    private boolean renaming;
    private String renameText = "";
    private String costText = "";

    AugmentsScreen(LongSupplier clock, Store store, Runnable cleanUp) {
        this.store = store;
        this.cleanUp = cleanUp;
        this.confirm = new TwoClick(clock);
    }

    /** The screen of the running game. */
    static AugmentsScreen running() {
        return new AugmentsScreen(System::currentTimeMillis, new LogStore(), () -> {
            Minecraft mc = Minecraft.getInstance();
            mc.gui.setScreen(new CleanUpScreen(mc.gui.screen(), AugmentLog.cleanUp()));
        });
    }

    /** Registers the screen's contribution. */
    static void register(ModuleContext ctx) {
        AugmentsScreen s = running();
        ctx.ui().contribute(UiContribution.screen(ID, 0, s::model, s));
    }

    // ------------------------------------------------------------------ data

    /** Starts a read of the log when none is current; a stale answer (an older generation) is dropped. */
    private void ensureLoaded() {
        if (requested && !watch.changed()) return;
        requested = true;
        int gen = ++loadGen;
        store.load(StatsScope.allWipes()).whenComplete((d, err) -> {
            if (gen != loadGen) return;
            if (err != null) Failures.skipped("AugmentsScreen.load", err);
            apply(d == null ? Loaded.empty() : d);
        });
    }

    private void apply(Loaded d) {
        data = d;
        if (page == null) {
            page = remembered != null
                    ? remembered
                    : AugmentPage.defaultFor(store.itemSeen(), d.stats().rolls() > 0);
            costText = String.valueOf(store.odds().cost());
        }
        selected = Math.max(0, Math.min(selected, d.view().size() - 1));
    }

    private void reload() {
        requested = false;
    }

    private @Nullable WipeRows<AugmentLog.Run> view() {
        return data == null ? null : data.view();
    }

    private WipeRows.@Nullable Row<AugmentLog.Run> row() {
        WipeRows<AugmentLog.Run> v = view();
        return v == null || v.size() == 0 ? null : v.rows().get(Math.min(selected, v.size() - 1));
    }

    /** The selected run; null on a group row or an empty list. */
    private AugmentLog.@Nullable Run sel() {
        WipeRows.Row<AugmentLog.Run> r = row();
        return r == null ? null : r.item();
    }

    /** Only live runs can be deleted or renamed; an archived one is read-only. */
    private boolean editable() {
        WipeRows.Row<AugmentLog.Run> r = row();
        return page == AugmentPage.RUNS && r != null && !r.isGroup() && !r.archived();
    }

    // ------------------------------------------------------------------ model

    UiScreenModel model() {
        ensureLoaded();
        List<UiScreenModel.Tab> tabs = new ArrayList<>();
        for (AugmentPage p : AugmentPage.values())
            tabs.add(new UiScreenModel.Tab(TAB + p.name(), Component.literal(p.label)));
        UiNode body = data == null || page == null
                ? line(Lang.get("drtcompanion.augmentsScreen.loadingTheAugmentHistory"), CoreTokens.FAINT)
                : switch (page) {
                    case ODDS -> oddsBody();
                    case STATS -> statsBody();
                    case RUNS -> runsBody();
                };
        return new UiScreenModel(
                Component.translatable("drtcompanion.tab.augments"),
                tabs,
                page == null ? null : TAB + page.name(),
                "augments",
                body,
                footer());
    }

    private List<UiNode.Button> footer() {
        List<UiNode.Button> out = new ArrayList<>();
        if (renaming) {
            out.add(new UiNode.Button("save", Component.literal(Lang.get("drtcompanion.listScreen.save"))));
            out.add(new UiNode.Button("cancel", Component.literal(Lang.get("drtcompanion.listScreen.cancel"))));
            return out;
        }
        out.add(new UiNode.Button("clean_up", Component.literal(Lang.get("drtcompanion.augmentsScreen.cleanUp"))));
        out.add(ListScreenParts.scopeButton());
        if (editable()) {
            out.add(new UiNode.Button("rename", Component.literal(Lang.get("drtcompanion.listScreen.rename"))));
            out.add(new UiNode.Button(
                    "delete",
                    Component.literal(
                            confirm.armedFor(String.valueOf(sel().t))
                                    ? Lang.get("drtcompanion.augmentsScreen.confirm")
                                    : Lang.get("drtcompanion.augmentsScreen.delete"))));
        }
        out.add(new UiNode.Button(UiScreenModel.CLOSE, Component.literal(Lang.get("drtcompanion.listScreen.close"))));
        return out;
    }

    private UiNode oddsBody() {
        Odds o = store.odds();
        List<UiNode> out = new ArrayList<>();
        String itemLine = o.item() == null
                ? Lang.get("drtcompanion.augmentsScreen.noItemSeenYet")
                : Lang.get("drtcompanion.augmentsScreen.item") + o.item() + " §8· §7" + o.bonusStats()
                        + Lang.get("drtcompanion.augmentsScreen.bonusStats")
                        + (o.mythic() ? Lang.get("drtcompanion.augmentsScreen.mythic") : "");
        out.add(line(itemLine, CoreTokens.VALUE));
        out.add(line(Lang.get("drtcompanion.augmentsScreen.rerollCostGemsPer"), CoreTokens.VALUE));
        out.add(new UiNode.Field(COST_KEY, costState()));
        out.add(line(Lang.get("drtcompanion.augmentsScreen.digits0HidesGems"), CoreTokens.FAINT));
        if (o.item() == null)
            out.add(line(Lang.get("drtcompanion.augmentsScreen.openTheArmorsmithOr"), CoreTokens.FAINT));
        for (String[] r : o.rows()) {
            Component left = Component.literal(r[0]);
            Component right = r[1] == null ? Component.empty() : Component.literal(r[1]);
            out.add(new UiNode.Line(() -> left, () -> right, CoreTokens.VALUE, CoreTokens.VALUE));
        }
        return new UiNode.Scroll("odds", new UiNode.Panel(null, out));
    }

    private UiNode statsBody() {
        AugmentStats stats = data.stats();
        if (stats.rolls() == 0)
            return line(Lang.get("drtcompanion.augmentsScreen.noAugmentsYetOpen"), CoreTokens.FAINT);
        return new UiNode.Split(
                new UiNode.Scroll("summary", linesCanvas("summary", stats.summary())),
                LIST_W,
                new UiNode.Scroll("stats", linesCanvas("stats", stats.details())));
    }

    private UiNode runsBody() {
        WipeRows<AugmentLog.Run> v = data.view();
        if (v.size() == 0) return line(Lang.get("drtcompanion.augmentsScreen.noAugmentRunsYet"), CoreTokens.FAINT);
        List<UiNode.ListView.Row> rows = new ArrayList<>();
        UiNode.ListView.Row busy = ListScreenParts.busyRow();
        if (busy != null) rows.add(busy);
        int offset = rows.size();
        for (int i = 0; i < v.size(); i++) rows.add(row(i, v.rows().get(i)));
        return new UiNode.Split(new UiNode.ListView("runs", rows, selected + offset, ROW_H), LIST_W, detailPane());
    }

    private UiNode.ListView.Row row(int i, WipeRows.Row<AugmentLog.Run> r) {
        String key = "row:" + i;
        if (r.isGroup()) {
            Wipe w = r.wipe();
            return ListScreenParts.groupRow(
                    key,
                    w.name(),
                    "up to " + w.date() + " · " + r.count() + Lang.get("drtcompanion.augmentsScreen.rows"),
                    r.open());
        }
        AugmentLog.Run run = r.item();
        boolean ok = run.result != null && run.result.startsWith(Lang.get("drtcompanion.augmentsScreen.targets"));
        Component title = Component.literal((ok ? "§a✔ §f" : "§c✘ §f") + AugmentStats.runTitle(run));
        Component sub = Component.literal("§7" + Stamp.dateTime(run.t) + " §8· §7" + run.rolls
                + Lang.get("drtcompanion.augmentsScreen.rolls") + String.format("%,d", run.gems) + "g");
        return new UiNode.ListView.Row(
                key,
                new UiNode.Grid(
                        1,
                        List.of(
                                new UiNode.Line(() -> title, Component::empty, CoreTokens.VALUE, null),
                                new UiNode.Line(() -> sub, Component::empty, CoreTokens.MUTED, null))));
    }

    private UiNode detailPane() {
        WipeRows.Row<AugmentLog.Run> r = row();
        if (r.isGroup()) {
            Wipe w = r.wipe();
            return new UiNode.Grid(
                    1,
                    List.of(
                            line("§l" + w.name(), CoreTokens.VALUE),
                            line(
                                    Lang.get("drtcompanion.augmentsScreen.archivedWipeUpTo")
                                            + w.date()
                                            + Lang.get("drtcompanion.augmentsScreen.clickTheRowTo"),
                                    CoreTokens.FAINT)));
        }
        UiNode canvas = linesCanvas("detail", data.stats().runDetails(r.item()));
        UiNode body = canvas;
        if (renaming)
            body = new UiNode.Panel(
                    null,
                    List.of(
                            line(Lang.get("drtcompanion.augmentsScreen.name"), CoreTokens.MUTED),
                            new UiNode.Field(RENAME_KEY, renameState()),
                            canvas));
        return new UiNode.Scroll("detail:" + selected + renaming, body);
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

    /** The reroll cost: digits only; a number sets the cost of the item last seen in the smith. */
    private UiNode.FieldState costState() {
        return new UiNode.FieldState() {
            @Override
            public String text() {
                return costText;
            }

            @Override
            public void set(String text) {
                String digits = text.replaceAll("\\D", "");
                costText = digits.length() > 7 ? digits.substring(0, 7) : digits;
                if (!costText.isEmpty()) store.setCost(Integer.parseInt(costText));
            }
        };
    }

    private static UiNode line(String text, ColourToken token) {
        Component c = Component.literal(text);
        return new UiNode.Line(() -> c, Component::empty, token, null);
    }

    // ------------------------------------------------------------------ lines

    private static int heightOf(List<AugmentStats.Line> lines) {
        int h = 4;
        for (AugmentStats.Line l : lines) h += l.heading ? 12 : 10;
        return h;
    }

    private static UiNode.Canvas linesCanvas(String key, List<AugmentStats.Line> lines) {
        return new UiNode.Canvas(key, UiNode.Canvas.FILL, heightOf(lines), (p, w, h, pt) -> {
            int y = 2;
            for (AugmentStats.Line l : lines) y = drawLine(p, l, 4, y, w - 8);
        });
    }

    /** The text cut to {@code w} pixels with an ellipsis. */
    private static String cut(Painter p, String s, int w) {
        if (p.width(Component.literal(s)) <= w) return s;
        String t = s;
        while (t.length() > 1 && p.width(Component.literal(t + "…")) > w) t = t.substring(0, t.length() - 1);
        return t + "…";
    }

    /** One line: a heading, a text row, or a labelled bar (fraction and value). Returns the next y. */
    static int drawLine(Painter p, AugmentStats.Line l, int x, int y, int w) {
        if (l.heading) {
            p.text(Component.literal(cut(p, "§l" + l.label, w)), x, y + 2, CoreTokens.FAINT);
            return y + 12;
        }
        int valW = l.value == null ? 0 : p.width(Component.literal(l.value)) + 8;
        if (l.fraction < 0) {
            p.text(Component.literal(cut(p, l.label, w - valW)), x, y, CoreTokens.VALUE);
            if (l.value != null) p.text(Component.literal(l.value), x + w - valW + 8, y, CoreTokens.VALUE);
            return y + 10;
        }
        int bw = Math.max(30, w / 3), bx = x + w - bw;
        p.text(Component.literal(cut(p, l.label, w - bw - 8 - (valW == 0 ? 0 : valW - 8))), x, y + 1, CoreTokens.VALUE);
        p.fill(bx, y + 1, bw, 7, CoreTokens.SCRIM_50);
        p.fill(bx, y + 1, Math.round(bw * Math.min(1F, l.fraction)), 7, AugmentTokens.data(l.colour));
        if (l.value != null) p.text(Component.literal(l.value), bx - 4 - (valW - 8), y + 1, CoreTokens.MUTED);
        return y + 10;
    }

    // ------------------------------------------------------------------ input

    private void setPage(AugmentPage p) {
        page = remembered = p;
        renaming = false;
        confirm.clear();
        costText = String.valueOf(store.odds().cost());
    }

    private void select(int i) {
        WipeRows<AugmentLog.Run> v = view();
        selected = i;
        renaming = false;
        confirm.clear();
        WipeRows.Row<AugmentLog.Run> r = v.rows().get(i);
        if (r.isGroup()) {
            v.toggle(r.wipe().id());
            selected = Math.max(0, Math.min(selected, v.size() - 1));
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
        reload();
    }

    private void deleteRun() {
        if (!editable()) return;
        long t = sel().t;
        if (!confirm.confirm(String.valueOf(t))) return;
        store.delete(t);
        reload();
    }

    @Override
    public boolean click(String key, double x, double y, int button) {
        if (key.startsWith(TAB)) {
            AugmentPage p = AugmentPage.valueOf(key.substring(TAB.length()));
            if (p != page) setPage(p);
            return true;
        }
        if (key.startsWith("row:")) {
            int i = Integer.parseInt(key.substring(4));
            if (view() != null && i < view().size()) select(i);
            return true;
        }
        switch (key) {
            case ListScreenParts.BUSY_KEY -> {}
            case ListScreenParts.SCOPE_KEY -> {
                StatsScope.toggle();
                reload();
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

    /** The log is read again the next time the screen opens (after the clean-up window, too); an answer still on its way is dropped. */
    @Override
    public void closed() {
        loadGen++;
        requested = false;
        page = null;
        renaming = false;
        confirm.clear();
    }

    // ------------------------------------------------------------------ the running game's store

    /** {@link AugmentLog} and {@link AugmentModule} behind the screen's {@link Store}. */
    private static final class LogStore implements Store {
        @Override
        @SuppressWarnings("unchecked")
        public CompletableFuture<Loaded> load(boolean allWipes) {
            return AugmentLog.loadScopedAsync(allWipes).thenApply(data -> {
                if (data == null) return Loaded.empty();
                List<AugmentLog.Roll> rolls = (List<AugmentLog.Roll>) data[0];
                List<AugmentLog.Run> all = (List<AugmentLog.Run>) data[1];
                List<AugmentLog.Run> live = (List<AugmentLog.Run>) data[2];
                File dir = DataDirs.of(DataLayout.AUGMENT);
                return new Loaded(
                        new AugmentStats(rolls, all),
                        new WipeRows<>(
                                new AugmentStats(List.of(), live).runsNewestFirst(),
                                ArchiveView.groups(dir, Kind.AUGMENTS),
                                w -> {
                                    List<AugmentLog.Run> archived = (List<AugmentLog.Run>)
                                            AugmentLog.load(ArchiveView.file(dir, w.id(), Kind.AUGMENTS.file())
                                                    .toPath())[1];
                                    return new AugmentStats(List.of(), archived).runsNewestFirst();
                                }));
            });
        }

        @Override
        public void delete(long t) {
            AugmentLog.deleteRunAsync(t);
        }

        @Override
        public void rename(long t, String name) {
            AugmentLog.renameRunAsync(t, name);
        }

        @Override
        public Odds odds() {
            return new Odds(
                    AugmentModule.lastItemName(),
                    AugmentModule.lastItemStats().size(),
                    AugmentModule.lastItemMythic(),
                    AugmentModule.oddsRows(AugmentModule.lastItemStats(), AugmentModule.lastItemMythic()),
                    AugmentModule.rollCost());
        }

        @Override
        public void setCost(int gems) {
            AugmentModule.setRollCost(gems);
        }
    }
}
