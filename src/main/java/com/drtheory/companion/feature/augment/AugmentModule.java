package com.drtheory.companion.feature.augment;

import com.drtheory.companion.core.config.CompanionConfig;
import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.feature.augment.model.AugmentOddsRows;
import com.drtheory.companion.feature.augment.model.AugmentPanelLayout;
import com.drtheory.companion.feature.augment.model.AugmentRules;
import com.drtheory.companion.feature.augment.model.AugmentRun;
import com.drtheory.companion.feature.augment.model.ManualRoll;
import com.drtheory.companion.feature.protection.ProtectionGate;
import com.drtheory.companion.feature.smith.DialogState;
import com.drtheory.companion.feature.smith.DrDialogs;
import com.drtheory.companion.platform.item.DrItem;
import com.drtheory.companion.platform.item.DrTags;
import com.drtheory.companion.ui.IntField;
import com.drtheory.companion.ui.PanelLayer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ServerboundCustomClickActionPacket;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;

/**
 * Augment module: a panel beside DR's Weaponsmith / Armorsmith that augments the item in the smith until the
 * attribute augments you asked for are rolled, or your gem limit is reached / you run out of gems.
 * <p>
 * How DR augments (since 2026-12-03, captured in debug dialogs.jsonl): the Weaponsmith / Armorsmith is a server dialog ({@link DialogState}):
 * the player picks an item, the dialog shows it (its full item data) and "Augment for N gems"; a click on that button rolls and DR sends a
 * new dialog with the re-rolled item. The older chest form (the item in slot 13, the "Augment Item" anvil in slot 22) still works. Each click
 * costs gems ("-150G", then "Transaction successful.") and re-rolls the item's custom data {@code augmentations}:
 * 1–4 of its bonus stats ({@code temp_modifiers}, never the base DMG / HP / ARMOR) each get an augment rarity —
 * 1 common, 2 uncommon, 3 rare, 4 epic, 5 legendary, 6 mythic (mythic items only) — shown in the tooltip as an extra
 * coloured value ("EXECUTE: +8% +2%").
 * <p>
 * Panel: the item (name, tier, rarity), the gem limit (− / +, shift = ×10) and what this session spent (from the
 * "-NG" lines), every bonus stat with its current augment and a target rarity you click through (left = up, right =
 * down; Mythic only on mythic items) with a red toggle that makes it mandatory, Augment ×1, Start / Stop, and a log.
 * A run clicks the anvil like you would (one click, then waits for DR's answer and the re-rolled item, plus a short
 * random pause); it stops when the targets are met, the next augment would pass the gem limit, DR refuses (not enough
 * gems), DR doesn't answer in 5 s, or the screen closes. Settings → Augment switches the module off.
 */
public final class AugmentModule {

    private static final int ITEM_SLOT = 13, ANVIL_SLOT = 22;

    /** The rule sets of the panel. */
    static final AugmentRules RULES = new AugmentRules();

    /** The run's cycle, spending and log; a finished run goes to {@link AugmentLog}. */
    static final AugmentRun RUN = new AugmentRun(
            RULES, s -> AugmentLog.run(s.item(), s.targets(), s.must(), s.rolls(), s.spent(), s.why(), s.sets()));

    public static boolean enabled() {
        return Settings.MODULE_AUGMENT.get();
    }

