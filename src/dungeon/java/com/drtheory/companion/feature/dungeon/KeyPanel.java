package com.drtheory.companion.feature.dungeon;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.api.v0.ui.CanvasDraw;
import com.drtheory.companion.api.v0.ui.DataPalettes;
import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.api.v0.ui.UiAnchor;
import com.drtheory.companion.api.v0.ui.UiContribution;
import com.drtheory.companion.api.v0.ui.UiInput;
import com.drtheory.companion.api.v0.ui.UiNode;
import com.drtheory.companion.api.v0.ui.UiSurface;
import com.drtheory.companion.core.domain.dungeon.DungeonModifier;
import com.drtheory.companion.core.domain.dungeon.DungeonModifiers;
import com.drtheory.companion.core.domain.dungeon.KeyTotals;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.platform.Screens;
import com.drtheory.companion.platform.item.DrItem;
import com.drtheory.companion.platform.item.DrTags;
import com.drtheory.companion.ui.CoreTokens;
import com.drtheory.companion.ui.PanelDraw;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import org.jspecify.annotations.Nullable;

/**
 * The key builder: a side panel beside DR's Dungeoneer modifier page. It lists the page's modifiers (loot, damage, stack, rarity and the
 * wiki's difficulty), lets the player stack them into a named key, shows the key's totals and copies the key's party message to the clipboard
 * (the player pastes it into chat: the mod never sends a message). Keys are per dungeon and kept by {@link KeyStore}; the player's earlier runs
 * show in the same list, read only ({@link PastRuns}).
 */
final class KeyPanel {

    static final Id PANEL = Id.of("dungeon", "keys");
    /** The frame layer that labels the modifiers still to buy. */
    static final Id BUY = Id.of("dungeon", "keys_to_buy");
    /** The page's container title. */
    private static final String TITLE = "Dungeoneer";

    private static final String DUNGEON_MODIFIER = "DUNGEON_MODIFIER";
    /**
     * Column x positions inside a row: the name runs from {@code TICK_W + 14} up to the difficulty (room for the longest wiki
     * name, "Monster Critical Hit Chance"); the damage column ends before {@code ROW_W}.
     */
    static final int COL_DIFF = 176, COL_LOOT = 238, COL_DMG = 270;

    static final int ROW_W = 300, ROW_H = 11, TICK_W = 10;
    /** The widest a text line in the panel may be, in letters (6 px each at most): longer ones wrap. */
    static final int MAX_CHARS = ROW_W / 6;

    private static final int BAR_W = 5;
    /** The key list's drawn width (the panel may be narrower than {@link #ROW_W}); the scroll bar's hit test reads it. */
    private static int keysWidth = ROW_W;
    /** The key list shows this many keys at once. */
    static final int KEYS_SHOWN = 5;
    /** The panel ends at least this many pixels above the screen's bottom. */
    static final int BOTTOM_MARGIN = 8;

    private static final int MIN_ROWS = 5;
    private static final long RESCAN_MS = 400;

    // ---- the page being shown (render thread only)
    private static @Nullable Screen scanned;
    private static long scannedAt;
    private static int tier;
    private static List<DungeonModifier> page = List.of();
    private static List<DungeonModifier> wiki = List.of();
    /** The page's modifier items (by identity) and the type each stands for: what the slot highlight looks up. */
    private static Map<ItemStack, String> pageTypes = new IdentityHashMap<>();

    private static ItemScan.Bag bag = new ItemScan.Bag(Map.of(), List.of());
    /** The have / need of the key shown; null when no key is shown. */
    private static HaveNeed.@Nullable Result have;

    // ---- what the player chose
    /** Index in own keys, then in the past runs; -1 none. */
    private static int selected = -1;

    private static DungeonModifier.Sort sort = DungeonModifier.Sort.DIFFICULTY;
    private static boolean reversed;
    private static int scroll;
    private static int keyScroll;
    private static boolean barDrag;
    private static int seenSelected = -2;
    /** The name being typed: kept apart from the stored name so an emptied field can be retyped. */
    private static @Nullable String draft;

    private static int draftIndex = -1;
    private static String draftStored = "";
    private static final Set<String> TICKED = new LinkedHashSet<>();
    private static boolean confirmDelete;
    private static int sendPart;
    private static @Nullable CompletableFuture<List<PastRuns.Past>> past;

    private KeyPanel() {}

