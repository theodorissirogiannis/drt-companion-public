package com.drtheory.companion.feature.orbing;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.api.v0.ui.UiContribution;
import com.drtheory.companion.api.v0.ui.UiInput;
import com.drtheory.companion.api.v0.ui.UiNode;
import com.drtheory.companion.api.v0.ui.UiScreenModel;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.core.io.DataDirs;
import com.drtheory.companion.core.io.DataLayout;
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
import java.util.function.LongSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * The Orbing run statistics as a SCREEN contribution, drawn by the UI host: every item kind, tier and rarity has its own spread,
 * so there are no Odds or Statistics pages. Left: the runs newest first, then a group per archived wipe that opens on a click.
 * Right: the totals (runs, success rate, orbs per orb type) and the selected run's details. A live-wipe run can be renamed (a
 * field with Save and Cancel) or deleted (a second click within four seconds); the scope button counts the current wipe or every
 * wipe. The lists are read again when an archive or restore ends and when the screen opens. Data: drt-companion/orbing.jsonl.
 */
final class OrbingScreen implements UiInput {

    static final Id ID = Id.of("orbing", "screen");

    static final int ROW_H = 24, LIST_W = 200;
    private static final String RENAME_KEY = "rename_field";

    /** What the screen reads and changes. */
    interface Store {
        /** The live and archived runs and the statistics that count (all wipes, or the live runs only). */
        Loaded load();

        void delete(long t);

        void rename(long t, String name);
    }

    /** One read of the log. */
    record Loaded(OrbStats stats, WipeRows<OrbLog.Run> view) {}

    private final Store store;
    private final Runnable cleanUp;
    private final TwoClick confirm;
    private final WipeWatch watch = new WipeWatch();
    private Loaded data = new Loaded(new OrbStats(List.of()), new WipeRows<>(List.of(), List.of(), w -> List.of()));
    private boolean loaded;
    private int selected;
    private boolean renaming;
    private String renameText = "";

    OrbingScreen(LongSupplier clock, Store store, Runnable cleanUp) {
        this.store = store;
        this.cleanUp = cleanUp;
        this.confirm = new TwoClick(clock);
    }

    /** The screen of the running game. */
    static OrbingScreen running() {
        return new OrbingScreen(System::currentTimeMillis, new LogStore(), () -> {
            Minecraft mc = Minecraft.getInstance();
            mc.gui.setScreen(new CleanUpScreen(mc.gui.screen(), OrbLog.cleanUp()));
        });
    }

    /** Registers the screen's contribution. */
    static void register(ModuleContext ctx) {
        OrbingScreen s = running();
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
        return r != null && !r.isGroup() && !r.archived();
    }

    // ------------------------------------------------------------------ model

    UiScreenModel model() {
        WipeRows<OrbLog.Run> v = view();
        List<UiNode.ListView.Row> rows = new ArrayList<>();
        UiNode.ListView.Row busy = ListScreenParts.busyRow();
        if (busy != null) rows.add(busy);
        int offset = rows.size();
        for (int i = 0; i < v.size(); i++) rows.add(row(i, v.rows().get(i)));
        UiNode list = v.size() == 0
                ? line(Lang.get("drtcompanion.orbingScreen.markAnItemIn"), CoreTokens.FAINT)
                : new UiNode.ListView("runs", rows, selected + offset, ROW_H);
        return new UiScreenModel(
                Component.translatable("drtcompanion.tab.orbing"),
                List.of(),
                null,
                "orbing",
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
        Component title = Component.literal((run.success() ? "§a✔ §f" : "§c✘ §f") + OrbStats.runTitle(run));
        Component sub = Component.literal("§7" + Stamp.dateTime(run.t) + " §8· §f" + run.used + " §7" + run.orbLabel());
        return new UiNode.ListView.Row(
                key,
                new UiNode.Grid(
                        1,
                        List.of(
                                new UiNode.Line(() -> title, Component::empty, CoreTokens.VALUE, null),
                                new UiNode.Line(() -> sub, Component::empty, CoreTokens.MUTED, null))));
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
            for (String[] l : data.stats().runDetails(run)) {
                Component left = Component.literal(l[0]);
                Component right = l[1] == null ? Component.empty() : Component.literal(l[1]);
                out.add(new UiNode.Line(() -> left, () -> right, CoreTokens.VALUE, CoreTokens.VALUE));
            }
            out.add(new UiNode.Spacer(4));
            out.add(line("§7" + OrbStats.oddsVsActual(run), CoreTokens.VALUE));
        }
        return new UiNode.Scroll("detail:" + selected + renaming, new UiNode.Panel(null, out));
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

    // ------------------------------------------------------------------ the running game's store

    /** {@link OrbLog} behind the screen's {@link Store}. */
    private static final class LogStore implements Store {
        /** The live runs and the archived wipes' groups; the statistics count the live runs, or every wipe's with "All wipes". */
        @Override
        public Loaded load() {
            File dir = DataDirs.of(DataLayout.ORBING);
            List<OrbLog.Run> live = OrbLog.load();
            List<OrbLog.Run> counted = new ArrayList<>(live);
            if (StatsScope.allWipes()) counted.addAll(ArchiveView.all(dir, Kind.ORBING, f -> OrbLog.load(f.toPath())));
            return new Loaded(
                    new OrbStats(counted),
                    new WipeRows<>(
                            new OrbStats(live).runsNewestFirst(),
                            ArchiveView.groups(dir, Kind.ORBING),
                            w -> new OrbStats(OrbLog.load(ArchiveView.file(dir, w.id(), Kind.ORBING.file())
                                            .toPath()))
                                    .runsNewestFirst()));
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
