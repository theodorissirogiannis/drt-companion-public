package com.drtheory.companion.feature.capture.browser;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.api.v0.ServiceRef;
import com.drtheory.companion.api.v0.ui.CanvasDraw;
import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.api.v0.ui.UiContribution;
import com.drtheory.companion.api.v0.ui.UiInput;
import com.drtheory.companion.api.v0.ui.UiNode;
import com.drtheory.companion.api.v0.ui.UiScreenModel;
import com.drtheory.companion.core.domain.RunCounters.Gems;
import com.drtheory.companion.core.domain.RunCounters.Kills;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.core.io.Lang;
import com.drtheory.companion.core.text.Stamp;
import com.drtheory.companion.core.wipe.ArchiveView;
import com.drtheory.companion.core.wipe.Kind;
import com.drtheory.companion.core.wipe.Wipe;
import com.drtheory.companion.core.wipe.WipeRows;
import com.drtheory.companion.feature.capture.RunCleanUp;
import com.drtheory.companion.feature.capture.RunStore;
import com.drtheory.companion.feature.capture.RunTracker;
import com.drtheory.companion.feature.capture.dashboard.api.Dashboard;
import com.drtheory.companion.feature.capture.model.RunBrowserLayout;
import com.drtheory.companion.feature.capture.model.RunDetails;
import com.drtheory.companion.platform.hudtext.RunViews;
import com.drtheory.companion.platform.input.KeyBindings;
import com.drtheory.companion.platform.item.DrItem;
import com.drtheory.companion.platform.session.Session;
import com.drtheory.companion.ui.CleanUpScreen;
import com.drtheory.companion.ui.CoreTokens;
import com.drtheory.companion.ui.ListScreenParts;
import com.drtheory.companion.ui.ListScreenParts.TwoClick;
import com.drtheory.companion.ui.ListScreenParts.WipeWatch;
import com.drtheory.companion.ui.MeasurePainter;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import java.util.function.LongSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * The run browser as a SCREEN contribution, drawn by the UI host. Left: every run, newest first (the live run on top), then a
 * group per archived wipe that opens on a click. Right: the selected run drawn with the same {@link Dashboard} sections as the HUD
 * (every item, regardless of the HUD switches), then its details (per-type breakdowns, elites by name, dungeons) and the items
 * it dropped. A finished run can be renamed (a field and Save, Cancel) or deleted (a second click within four seconds). The
 * lists are read again when an archive or restore ends and when the screen opens.
 */
public final class RunBrowserScreen implements UiInput {

    public static final Id ID = Id.of("capture", "browser");

    static final int ROW_H = 24, LIST_W = 220, DROP_H = 22, MEASURE_W = 260;
    private static final String RENAME_KEY = "rename_field";

    /** What the screen reads and changes: the runs, their names and sizes. */
    interface Store {
        /** The live runs (the live run on top) and a group per archived wipe. */
        WipeRows<RunStore.Entry> load();

        void delete(String id);

        void rename(String id, String name);

        String name(RunStore.Entry e);

        boolean hasCustomName(RunStore.Entry e);

        String badges(RunStore.Entry e);

        /** The line under a run's name in the list: the date, length, kills, gems and size. */
        String sub(RunStore.Entry e);

        /** Drops what is cached about the runs on disk and scans for the other files; returns the size of those. */
        long refresh();
    }

    /** How a run's detail is drawn: its height (measured without drawing) and the drawing. */
    interface Detail {
        int draw(Painter p, int width, RunStore.Entry e, int mouseX, int mouseY);
    }

    private final LongSupplier clock;
    private final Store store;
    private final Detail detail;
    private final Runnable cleanUp;
    private final TwoClick confirm;
    private final WipeWatch watch = new WipeWatch();
    private WipeRows<RunStore.Entry> view = new WipeRows<>(List.of(), List.of(), w -> List.of());
    private boolean loaded;
    private long otherBytes;
    private int selected;
    private boolean renaming;
    private String renameText = "";
    private final java.util.Map<String, Integer> heights = new java.util.HashMap<>();

    RunBrowserScreen(LongSupplier clock, Store store, Detail detail, Runnable cleanUp) {
        this.clock = clock;
        this.store = store;
        this.detail = detail;
        this.cleanUp = cleanUp;
        this.confirm = new TwoClick(clock);
    }

    /** The screen of the running game. */
    static RunBrowserScreen running(ServiceRef<RunViews> views) {
        RunDetails details = new RunDetails(DrItem::materialTier);
        return new RunBrowserScreen(
                System::currentTimeMillis,
                new RunStoreAdapter(),
                (p, w, e, mx, my) -> RunBrowserDetail.draw(p, w, e, details, views.find(), mx, my),
                () -> {
                    Minecraft mc = Minecraft.getInstance();
                    mc.gui.setScreen(new CleanUpScreen(mc.gui.screen(), new RunCleanUp(() -> {})));
                });
    }