    static void register(ModuleContext ctx) {
        ctx.ui()
                .contribute(UiContribution.of(
                                PANEL,
                                UiSurface.SCREEN_SIDE,
                                UiAnchor.at(UiAnchor.Edge.TOP_RIGHT),
                                5,
                                () -> panel(Minecraft.getInstance().gui.screen()))
                        .onScreens(KeyPanel::applies)
                        .withInput(input()));
        ctx.ui()
                .contribute(UiContribution.of(
                                BUY,
                                UiSurface.SCREEN_SIDE,
                                UiAnchor.fill(),
                                11,
                                () -> new UiNode.Canvas(
                                        "keys-to-buy",
                                        UiNode.Canvas.FRAME,
                                        UiNode.Canvas.FRAME,
                                        (p, w, h, pt) -> drawToBuy(
                                                p, Minecraft.getInstance().gui.screen())))
                        .onScreens(KeyPanel::applies));
        ctx.lifecycle().onReset("dungeon-keys", KeyPanel::reset);
    }

    /** The label's scale on a slot (as the shop's price): small enough for "x12" in the 16 px of the slot. */
    private static final float BUY_SCALE = 0.6F;

    /** Draws the high-contrast badge after the container has submitted the modifier icons. */
    private static void drawToBuy(Painter p, @Nullable Screen screen) {
        HaveNeed.Result current = have;
        if (screen != scanned
                || !(screen instanceof AbstractContainerScreen<?> container)
                || current == null
                || pageTypes.isEmpty()) return;
        int left = Screens.left(screen), top = Screens.top(screen);
        for (Slot slot : container.getMenu().slots) {
            String type = pageTypes.get(slot.getItem());
            if (type == null) continue;
            HaveNeed.Row row = current.row(type);
            if (row == null || row.toBuy() <= 0) continue;
            int x = left + slot.x, y = top + slot.y;
            p.outline(x - 1, y - 1, 18, 18, CoreTokens.AMBER);
            Component label = Component.literal("x" + row.toBuy());
            int labelWidth = (int) Math.ceil(p.width(label) * BUY_SCALE);
            int labelHeight = (int) Math.ceil(p.lineHeight() * BUY_SCALE);
            int labelX = x + 1, labelY = y + 1;
            p.fill(x, y, Math.min(16, labelWidth + 2), labelHeight + 2, CoreTokens.SCRIM_75);
            p.pushScale(labelX, labelY, BUY_SCALE);
            p.text(label, labelX, labelY, CoreTokens.AMBER, true);
            p.popScale();
        }
    }

    static void reset() {
        scanned = null;
        pageTypes = new IdentityHashMap<>();
        have = null;
        bag = new ItemScan.Bag(Map.of(), List.of());
        past = null;
        selected = -1;
        seenSelected = -2;
        keyScroll = 0;
        barDrag = false;
        draft = null;
        TICKED.clear();
        sendPart = 0;
    }

    // ------------------------------------------------------------------ the page

    /** Whether the panel docks to {@code s}: the Dungeoneer window, with the setting on. */
    static boolean applies(Screen s) {
        explain(s);
        return DungeonSettings.KEY_BUILDER.get()
                && s instanceof AbstractContainerScreen<?>
                && isDungeoneer(s.getTitle().getString());
    }

    /** Whether a container title is the Dungeoneer's (DR puts window art glyphs into the title). */
    static boolean isDungeoneer(String title) {
        // Only the letters count: DR's titles also carry window-art glyphs and spacing characters around the name.
        return title.replaceAll("[^A-Za-z]", "").equalsIgnoreCase(TITLE);
    }

    private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger("DRT Companion dungeon");
    private static @Nullable Screen logged;

    /** One log line per opened window whose title mentions a dungeon: why the key builder shows or not. */
    private static void explain(Screen s) {
        if (s == logged || !(s instanceof AbstractContainerScreen<?> cs)) return;
        String title = s.getTitle().getString();
        if (!title.toLowerCase(java.util.Locale.ROOT).contains("dungeon")) return;
        logged = s;
        StringBuilder odd = new StringBuilder();
        title.codePoints()
                .filter(c -> c < 0x20 || c > 0x7E)
                .limit(24)
                .forEach(c -> odd.append(String.format(" U+%04X", c)));
        int items = 0, mods = 0;
        String type = "";
        Minecraft mc = Minecraft.getInstance();
        for (Slot slot : cs.getMenu().slots) {
            if (mc.player == null || slot.container == mc.player.getInventory() || !slot.hasItem()) continue;
            items++;
            if (DUNGEON_MODIFIER.equals(tag(slot.getItem(), DrTags.TYPE))) {
                mods++;
                type = tag(slot.getItem(), DrTags.DUNGEON_TYPE);
            }
        }
        LOGGER.info(
                "[dungeon] key builder: title '{}' (other chars:{}), setting {}, matches {}, items {}, modifiers {}, dungeon {}",
                title.replaceAll("[^ -~]", "?"),
                odd,
                DungeonSettings.KEY_BUILDER.get(),
                isDungeoneer(title),
                items,
                mods,
                type);
    }