    /** Wires the panel into a smith screen when it opens. */
    public static void init() {
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (!isSmith(screen)) return;
            PanelLayer.set(screen, "augment", (s, g, mx, my, pt) -> {
                if (enabled()) {
                    AugmentPanelView.render(s, g, mx, my);
                    AugmentPanelView.renderOdds(s, g, mx, my);
                } else AugmentPanelView.costField().place(0, 0, 0, 0, false, false);
            });
            ScreenMouseEvents.allowMouseClick(screen).register((s, e) -> {
                if (!enabled()) return true;
                if (AugmentPanelView.costField().click(e)) return false; // typing into the cost box; the click is ours
                return !click(s, e.x(), e.y(), e.button(), e.modifiers());
            });
            // While the cost box has the focus every key and character is its alone: no hotbar swap, drop or close (Esc
            // only unfocuses).
            ScreenKeyboardEvents.allowCharType(screen)
                    .register((s, e) ->
                            !enabled() || !AugmentPanelView.costField().chr(e));
            ScreenKeyboardEvents.allowKeyPress(screen)
                    .register((s, e) ->
                            !enabled() || !AugmentPanelView.costField().key(e));
            // A run is stopped by the tick when no smith is open any more: DR replaces the dialog after every roll,
            // which removes this screen.
            ScreenEvents.remove(screen)
                    .register(s -> AugmentPanelView.costField().blur());
        });
    }

    /** A smith on its Augment page: DR's dialog with an "Augment" button, or the old chest. */
    static boolean isSmith(Screen s) {
        if (s instanceof AbstractContainerScreen<?>)
            return DrDialogs.isSmith(s.getTitle().getString());
        DialogState.Shown d = DialogState.on(s, DrDialogs::isSmith);
        return d != null && d.first(DrDialogs.Kind.AUGMENT) != null;
    }

    static ItemStack item(Screen s) {
        if (!(s instanceof AbstractContainerScreen<?> c)) {
            DialogState.Shown d = DialogState.on(s, DrDialogs::isSmith);
            return d == null ? ItemStack.EMPTY : d.item();
        }
        var slots = c.getMenu().slots;
        return slots.size() > ITEM_SLOT ? slots.get(ITEM_SLOT).getItem() : ItemStack.EMPTY;
    }

    // ------------------------------------------------------------------ item data

    /** Bonus stats of the item (the ones augments land on), in tooltip order where possible. */
    static List<String> bonusStats(ItemStack st) {
        List<String> out = new ArrayList<>();
        Tag t = DrItem.get(st, DrTags.TEMP_MODIFIERS);
        if (t instanceof CompoundTag c) out.addAll(c.keySet());
        return out;
    }

    /** Current augments: stat key → rarity (1–6). */
    static Map<String, Integer> augments(ItemStack st) {
        Map<String, Integer> out = new LinkedHashMap<>();
        Tag t = DrItem.get(st, DrTags.AUGMENTATIONS);
        if (t instanceof CompoundTag c) for (String k : c.keySet()) out.put(k, c.getIntOr(k, 0));
        return out;
    }

    static boolean mythic(ItemStack st) {
        return DrItem.num(st, DrTags.MYTHIC, 0) > 0;
    }

    static String dupe(ItemStack st) {
        String d = DrItem.str(st, DrTags.DUPE);
        return d != null ? d : st.getHoverName().getString();
    }

    /** No-cap toggle (its own button). */
    static boolean noCap() {
        return CompanionConfig.getInt("augment", "noCap", 0) == 1;
    }

    /** What the run reads from the item in the smith {@code s}. */
    private static AugmentRun.Probe probe(Screen s) {
        ItemStack st = item(s);
        return new AugmentRun.Probe() {
            @Override
            public boolean empty() {
                return st.isEmpty();
            }

            @Override
            public boolean refused() {
                return ProtectionGate.refuses(st);
            }

            @Override
            public String refusalText() {
                return ProtectionGate.reason();
            }

            @Override
            public int metSet() {
                return RULES.metSet(augments(st));
            }

            @Override
            public String augmentsKey() {
                return augments(st).toString();
            }

            @Override
            public String itemName() {
                return st.getHoverName().getString();
            }

            @Override
            public long limit() {
                return AugmentModule.limit();
            }

            @Override
            public long configRollCost() {
                return rollCost(st);
            }
        };
    }

    // ------------------------------------------------------------------ run

    /** Client tick: drives a running augment loop. */
    public static void tick(Minecraft mc) {
        if (!RUN.running()) return;
        Screen s = mc.gui.screen();
        if (!enabled() || !isSmith(s) || mc.player == null || mc.gameMode == null) {
            RUN.stop("Smith closed");
            return;
        }
        switch (RUN.step(System.currentTimeMillis(), probe(s))) {
            case ROLLED -> logRoll(item(s));
            case CLICK -> clickAnvil(mc, s, item(s));
            case NONE -> {}
        }
    }

    private static void clickAnvil(Minecraft mc, Screen s, ItemStack st) {
        RUN.beforeClick(augments(st).toString());
        if (!(s
                instanceof
                AbstractContainerScreen<?>
                        scr)) { // DR's dialog: run the Augment button's own click, as a click on it would
            DialogState.Shown d = DialogState.on(s, DrDialogs::isSmith);
            modClick = true; // the click goes out inside this call: it is the run's, not a manual roll
            try {
                if (d == null || !DialogState.run(s, d.first(DrDialogs.Kind.AUGMENT))) {
                    RUN.stop("No Augment button");
                    return;
                }
            } finally {
                modClick = false;
            }
            RUN.clicked(System.currentTimeMillis());
            return;
        }
        // Shift-click: DR augments right away and keeps the smith open (a plain click closes it and asks "Type Y to
        // confirm" in chat).
        mc.gameMode.handleContainerInput(
                scr.getMenu().containerId, ANVIL_SLOT, 0, ContainerInput.QUICK_MOVE, mc.player);
        RUN.clicked(System.currentTimeMillis());
    }

    /** Chat (clean): "-150G", "Transaction successful.", or a refusal. */
    public static void onChat(String clean) {
        long now = System.currentTimeMillis();
        RUN.onChat(clean, now);
        if (MANUAL.onChat(clean, now)) logManual();
    }

    // ------------------------------------------------------------------ rolls made with DR's own Augment button

    private static final ManualRoll MANUAL = new ManualRoll();
    private static boolean modClick;
    private static ItemStack manualItem = ItemStack.EMPTY;

    /**
     * An outgoing packet: the player's own click on the smith dialog's Augment button arms a manual roll (the mod's own Start and x1
     * clicks do not, and nothing arms during a run). Only a packet that was not cancelled reaches here.
     */
    public static void onSend(Packet<?> p) {
        if (!enabled() || modClick || RUN.running()) return;
        if (!(p instanceof ServerboundCustomClickActionPacket c) || !"dr:dialog".equals(c.id().toString())) return;
        DialogState.Shown d = DialogState.current();
        if (d == null || !DrDialogs.isSmith(d.title())) return;
        String key = DrDialogs.clickKey(c.payload().map(String::valueOf).orElse(null));
        if (d.kindOf(key) == DrDialogs.Kind.AUGMENT) MANUAL.clicked(System.currentTimeMillis());
    }

    /** DR's answer to a manual roll is in: the item is logged with what DR charged (else the item's known price), marked manual. */
    private static void logManual() {
        ItemStack st = manualItem;
        if (st.isEmpty()) return;
        long cost = MANUAL.charged() > 0 ? MANUAL.charged() : rollCost(st);
        AugmentLog.roll(
                st.getHoverName().getString(),
                BuiltInRegistries.ITEM.getKey(st.getItem()).getPath(),
                DrItem.num(st, DrTags.TIER, 0),
                mythic(st),
                cost,
                Map.of(),
                List.of(),
                augments(st),
                false,
                true);
    }

    private static void logRoll(ItemStack st) {
        Map<String, Integer> a = augments(st);
        RUN.addLog(RUN.rollLine(a));
        // History for the Augments tab.
        String type = BuiltInRegistries.ITEM.getKey(st.getItem()).getPath();
        AugmentLog.roll(
                st.getHoverName().getString(),
                type,
                DrItem.num(st, DrTags.TIER, 0),
                mythic(st),
                RUN.takeRollCost(),
                RULES.allTargets(),
                RULES.effectiveMust(),
                a,
                RULES.metSet(a) >= 0,
                false);
    }

    /** The gem limit in force, 0 = none. */
    static long limit() {
        return noCap() ? 0 : CompanionConfig.getInt("augment", "gemLimit", 5000);
    }

    // ------------------------------------------------------------------ what the Augments tab shows of the smith

    /** The last item seen in a smith (name, bonus stats, mythic): what the Augments tab's Odds page shows. Null name = none yet. */
    private static String lastItem;

    private static List<String> lastStats = List.of();
    private static boolean lastMythic;

    private static String lastCostKey = "", lastDupe = "";

    /** The panel saw an item in the smith. */
    static void remember(ItemStack st, List<String> stats, boolean myth) {
        lastCostKey = AugmentCosts.key(st);
        lastDupe = dupe(st);
        String name = st.getHoverName().getString();
        lastItem = name;
        lastStats = stats;
        lastMythic = myth;
    }

    public static String lastItemName() {
        return lastItem;
    }

    public static List<String> lastItemStats() {
        return Collections.unmodifiableList(lastStats);
    }

    public static boolean lastItemMythic() {
        return lastMythic;
    }

    /** The odds box's rows for an item with these bonus stats ({left, right}; right null = heading / text). Same rows at the smith and in the Augments tab. */
    public static List<String[]> oddsRows(List<String> stats, boolean myth) {
        return AugmentOddsRows.rows(RULES, rollCost(), stats, myth);
    }

    /**
     * Gems one reroll costs for the item last seen in the smith: what the player typed for that item, else the price DR's dialog showed for
     * an item of its tier and mythic level, else the config's {@code augment.rollCost} (150). The odds box's totals, and the gem limit
     * before DR's first "-NG".
     */
    public static long rollCost() {
        return rollCost(lastCostKey, lastDupe);
    }

    /** {@link #rollCost()} for the item in the smith. */
    static long rollCost(ItemStack st) {
        return rollCost(AugmentCosts.key(st), dupe(st));
    }

    private static long rollCost(String costKey, String dupe) {
        return AugmentCosts.cost(costKey, dupe, CompanionConfig.getInt("augment", "rollCost", 150));
    }

    public static final int MAX_ROLL_COST = 1_000_000;

    /**
     * A dialog was read: the Weaponsmith / Armorsmith's "Augment for 150 gems" is the price of an item of the dialog's item's tier (and
     * mythic level); what the player typed for that item is dropped, DR's price is the real one.
     */
    public static void onDialog(DialogState.Shown s) {
        if (DrDialogs.isSmith(s.title())) {
            manualItem = s.item();
            if (MANUAL.onDialog(System.currentTimeMillis())) logManual();
        }
        long cost = DrDialogs.augmentCost(s.visible());
        if (!DrDialogs.isSmith(s.title()) || cost <= 0 || s.item().isEmpty()) return;
        AugmentCosts.learn(AugmentCosts.key(s.item()), dupe(s.item()), (int) Math.min(MAX_ROLL_COST, cost));
    }

    /** The cost box: sets the cost of the item last seen in the smith, for that item only (this session). */
    public static void setRollCost(int v) {
        AugmentCosts.override(lastDupe, Math.max(0, Math.min(MAX_ROLL_COST, v)));
    }

    /** The panel's reroll cost box, for the Augments tab (same value, same limits). */
    public static IntField newCostField(Font font) {
        return new IntField(font, MAX_ROLL_COST, AugmentModule::setRollCost);
    }

    private static boolean click(Screen s, double mx, double my, int button, int mods) {
        if (!AugmentPanelView.inPanel(mx, my)) return false;
        boolean shift = (mods & 1) != 0;
        Minecraft mc = Minecraft.getInstance();
        String k = AugmentPanelView.keyAt(mx, my);
        if (k != null) {
            boolean running = RUN.running();
            if ((k.equals("lim-") || k.equals("lim+")) && !noCap()) {
                long v = AugmentPanelLayout.limitAfter(
                        CompanionConfig.getInt("augment", "gemLimit", 5000), k.equals("lim+"), shift);
                CompanionConfig.setInt("augment", "gemLimit", (int) v);
            } else if (k.equals("nocap")) CompanionConfig.setInt("augment", "noCap", noCap() ? 0 : 1);
            else if (k.startsWith("set:"))
                RULES.select(Integer.parseInt(k.substring(4))); // viewing other sets is fine mid-run
            else if (k.startsWith("m:") && !running) RULES.toggleMust(k.substring(2));
            else if (k.equals("run")) RUN.toggle(probe(s));
            else if (k.equals("once")) {
                if (RUN.once(probe(s))) {
                    clickAnvil(mc, s, item(s));
                    RUN.onceMode(true);
                }
            } else if (k.startsWith("t:") && !running) RULES.clickTarget(k); // targets are locked while a run is going
            return true;
        }
        return true; // inside the panel: never click through to the smith
    }

    /** Client tick for a single augment (no run). */
    public static void tickOnce(Minecraft mc) {
        if (!RUN.onceMode() || RUN.running()) return;
        Screen s = mc.gui.screen();
        if (RUN.stepOnce(System.currentTimeMillis(), isSmith(s), probe(s)) == AugmentRun.Step.ROLLED) logRoll(item(s));
    }

    private AugmentModule() {}
}