    /** Registers the screen's contribution. */
    public static void register(ModuleContext ctx) {
        RunBrowserScreen s = running(ctx.services().ref(RunViews.class));
        ctx.ui().contribute(UiContribution.screen(ID, 0, s::model, s));
    }

    // ------------------------------------------------------------------ data

    private WipeRows<RunStore.Entry> view() {
        if (!loaded || watch.changed()) {
            view = store.load();
            otherBytes = store.refresh();
            heights.clear();
            loaded = true;
            clamp();
        }
        return view;
    }

    private void reload() {
        loaded = false;
    }

    private void clamp() {
        selected = Math.max(0, Math.min(selected, view.size() - 1));
    }

    private WipeRows.@Nullable Row<RunStore.Entry> row() {
        WipeRows<RunStore.Entry> v = view();
        return v.size() == 0 ? null : v.rows().get(Math.min(selected, v.size() - 1));
    }

    /** The selected run; null on a group row or an empty list. */
    private RunStore.@Nullable Entry sel() {
        WipeRows.Row<RunStore.Entry> r = row();
        return r == null ? null : r.item();
    }

    /** Only a finished, unarchived run can be deleted or renamed. */
    private boolean editable() {
        WipeRows.Row<RunStore.Entry> r = row();
        return r != null && !r.isGroup() && !r.archived() && !r.item().live;
    }

    // ------------------------------------------------------------------ model

    UiScreenModel model() {
        WipeRows<RunStore.Entry> v = view();
        List<UiNode.ListView.Row> rows = new ArrayList<>();
        UiNode.ListView.Row busy = ListScreenParts.busyRow();
        if (busy != null) rows.add(busy);
        int offset = rows.size();
        int live = 0;
        for (int i = 0; i < v.size(); i++) {
            WipeRows.Row<RunStore.Entry> r = v.rows().get(i);
            if (!r.isGroup() && !r.archived()) live++;
            rows.add(row(i, r));
        }
        UiNode list = v.size() == 0
                ? line(Lang.get("drtcompanion.runsScreen.noRunsYet"), CoreTokens.FAINT)
                : new UiNode.ListView("runs", rows, selected + offset, ROW_H);
        return new UiScreenModel(
                Component.translatable("drtcompanion.tab.runs")
                        .append(Component.literal("  " + RunBrowserLayout.countLabel(live))),
                List.of(),
                null,
                "runs",
                new UiNode.Split(list, LIST_W, detailPane()),
                footer());
    }

    private List<UiNode.Button> footer() {
        List<UiNode.Button> out = new ArrayList<>();
        if (renaming) {
            out.add(new UiNode.Button("save", Component.literal(Lang.get("drtcompanion.listScreen.save"))));
            out.add(new UiNode.Button("cancel", Component.literal(Lang.get("drtcompanion.listScreen.cancel"))));
            return out;
        }
        out.add(new UiNode.Button("clean_up", Component.literal(Lang.get("drtcompanion.runsScreen.cleanUp")))
                .withTooltip(Component.literal(
                        Lang.get("drtcompanion.runsScreen.deleteRunsOlderThan") + RunStore.human(otherBytes) + ")")));
        if (editable()) {
            out.add(new UiNode.Button("rename", Component.literal(Lang.get("drtcompanion.listScreen.rename"))));
            out.add(new UiNode.Button(
                    "delete",
                    Component.literal(
                            confirm.armedFor(sel().id)
                                    ? Lang.get("drtcompanion.runsScreen.confirm")
                                    : Lang.get("drtcompanion.runsScreen.delete"))));
        }
        out.add(new UiNode.Button(UiScreenModel.CLOSE, Component.literal(Lang.get("drtcompanion.listScreen.close"))));
        return out;
    }

    private UiNode.ListView.Row row(int i, WipeRows.Row<RunStore.Entry> r) {
        String key = "row:" + i;
        if (r.isGroup()) {
            Wipe w = r.wipe();
            return ListScreenParts.groupRow(
                    key,
                    w.name(),
                    "up to " + w.date() + " · " + r.count() + Lang.get("drtcompanion.runsScreen.runs"),
                    r.open());
        }
        RunStore.Entry e = r.item();
        String badges = store.badges(e);
        String right = (e.live ? Lang.get("drtcompanion.runsScreen.live") + " " : "") + badges;
        Component name = Component.literal(store.name(e));
        Component rightC = Component.literal(right.trim());
        Component sub = Component.literal(store.sub(e));
        return new UiNode.ListView.Row(
                key,
                new UiNode.Grid(
                        1,
                        List.of(
                                new UiNode.Line(
                                        () -> name,
                                        () -> rightC,
                                        CoreTokens.VALUE,
                                        e.live ? CoreTokens.ON : CoreTokens.VALUE),
                                new UiNode.Line(() -> sub, Component::empty, CoreTokens.MUTED, null))));
    }