    /** The modifiers of the open page, re-read a few times a second (the items arrive after the window). */
    private static void scan(Screen s) {
        long now = System.currentTimeMillis();
        if (s == scanned && now - scannedAt < RESCAN_MS) return;
        if (s != scanned) {
            scroll = 0;
            barDrag = false;
            TICKED.clear();
        }
        scanned = s;
        scannedAt = now;
        Minecraft mc = Minecraft.getInstance();
        AbstractContainerScreen<?> cs = (AbstractContainerScreen<?>) s;
        List<ItemStack> items = new ArrayList<>();
        for (Slot slot : cs.getMenu().slots)
            if (mc.player != null && slot.container != mc.player.getInventory() && slot.hasItem())
                items.add(slot.getItem());
        int t = 0;
        for (ItemStack st : items)
            if (DUNGEON_MODIFIER.equals(tag(st, DrTags.TYPE))) {
                t = PastRuns.tierOf(tag(st, DrTags.DUNGEON_TYPE).replace('_', ' '));
                if (t > 0) break;
            }
        if (t == 0) {
            page = List.of();
            pageTypes = new IdentityHashMap<>();
            return;
        }
        if (t != tier) {
            tier = t;
            selected = -1;
            seenSelected = -2;
            keyScroll = 0;
            sendPart = 0;
        }
        wiki = DungeonModifiers.forTier(tier);
        List<DungeonModifier> mods = new ArrayList<>();
        Map<ItemStack, String> types = new IdentityHashMap<>();
        for (ItemStack st : items) {
            if (!DUNGEON_MODIFIER.equals(tag(st, DrTags.TYPE))) continue;
            DungeonModifier m = ModPage.fromItem(
                    st.getHoverName().getString(),
                    tag(st, DrTags.MODIFIER_TYPE),
                    tag(st, DrTags.RARITY),
                    lore(st),
                    wiki);
            mods.add(m);
            types.put(st, m.type());
        }
        page = mods;
        pageTypes = types;
        bag = ItemScan.bag(mc, tier);
    }

    private static List<String> lore(ItemStack st) {
        ItemLore lore = st.get(DataComponents.LORE);
        List<String> out = new ArrayList<>();
        if (lore != null) for (Component c : lore.lines()) out.add(c.getString());
        return out;
    }

    // ------------------------------------------------------------------ what is shown

    /** The key being shown: an own key, or a past run's. */
    private record Shown(String name, Map<String, Integer> mods, boolean own, List<String> unknown) {}

    private static List<KeyStore.Key> keys() {
        return KeyStore.of(tier);
    }

    private static List<PastRuns.Past> pastOfTier() {
        if (past == null) past = CompletableFuture.supplyAsync(PastRuns::load).exceptionally(failure -> List.of());
        List<PastRuns.Past> out = new ArrayList<>();
        for (PastRuns.Past p : past.getNow(List.of())) if (p.tier() == tier) out.add(p);
        return out;
    }

    private static @Nullable Shown shown() {
        List<KeyStore.Key> own = keys();
        if (selected >= 0 && selected < own.size()) {
            KeyStore.Key k = own.get(selected);
            return new Shown(k.name(), k.mods(), true, List.of());
        }
        List<PastRuns.Past> p = pastOfTier();
        int i = selected - own.size();
        if (selected >= own.size() && i < p.size())
            return new Shown(p.get(i).label(), p.get(i).mods(), false, p.get(i).unknown());
        return null;
    }

    private static @Nullable UiNode panel(@Nullable Screen s) {
        if (s == null || !applies(s)) {
            past = null;
            pageTypes = new IdentityHashMap<>();
            return null;
        }
        try {
            scan(s);
            UiNode n = page.isEmpty() ? FRONT : panel(view());
            report(s, page.isEmpty() ? "front page hint" : "T" + tier + ", " + page.size() + " modifiers", null);
            return n;
        } catch (RuntimeException e) {
            report(s, "failed", e);
            throw e;
        }
    }

    /** The Dungeoneer's first page (no modifiers on it): where the key builder appears. */
    private static final UiNode FRONT = new UiNode.Panel(
            Component.literal("§lDUNGEON KEY"),
            List.of(UiNode.Line.of("§7Open a dungeon's modifiers", ""), UiNode.Line.of("§7to plan a key.", "")));

    private static @Nullable Screen reported;
    private static String reportedWhat = "";

    /** One log line per window and outcome: what the panel showed, or why building it failed. */
    private static void report(Screen s, String what, @Nullable RuntimeException e) {
        if (s == reported && what.equals(reportedWhat)) return;
        reported = s;
        reportedWhat = what;
        if (e == null) LOGGER.info("[dungeon] key builder panel: {}", what);
        else LOGGER.warn("[dungeon] key builder panel failed", e);
    }

    /** One table row. */
    record RowView(DungeonModifier mod, int quantity, boolean ticked, String have) {}

