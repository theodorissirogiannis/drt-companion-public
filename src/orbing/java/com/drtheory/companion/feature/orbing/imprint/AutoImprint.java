package com.drtheory.companion.feature.orbing.imprint;

import com.drtheory.companion.core.config.OrbSettings;
import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.core.config.StateSlot;
import com.drtheory.companion.core.text.DrDialogs;
import com.drtheory.companion.feature.orbing.HelperStore;
import com.drtheory.companion.feature.orbing.OrbInventory;
import com.drtheory.companion.feature.orbing.OrbRunner;
import com.drtheory.companion.feature.orbing.OrbingModule;
import com.drtheory.companion.feature.orbing.PlanItemReader;
import com.drtheory.companion.feature.orbing.planner.api.Planner;
import com.drtheory.companion.platform.dialog.DialogState;
import com.drtheory.companion.platform.item.ItemRefusals;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * Auto-imprint on the Enchanter's imprint page: the player picks the bonus line to keep and the run clicks Imprint (DR picks a
 * random line each time and replaces the old imprint) until that line is the imprinted one. Protection is kept: a click the
 * Item lock or a protected item would cancel stops the run with its reason.
 */
final class AutoImprint {
    private static final Planner PLANNER = Planner.get();

    static final ImprintRun RUN = new ImprintRun(() -> (long) (Math.random() * 150));

    /** The most gems a cap may be. */
    static final int MAX_CAP = 999_999_999;

    /** The chosen target line (a type id), "" for none; the gem cap, 0 = none. */
    private static String target = "";

    private static int cap;

    private static final StateSlot SLOT = HelperStore.slot("helper.imprint");

    private AutoImprint() {}

    /** Takes the remembered line and cap from the state file when it holds something this session has not read or written. */
    private static void load() {
        JsonElement e = SLOT.changed();
        if (e == null || RUN.running()) return;
        target = "";
        cap = 0;
        if (!e.isJsonObject()) return;
        JsonObject o = e.getAsJsonObject();
        try {
            if (o.has("target")) target = o.get("target").getAsString();
            if (o.has("cap")) cap = Math.max(0, Math.min(MAX_CAP, o.get("cap").getAsInt()));
        } catch (RuntimeException bad) {
            // an unreadable member keeps its default
        }
    }

    private static void save() {
        JsonObject o = new JsonObject();
        o.addProperty("target", target);
        o.addProperty("cap", cap);
        SLOT.write(o);
    }

    /** Reset: no line chosen, no cap. */
    static void reset() {
        if (RUN.running()) return;
        target = "";
        cap = 0;
        save();
    }

    static String target() {
        load();
        return target;
    }

    static int cap() {
        load();
        return cap;
    }

    static void setCap(int gems) {
        load();
        if (!RUN.running()) {
            cap = Math.max(0, gems);
            save();
        }
    }

    /** The Enchanter's imprint dialog on {@code s}, with a picked item that has bonus lines; else null. */
    static DialogState.@Nullable Shown dialog(@Nullable Screen s) {
        if (s == null || !OrbingModule.enabled() || !OrbSettings.partOn(OrbSettings.PART_IMPRINT)) return null;
        DialogState.Shown d = DialogState.on(s, DrDialogs::isEnchanter);
        if (d == null || d.item().isEmpty()) return null;
        if (d.first(DrDialogs.Kind.IMPRINT) == null && d.first(DrDialogs.Kind.REMOVE_IMPRINT) == null) return null;
        return PlanItemReader.read(d.item()) == null ? null : d;
    }

    /** What identifies the picked item: its dupe id, else its name. */
    static String itemKey(ItemStack st) {
        PlanItemReader.Gear g = PlanItemReader.read(st);
        return g != null && g.dupe() != null ? g.dupe() : st.getHoverName().getString();
    }

    /** The reason protection would cancel the Imprint click, null when it would not. */
    private static @Nullable String refusal(DialogState.Shown d) {
        if (!Settings.MODULE_PROTECTION.get()) return null;
        return ItemRefusals.refuses(d.item()) ? ItemRefusals.reason() : null;
    }

    private static ImprintRun.Look look(@Nullable Screen s) {
        DialogState.Shown d = s == null ? null : DialogState.on(s, DrDialogs::isEnchanter);
        if (d == null) return new ImprintRun.Look(false, false, 0, "", null, 0, null);
        PlanItemReader.Gear g = PlanItemReader.read(d.item());
        return new ImprintRun.Look(
                true,
                d.first(DrDialogs.Kind.IMPRINT) != null,
                d.seq(),
                itemKey(d.item()),
                g == null ? null : g.imprinted(),
                DrDialogs.imprintCost(d.visible()),
                refusal(d));
    }

    /** Starts the run on the dialog of {@code s}; false (with the reason in the status) when nothing can start. */
    static boolean start(Screen s) {
        DialogState.Shown d = dialog(s);
        PlanItemReader.Gear g = d == null ? null : PlanItemReader.read(d.item());
        if (g == null || target.isEmpty() || !g.lines().contains(target)) return false;
        RUN.start(target, itemKey(d.item()), cap, System.currentTimeMillis(), g.imprinted());
        return true;
    }