    private UiNode detailPane() {
        WipeRows.Row<RunStore.Entry> r = row();
        if (r == null) return line("", CoreTokens.FAINT);
        if (r.isGroup()) {
            Wipe w = r.wipe();
            return new UiNode.Grid(
                    1,
                    List.of(
                            line("§l" + w.name(), CoreTokens.VALUE),
                            line(
                                    Lang.get("drtcompanion.runsScreen.archivedWipeUpTo") + w.date() + ", " + r.count()
                                            + Lang.get("drtcompanion.runsScreen.rowsClickTheRow"),
                                    CoreTokens.FAINT)));
        }
        RunStore.Entry e = r.item();
        int h = heights.computeIfAbsent(
                e.id,
                id -> detail.draw(MeasurePainter.INSTANCE, MEASURE_W, e, CanvasDraw.OUTSIDE, CanvasDraw.OUTSIDE) + 24);
        UiNode.Canvas canvas = new UiNode.Canvas(
                "detail",
                UiNode.Canvas.FILL,
                h,
                CanvasDraw.hover((p, w, height, pt, mx, my) -> detail.draw(p, w, e, mx, my)));
        UiNode body = canvas;
        if (renaming)
            body = new UiNode.Panel(
                    null,
                    List.of(
                            line(Lang.get("drtcompanion.runsScreen.name"), CoreTokens.MUTED),
                            new UiNode.Field(RENAME_KEY, renameState()),
                            canvas));
        else if (e.live)
            body = new UiNode.Panel(
                    null,
                    List.of(line(Lang.get("drtcompanion.runsScreen.runsCanBeRenamed"), CoreTokens.FAINT), canvas));
        return new UiNode.Scroll("detail:" + e.id + renaming, body);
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
        WipeRows<RunStore.Entry> v = view();
        selected = i;
        renaming = false;
        confirm.clear();
        WipeRows.Row<RunStore.Entry> r = v.rows().get(i);
        if (r.isGroup()) {
            v.toggle(r.wipe().id());
            clamp();
        }
    }

    private void startRename() {
        if (!editable()) return;
        RunStore.Entry e = sel();
        renaming = true;
        renameText = store.hasCustomName(e) ? store.name(e) : "";
    }

    private void saveRename() {
        if (editable()) store.rename(sel().id, renameText);
        renaming = false;
        reload();
    }

    private void deleteRun() {
        if (!editable()) return;
        String id = sel().id;
        if (!confirm.confirm(id)) return;
        store.delete(id);
        reload();
    }

    @Override
    public boolean click(String key, double x, double y, int button) {
        if (key.startsWith("row:")) {
            int i = Integer.parseInt(key.substring(4));
            if (i < view().size()) select(i);
            return true;
        }
        switch (key) {
            case ListScreenParts.BUSY_KEY -> {}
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

    /** Whether a key press is the run-history binding (the key that opened the screen); replaced in tests. */
    java.util.function.BiPredicate<Integer, Integer> historyKey = (code, mods) ->
            KeyBindings.runHistory() != null && KeyBindings.runHistory().matches(new KeyEvent(code, 0, mods));

    /** Closes the open screen; replaced in tests. */
    Runnable closer = () -> {
        Minecraft mc = Minecraft.getInstance();
        if (mc.gui.screen() != null) mc.gui.screen().onClose();
    };

    /** Enter in the name field saves it; the run-history key closes the screen when no field has focus. */
    @Override
    public boolean key(String key, int keyCode, int modifiers) {
        if (!RENAME_KEY.equals(key) && historyKey.test(keyCode, modifiers)) {
            closer.run();
            return true;
        }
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
        reload();
        renaming = false;
        confirm.clear();
    }

    // ------------------------------------------------------------------ the running game's store

    /** {@link RunStore} behind the screen's {@link Store}. */
    private static final class RunStoreAdapter implements Store {
        @Override
        public WipeRows<RunStore.Entry> load() {
            return new WipeRows<>(
                    RunStore.load(),
                    ArchiveView.groups(Session.baseDir(), Kind.RUNS),
                    w -> RunStore.loadArchived(w.id()));
        }

        @Override
        public void delete(String id) {
            RunStore.delete(id);
        }

        @Override
        public void rename(String id, String name) {
            RunStore.rename(id, name);
        }

        @Override
        public String name(RunStore.Entry e) {
            return RunStore.nameOf(e);
        }

        @Override
        public boolean hasCustomName(RunStore.Entry e) {
            return RunStore.hasCustomName(e);
        }

        @Override
        public String badges(RunStore.Entry e) {
            return RunStore.badges(e).label();
        }

        @Override
        public String sub(RunStore.Entry e) {
            return Stamp.dateTime(e.startedAt()) + " · " + RunTracker.formatDuration(RunDetails.dur(e.row))
                    + " · "
                    + RunStore.c(e.row, Kills.CAT, Kills.TOTAL) + Lang.get("drtcompanion.runsScreen.kills")
                    + RunStore.c(e.row, Gems.CAT, Gems.RECEIVED)
                    + Lang.get("drtcompanion.runsScreen.gems")
                    + RunStore.human(RunStore.runSize(e.id));
        }

        @Override
        public long refresh() {
            RunStore.clearCache();
            RunStore.scanLegacyAsync();
            return RunStore.otherSize();
        }
    }
}