    /** What the panel shows: plain values, so the node tree is built without the game. */
    record View(
            int tier,
            List<String> options,
            int ownKeys,
            int keyFrom,
            int selected,
            boolean own,
            boolean hasKey,
            String keyName,
            boolean confirmDelete,
            String sortLabel,
            List<RowView> rows,
            int from,
            int total,
            KeyTotals.Totals totals,
            List<String> unknown,
            String sendLabel,
            String sendHint,
            boolean canSend,
            String haveKey,
            String haveSummary,
            List<String> haveOffPlan) {}

    private static View view() {
        List<KeyStore.Key> own = keys();
        List<String> options = new ArrayList<>();
        for (KeyStore.Key k : own) options.add(k.name());
        for (PastRuns.Past p : pastOfTier()) options.add("§7" + p.label());
        if (selected >= options.size()) selected = options.isEmpty() ? -1 : 0;
        if (selected < 0 && !own.isEmpty()) selected = 0;
        if (selected != seenSelected) {
            seenSelected = selected;
            if (selected >= 0) keyScroll = Math.max(selected - KEYS_SHOWN + 1, Math.min(keyScroll, selected));
        }
        keyScroll = Math.max(0, Math.min(keyScroll, options.size() - KEYS_SHOWN));
        Shown sh = shown();
        Map<String, Integer> q = sh == null ? Map.of() : sh.mods();
        List<DungeonModifier> sorted = DungeonModifier.sorted(page, sort, reversed);
        List<String> msgs = sh == null ? List.of() : messages(sh);
        sendPart = msgs.isEmpty() ? 0 : Math.min(sendPart, msgs.size() - 1);
        have = sh == null ? null : HaveNeed.compute(q, bag.modifiers(), StorageStore.counts(tier), bag.keys());
        HaveNeed.Result h = have;
        List<String> off = new ArrayList<>();
        if (h != null)
            for (Map.Entry<String, Integer> e : h.offPlan().entrySet()) {
                DungeonModifier m = DungeonModifier.byType(page).get(e.getKey());
                off.add(KeyTotals.entry(e.getValue(), m == null ? e.getKey() : m.name()));
            }
        String send =
                copiedJustNow() ? "Copied" : msgs.size() > 1 ? "Copy " + (sendPart + 1) + "/" + msgs.size() : "Copy";
        View bare = viewOf(options, own.size(), sh, h, off, send, msgs.size(), List.of(), 0, sorted.size());
        int rows = Math.min(sorted.size(), rowsFit(fixedHeight(bare)));
        scroll = Math.max(0, Math.min(scroll, sorted.size() - rows));
        List<RowView> shownRows = new ArrayList<>();
        for (int i = scroll; i < scroll + rows; i++) {
            DungeonModifier m = sorted.get(i);
            int quantity = q.getOrDefault(m.type(), 0);
            HaveNeed.Row hr = h == null || quantity <= 0 ? null : h.row(m.type());
            shownRows.add(new RowView(m, quantity, TICKED.contains(m.type()), hr == null ? "" : hr.cell()));
        }
        return viewOf(options, own.size(), sh, h, off, send, msgs.size(), shownRows, scroll, sorted.size());
    }

    private static View viewOf(
            List<String> options,
            int ownKeys,
            @Nullable Shown sh,
            HaveNeed.@Nullable Result h,
            List<String> off,
            String send,
            int parts,
            List<RowView> rows,
            int from,
            int total) {
        Map<String, Integer> q = sh == null ? Map.of() : sh.mods();
        return new View(
                tier,
                options,
                ownKeys,
                keyScroll,
                selected,
                sh != null && sh.own(),
                sh != null,
                sh == null ? "" : sh.name(),
                confirmDelete,
                sortLabel(),
                rows,
                from,
                total,
                KeyTotals.totals(q, DungeonModifier.byType(page)),
                sh == null ? List.of() : sh.unknown(),
                send,
                sendHint(q, parts),
                parts > 0,
                h == null ? "" : h.keyState(),
                h == null ? "" : h.summary(),
                off);
    }

    /** The grey line under Copy: what the button copies. */
    static String sendHint(Map<String, Integer> key, int parts) {
        int ticked = 0;
        for (String t : TICKED) if (key.containsKey(t)) ticked++;
        String what = ticked == 0
                ? "Copies the whole key; paste it in chat"
                : "Copies only the " + ticked + " ticked modifier" + (ticked > 1 ? "s" : "");
        return parts > 1 ? what + " in " + parts + " parts" : what;
    }

    /** How many rows fit under the panel's fixed part of {@code fixed} pixels (the panel docks at the container's top). */
    private static int rowsFit(int fixed) {
        Screen s = scanned;
        int screenH = Minecraft.getInstance().getWindow().getGuiScaledHeight();
        return rowsFit(screenH, s == null ? 0 : Screens.top(s), fixed);
    }

    /** The row count that ends the panel {@link #BOTTOM_MARGIN} above the screen's bottom, at least {@code MIN_ROWS}. */
    static int rowsFit(int screenH, int top, int fixed) {
        return Math.max(MIN_ROWS, (screenH - top - BOTTOM_MARGIN - fixed) / ROW_H);
    }