    /** Preselects {@code line} (a type id) for the Enchanter's panel, as the Divinity tab's Imprint plan asks; a running imprint keeps its line. */
    static void preselect(String line) {
        load();
        if (!RUN.running() && !line.equals(target)) {
            target = line;
            save();
        }
    }

    static void select(String line) {
        load();
        if (!RUN.running()) {
            target = line.equals(target) ? "" : line;
            save();
        }
    }

    /** Client tick: drives a running imprint loop. */
    static void tick(Minecraft mc) {
        auto(mc);
        if (!RUN.running()) return;
        Screen s = mc.gui.screen();
        if (!OrbingModule.enabled()) {
            RUN.stop("Orbing is off");
            return;
        }
        if (!OrbSettings.partOn(OrbSettings.PART_IMPRINT)) {
            RUN.stop("Auto-imprint is off");
            return;
        }
        if (RUN.step(System.currentTimeMillis(), look(s)) != ImprintRun.Act.CLICK) return;
        DialogState.Shown d = DialogState.on(s, DrDialogs::isEnchanter);
        if (d == null || !DialogState.run(s, d.first(DrDialogs.Kind.IMPRINT))) {
            RUN.stop("No Imprint button");
            return;
        }
        RUN.clicked(System.currentTimeMillis(), d.seq());
    }

    private static boolean pickTried, actTried;
    private static long absentSince;

    /**
     * Hands-free Enchanter: on the Enchanter's pick page it opens the marked item, then it imprints towards the planner's
     * line (or the item's wanted line), or removes the imprint a paused planner waits for. Each step clicks once per visit,
     * only for the marked item, and never when Settings has the part off or a run is going.
     */
    static void auto(Minecraft mc) {
        Screen s = mc.gui.screen();
        DialogState.Shown d = s == null ? null : DialogState.on(s, DrDialogs::isEnchanter);
        long now = System.currentTimeMillis();
        if (d == null) {
            if (absentSince == 0) absentSince = now;
            else if (now - absentSince > 1500) pickTried = actTried = false;
            return;
        }
        absentSince = 0;
        if (!OrbingModule.enabled() || !OrbSettings.partOn(OrbSettings.PART_IMPRINT) || RUN.running()) return;
        net.minecraft.world.inventory.InventoryMenu m = OrbInventory.menu();
        int slot = OrbRunner.findMarked(m);
        if (m == null || slot <= 0) return;
        ItemStack marked = m.getSlot(slot).getItem();
        PlanItemReader.Gear g = PlanItemReader.read(marked);
        if (g == null) return;
        String planWait = PLANNER.enchanterWait();
        ImprintAuto.Wish w = ImprintAuto.wish(g, planWait, PLANNER.planImprintLine(g), PLANNER.wanted());
        if (w == null) return;
        if (d.item().isEmpty()) {
            if (pickTried) return;
            java.util.List<ImprintAuto.Pick> picks = new java.util.ArrayList<>();
            for (DialogState.Click c : d.clicks())
                if (c.kind() == DrDialogs.Kind.PICK && c.hover() != null)
                    picks.add(new ImprintAuto.Pick(c.hover().split("\n", 2)[0], c.key()));
            String key = ImprintAuto.pickKey(picks, marked.getHoverName().getString());
            if (key == null) return;
            for (DialogState.Click c : d.clicks())
                if (key.equals(c.key())) {
                    pickTried = true;
                    DialogState.run(s, c);
                    return;
                }
            return;
        }
        if (!ImprintAuto.mayAct(true, false, actTried, itemKey(d.item()), itemKey(marked)) || refusal(d) != null)
            return;
        PlanItemReader.Gear shown = PlanItemReader.read(d.item());
        if (shown == null) return;
        if (w.remove()) {
            DialogState.Click c = d.first(DrDialogs.Kind.REMOVE_IMPRINT);
            if (c == null || shown.imprinted() == null) return;
            actTried = true;
            DialogState.run(s, c);
            return;
        }
        if (planWait != null || target.isEmpty() || !shown.lines().contains(target)) target = w.line();
        if (shown.lines().contains(target) && !target.equals(shown.imprinted())) {
            actTried = true;
            start(s);
        }
    }

    /** A panel button was pressed. */
    static boolean press(String key, Screen s) {
        if (key.startsWith("t:")) select(key.substring(2));
        else if ("reset".equals(key)) {
            if (RUN.running()) return true;
            if (OrbRunner.RESET.confirm("imprint")) reset();
        } else if ("run".equals(key)) {
            if (RUN.running()) RUN.stop("Stopped");
            else if (!start(s)) RUN.stop(target.isEmpty() ? "Pick a line first" : "Cannot start here");
        } else return false;
        return true;
    }
}