    /** The height of the panel for {@code v} without its rows: what the rows can not use. */
    static int fixedHeight(View v) {
        return height(panel(v));
    }

    private static final int FIELD_H = PanelDraw.ROW + 3, GRID_GAP = 3;

    /** The host's height of the node kinds the panel uses (see {@code UiItem.build}). */
    private static int height(UiNode n) {
        return switch (n) {
            case UiNode.Panel p -> {
                int h = 2 * PanelDraw.PAD + (p.title() == null ? 0 : PanelDraw.ROW);
                UiNode prev = null;
                for (UiNode c : p.children()) {
                    if (c instanceof UiNode.Grid && prev instanceof UiNode.Grid) h += GRID_GAP;
                    h += height(c);
                    prev = c;
                }
                yield h;
            }
            case UiNode.Grid g -> {
                int h = 0;
                for (UiNode c : g.children()) h = Math.max(h, height(c));
                yield h * ((g.children().size() + g.columns() - 1) / g.columns());
            }
            case UiNode.Canvas c -> c.height();
            case UiNode.Button b -> FIELD_H;
            case UiNode.Field f -> FIELD_H;
            default -> PanelDraw.ROW;
        };
    }

    private static String sortLabel() {
        String n = switch (sort) {
            case DIFFICULTY -> "Difficulty";
            case LOOT -> "Loot";
            case LOOT_PER_DIFFICULTY -> "Loot per difficulty";
            case RARITY -> "Rarity";
            case NAME -> "Name";
        };
        return "Sort: " + n + (reversed ? " ▲" : " ▼");
    }

    /** The party message(s) for what is shown: only the ticked modifiers when any is ticked. */
    private static List<String> messages(Shown sh) {
        List<String> entries = new ArrayList<>();
        Map<String, DungeonModifier> byType = DungeonModifier.byType(page);
        boolean onlyTicked = !TICKED.isEmpty();
        for (Map.Entry<String, Integer> e : sh.mods().entrySet()) {
            if (onlyTicked && !TICKED.contains(e.getKey())) continue;
            DungeonModifier m = byType.get(e.getKey());
            entries.add(KeyTotals.entry(e.getValue(), m == null ? e.getKey() : m.name()));
        }
        if (entries.isEmpty()) return List.of();
        return KeyTotals.messages(
                KeyTotals.prefix(DungeonSettings.KEY_PREFIX.get()), tier, sh.name(), entries, KeyTotals.LIMIT);
    }

    // ------------------------------------------------------------------ nodes

    static UiNode panel(View v) {
        List<UiNode> c = new ArrayList<>();
        if (v.options().isEmpty()) c.add(UiNode.Line.of("§7No keys for T" + v.tier() + " yet", ""));
        else keyList(v, c);
        if (v.own()) c.add(new UiNode.Field("name", nameState()));
        List<UiNode> acts = new ArrayList<>();
        acts.add(new UiNode.Button("add", Component.literal("New key")));
        if (v.own()) acts.add(new UiNode.Button("del", Component.literal(v.confirmDelete() ? "§cSure?" : "Delete")));
        else if (v.hasKey()) acts.add(new UiNode.Button("use", Component.literal("Use as new key")));
        c.add(new UiNode.Grid(acts.size(), acts));
        for (String u : v.unknown()) c.addAll(wrapped("§e", "unknown: " + u));
        c.add(new UiNode.Button(
                "sort",
                Component.literal(v.sortLabel()),
                Component.literal("Click: next order. Right-click: reverse.")));
        c.add(new UiNode.Canvas("head", ROW_W, ROW_H, header()));
        for (RowView r : v.rows()) c.add(row(r));
        if (v.total() > v.rows().size()) {
            c.add(new UiNode.Grid(
                    2,
                    List.of(
                            new UiNode.Button(
                                    "up",
                                    Component.literal("▲ " + (v.from() + 1) + "-"
                                            + (v.from() + v.rows().size()) + " of " + v.total())),
                            new UiNode.Button("down", Component.literal("▼")))));
        }
        c.add(UiNode.Line.of(
                "§7Loot multiplier", "§a" + KeyTotals.lootText(v.totals().lootMultiplier())));
        c.add(UiNode.Line.of("§7Monster damage", "§c+" + v.totals().damagePct() + "%"));
        c.add(UiNode.Line.of("§7Key fragments", "§f" + v.totals().fragments()));
        if (!v.haveSummary().isEmpty()) {
            c.addAll(wrapped("§7", v.haveKey()));
            c.addAll(wrapped("§f", v.haveSummary()));
            if (!v.haveOffPlan().isEmpty())
                c.addAll(wrapped("§e", "On key, not in plan: " + String.join(", ", v.haveOffPlan())));
        }
        c.add(new UiNode.Button(
                "send",
                Component.literal(v.canSend() ? v.sendLabel() : "§8" + v.sendLabel()),
                Component.literal(v.sendHint() + ". Tick modifiers to copy only those.")));
        c.addAll(wrapped("§7", v.sendHint()));
        c.add(UiNode.Line.of("§8click +1, right-click -1, wheel scrolls", ""));
        return new UiNode.Panel(Component.literal("§lDUNGEON KEY §7T" + v.tier()), c);
    }

    /** The letters of {@code s} that show (colour codes do not). */
    private static String plain(String s) {
        return s.replaceAll("§.", "");
    }

    /** {@code text} as lines of at most {@link #MAX_CHARS} letters in {@code colour}, split at spaces (a longer word is cut with "…"). */
    static List<UiNode> wrapped(String colour, String text) {
        List<UiNode> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (String word : text.split(" ")) {
            String w = plain(word).length() > MAX_CHARS ? plain(word).substring(0, MAX_CHARS - 1) + "…" : word;
            if (cur.length() > 0 && plain(cur.toString()).length() + 1 + plain(w).length() > MAX_CHARS) {
                out.add(UiNode.Line.of(colour + cur, ""));
                cur.setLength(0);
            }
            if (cur.length() > 0) cur.append(' ');
            cur.append(w);
        }
        if (cur.length() > 0) out.add(UiNode.Line.of(colour + cur, ""));
        return out;
    }

    /**
     * The keys (own first, then the past runs) in a box of {@code KEYS_SHOWN} rows with its own scroll bar: click a row to select
     * it, wheel or drag the bar to scroll.
     */
    private static void keyList(View v, List<UiNode> c) {
        int shown = Math.min(v.options().size(), KEYS_SHOWN);
        c.add(new UiNode.Canvas("keys", ROW_W, shown * ROW_H, CanvasDraw.hover((p, w, h, pt, mx, my) -> {
            keysWidth = w;
            int total = v.options().size();
            boolean bar = total > KEYS_SHOWN;
            int rowW = bar ? w - BAR_W - 1 : w;
            for (int i = 0; i < shown; i++) {
                int idx = v.keyFrom() + i;
                if (idx >= total) break;
                int y = i * ROW_H;
                boolean own = idx < v.ownKeys();
                if (idx == v.selected()) p.fill(0, y, rowW, ROW_H, CoreTokens.SEL);
                else if (mx >= 0 && mx < rowW && my >= y && my < y + ROW_H) p.fill(0, y, rowW, ROW_H, CoreTokens.HOVER);
                String label = v.options().get(idx);
                Component tag = Component.literal("read only");
                int reserved = own ? 8 : p.width(tag) + 12;
                p.text(Component.literal(trim(p, label, rowW - reserved)), 4, y + 2, CoreTokens.TEXT);
                if (!own) p.text(tag, rowW - 4 - p.width(tag), y + 2, CoreTokens.FAINT);
            }
            if (bar) {
                p.fill(w - BAR_W, 0, BAR_W, h, CoreTokens.HOVER);
                int th = Math.max(6, h * KEYS_SHOWN / total);
                int ty = (h - th) * v.keyFrom() / (total - KEYS_SHOWN);
                p.fill(w - BAR_W, ty, BAR_W, th, CoreTokens.MUTED);
            }
        })));
    }

    /** The key list's scroll for a bar grabbed at {@code y} (0 at the top of the box) among {@code total} keys. */
    static int barScroll(double y, int total) {
        int range = Math.max(0, total - KEYS_SHOWN);
        double f = y / (Math.min(total, KEYS_SHOWN) * ROW_H);
        return (int) Math.round(Math.max(0, Math.min(1, f)) * range);
    }

    /**
     * The name field's text. Typing is kept in {@link #draft} (an emptied field stays empty until a name is typed, and the
     * stored name changes only to a non-empty one), and the stored name is read when the text is asked: the node a focused
     * field was built from is older than the keys it edits.
     */
    private static UiNode.FieldState nameState() {
        return new UiNode.FieldState() {
            @Override
            public String text() {
                return nameText();
            }

            @Override
            public void set(String text) {
                rename(text);
            }
        };
    }

    /** What the name field shows: the draft while it belongs to the selected key, else the key's stored name. */
    static String nameText() {
        List<KeyStore.Key> own = keys();
        String stored =
                selected >= 0 && selected < own.size() ? own.get(selected).name() : "";
        if (draft != null && draftIndex == selected && draftStored.equals(stored)) return draft;
        draft = null;
        return stored;
    }

    private static CanvasDraw header() {
        return (p, w, h, pt) -> {
            int x = TICK_W + 14;
            p.text(Component.literal("Modifier"), x, 1, CoreTokens.FAINT);
            col(p, "Difficulty", column(COL_DIFF, w));
            col(p, "Loot", column(COL_LOOT, w));
            col(p, "Dmg", column(COL_DMG, w));
        };
    }

    /** The x of a column drawn at {@code base} in a {@link #ROW_W}-wide row, in a row {@code w} wide (never wider than ROW_W). */
    static int column(int base, int w) {
        return w >= ROW_W ? base : base * Math.max(0, w) / ROW_W;
    }

    private static void col(Painter p, String t, int x) {
        p.text(Component.literal(t), x, 1, CoreTokens.FAINT);
    }

    private static UiNode row(RowView r) {
        DungeonModifier m = r.mod();
        return new UiNode.Canvas("row:" + m.type(), ROW_W, ROW_H, CanvasDraw.hover((p, w, h, pt, mx, my) -> {
            boolean over = mx >= 0 && mx < w && my >= 0 && my < h;
            if (r.quantity() > 0) p.fill(0, 0, w, h, CoreTokens.SEL);
            else if (over) p.fill(0, 0, w, h, CoreTokens.HOVER);
            p.outline(1, 1, 7, 7, CoreTokens.MUTED);
            if (r.ticked()) p.fill(3, 3, 3, 3, CoreTokens.ACCENT);
            int x = TICK_W;
            p.text(Component.literal(r.quantity() > 0 ? r.quantity() + "x" : ""), x, 2, CoreTokens.VALUE);
            // The name takes the rarity's colour; stack limit and rarity are in the tooltip.
            int diff = column(COL_DIFF, w);
            p.text(Component.literal(trim(p, m.name(), diff - x - 16)), x + 14, 2, rarityColour(m.rarity()));
            p.text(Component.literal(difficultyLabel(m.difficulty())), diff, 2, difficultyColour(m.difficulty()));
            p.text(
                    Component.literal(String.format(Locale.ROOT, "+%.2f", m.loot())),
                    column(COL_LOOT, w),
                    2,
                    CoreTokens.GREEN);
            p.text(Component.literal(m.damage() + "%"), column(COL_DMG, w), 2, CoreTokens.RED_SOFT);
            if (over) {
                List<Component> tip = new ArrayList<>();
                tip.add(Component.literal(
                        "§f" + m.name() + " §7(" + m.rarity() + ", " + m.difficulty() + ", stack " + m.stack() + ")"));
                tip.add(Component.literal("§7" + (m.effect().isEmpty() ? "no wiki entry" : m.effect())));
                if (!r.have().isEmpty()) tip.add(Component.literal("§7Have / need: §f" + r.have()));
                p.hoverTooltip(tip, mx, my);
            }
        }));
    }

    private static String trim(Painter p, String s, int max) {
        String t = s;
        if (p.width(Component.literal(t)) <= max) return t;
        while (t.length() > 1 && p.width(Component.literal(t + "…")) > max) t = t.substring(0, t.length() - 1);
        return t + "…";
    }

    static String difficultyLabel(String d) {
        return switch (DungeonModifier.difficultyRank(d)) {
            case 1 -> "Low";
            case 2 -> "Medium";
            case 3 -> "High";
            case 4 -> "Very high";
            default -> "?";
        };
    }

    private static ColourToken difficultyColour(String d) {
        return switch (DungeonModifier.difficultyRank(d)) {
            case 1 -> CoreTokens.GREEN;
            case 2 -> CoreTokens.AMBER;
            case 3, 4 -> CoreTokens.RED_SOFT;
            default -> CoreTokens.FAINT;
        };
    }

    /** The rarity's data colour, the same as everywhere else in the mod ({@code Theme.rarity}). */
    private static ColourToken rarityColour(String r) {
        return DataPalettes.rarity(r);
    }

    // ------------------------------------------------------------------ actions

    private static void rename(String text) {
        List<KeyStore.Key> own = keys();
        if (selected < 0 || selected >= own.size()) return;
        draft = text;
        draftIndex = selected;
        String n = text.strip();
        draftStored = own.get(selected).name();
        if (n.isEmpty()) return;
        KeyStore.replace(tier, selected, own.get(selected).named(n));
        draftStored = n;
    }

    /** Adds {@code delta} to {@code type} in the shown own key; makes a key first when there is none. */
    static void change(String type, int delta) {
        List<KeyStore.Key> own = keys();
        if (selected < 0 || selected >= own.size()) {
            if (selected >= own.size()) return; // a past run is read only
            selected = KeyStore.add(new KeyStore.Key(tier, KeyStore.freshName(tier), Map.of()));
            own = keys();
        }
        DungeonModifier m = DungeonModifier.byType(page).get(type);
        int max = m == null ? 1 : m.stack();
        KeyStore.Key k = own.get(selected);
        int q = Math.max(0, Math.min(max, k.quantity(type) + delta));
        if (q == k.quantity(type)) return;
        KeyStore.replace(tier, selected, k.with(type, q));
        sendPart = 0;
    }

    private static void useAsNew() {
        Shown sh = shown();
        if (sh == null || sh.own()) return;
        Map<String, Integer> copy = new LinkedHashMap<>();
        Map<String, DungeonModifier> byType = DungeonModifier.byType(page);
        sh.mods().forEach((t, q) -> {
            DungeonModifier m = byType.get(t);
            copy.put(t, m == null ? q : Math.min(q, m.stack()));
        });
        selected = KeyStore.add(new KeyStore.Key(tier, KeyStore.freshName(tier), copy));
    }

    private static void send() {
        Shown sh = shown();
        if (sh == null) return;
        List<String> msgs = messages(sh);
        if (msgs.isEmpty()) return;
        int i = Math.min(sendPart, msgs.size() - 1);
        sendPart = (i + 1) % msgs.size();
        // Only the clipboard: the player pastes it into chat. The mod never sends chat or commands.
        Minecraft.getInstance().keyboardHandler.setClipboard(msgs.get(i));
        copiedAt = System.currentTimeMillis();
    }

    /** How long the button reads "Copied" after a click. */
    private static final long COPIED_MS = 1500;

    private static long copiedAt;

    private static boolean copiedJustNow() {
        return System.currentTimeMillis() - copiedAt < COPIED_MS;
    }

    /** Test hook: the key {@code index} of {@code t}'s keys is the selected one. */
    static void selectForTest(int t, int index) {
        tier = t;
        selected = index;
    }

    private static void selectKey(int index) {
        selected = index;
        sendPart = 0;
        confirmDelete = false;
    }

    static UiInput input() {
        return new UiInput() {
            @Override
            public boolean click(String key, double x, double y, int button) {
                if (!DungeonSettings.KEY_BUILDER.get()) return false;
                if (key.equals("keys")) {
                    int total = keys().size() + pastOfTier().size();
                    barDrag = total > KEYS_SHOWN && x >= keysWidth - BAR_W - 1;
                    if (barDrag) keyScroll = barScroll(y, total);
                    else {
                        int i = keyScroll + (int) (y / ROW_H);
                        if (i >= 0 && i < total) selectKey(i);
                    }
                    return true;
                }
                if (key.startsWith("row:")) {
                    String type = key.substring(4);
                    if (x < TICK_W) {
                        if (!TICKED.remove(type)) TICKED.add(type);
                    } else if (button == InputConstants.MOUSE_BUTTON_LEFT) change(type, 1);
                    else if (button == InputConstants.MOUSE_BUTTON_RIGHT) change(type, -1);
                    confirmDelete = false;
                    return true;
                }
                switch (key) {
                    case "add" -> {
                        selected = KeyStore.add(new KeyStore.Key(tier, KeyStore.freshName(tier), Map.of()));
                        sendPart = 0;
                    }
                    case "del" -> {
                        if (!confirmDelete) {
                            confirmDelete = true;
                            return true;
                        }
                        KeyStore.remove(tier, selected);
                        selected = Math.min(selected, keys().size() - 1);
                        sendPart = 0;
                    }
                    case "use" -> useAsNew();
                    case "sort" -> {
                        if (button == InputConstants.MOUSE_BUTTON_RIGHT) reversed = !reversed;
                        else sort = sort.next();
                    }
                    case "up" -> scroll = Math.max(0, scroll - (button == InputConstants.MOUSE_BUTTON_RIGHT ? 10 : 3));
                    case "down" -> scroll += button == InputConstants.MOUSE_BUTTON_RIGHT ? 10 : 3;
                    case "send" -> send();
                    default -> {
                        return false;
                    }
                }
                confirmDelete = false;
                return true;
            }

            @Override
            public boolean drag(String key, double x, double y, int button, double dx, double dy) {
                if (!key.equals("keys") || !barDrag) return false;
                keyScroll = barScroll(y, keys().size() + pastOfTier().size());
                return true;
            }

            @Override
            public boolean release(String key, double x, double y, int button) {
                barDrag = false;
                return false;
            }

            @Override
            public boolean scroll(String key, double x, double y, double amount) {
                if (!DungeonSettings.KEY_BUILDER.get()) return false;
                int d = (int) Math.signum(amount);
                if (key.equals("keys")) {
                    int lastPage = Math.max(0, keys().size() + pastOfTier().size() - KEYS_SHOWN);
                    keyScroll = Math.max(0, Math.min(lastPage, keyScroll - d));
                } else scroll = Math.max(0, scroll - d);
                return true;
            }

            @Override
            public boolean choose(String key, int index) {
                if (!"keys".equals(key)) return false;
                selectKey(index);
                return true;
            }
        };
    }

    /** A DR tag of {@code st} as text, empty when the item does not carry it. */
    static String tag(ItemStack st, String key) {
        String v = DrItem.str(st, key);
        return v == null ? "" : v;
    }
}
