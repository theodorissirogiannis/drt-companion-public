package com.drtheory.companion.app.menu;

import com.drtheory.companion.api.v0.Issue;
import com.drtheory.companion.api.v0.SettingsEntry;
import com.drtheory.companion.api.v0.SettingsPage;
import com.drtheory.companion.app.SafetyControl;
import com.drtheory.companion.app.host.Health;
import com.drtheory.companion.app.host.ModuleHost;
import com.drtheory.companion.app.host.ModuleInfo;
import com.drtheory.companion.app.host.ModuleNames;
import com.drtheory.companion.app.host.ModuleState;
import com.drtheory.companion.app.host.ModuleStates;
import com.drtheory.companion.core.config.CompanionConfig;
import com.drtheory.companion.core.config.Setting;
import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.core.diag.Perf;
import com.drtheory.companion.core.io.Lang;
import com.drtheory.companion.core.skills.SkillCatalog;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The rows of the Settings screen: one tab per module and its rows (data only). */
final class SettingsTable {

    private SettingsTable() {}

    /** kind 0 group header, 1 option (label + description), 2 stats section, 3 stats cell, 4 (unused),
     *  5 percentage stepper (left click up, right click down; key = config "ui" int), 6 debug session (key = folder name,
     *  delete at the right, two clicks), 7 note line, 8 text choice (click: next, right-click: previous; key "mapCaves"), 9 minimap choice
     *  (same clicks; key mmSize / mmZoom / mmLayer / mmOpacity, see MiniMapConfig), 10 HUD element visibility (same clicks; key = the Move HUD
     *  element id: Always / Only chat / Preview),
     *  24 a module of the Modules tab (key = module id; click: switch it, a crashed one has Re-enable at the right),
     *  15 a wipe (key = wipe id; Archive / Restore and Delete at the right). */
    record Row(
            int kind,
            String key,
            String label,
            String desc,
            String section,
            Setting<Boolean> setting,
            SettingsEntry entry,
            String needs) {
        Row(int kind, String key, String label, String desc, String section, Setting<Boolean> setting) {
            this(kind, key, label, desc, section, setting, null, null);
        }

        Row(int kind, String key, String label, String desc, String section) {
            this(kind, key, label, desc, section, null, null, null);
        }

        Row(
                int kind,
                String key,
                String label,
                String desc,
                String section,
                Setting<Boolean> setting,
                SettingsEntry entry) {
            this(kind, key, label, desc, section, setting, entry, null);
        }

        /** Whether the switch this row needs (its {@code needs} text, "Needs Restyle boss bars") is off: the row is greyed. */
        boolean gated() {
            return needs != null
                    && setting != null
                    && setting.gate() != null
                    && !setting.gate().get();
        }
    }

    /** The kinds of the rows a module's page declares beyond the toggle (the painter and the click handler switch on them). */
    static final int STEPPER = 30, CHOICE = 31, ACTION = 32, TEXT = 33, COLOUR = 34, CUSTOM = 35;

    /** An open health issue of the Diagnostics tab (key = the issue's id; its fix buttons are painted at the right). */
    static final int ISSUE = 36;

    /** The "Create bug report" button of the Diagnostics tab (opens the preview). */
    static final int BUG_REPORT = 37;

    /** A button of the Diagnostics tab that runs a safety action (key: {@code safe} or {@code bisect}). */
    static final int DIAG_ACTION = 38;

    /** A module's verbose-logging switch on the Diagnostics tab (key = the module id). */
    static final int VERBOSE = 39;

    /** The "Move HUD" button at the top of the HUD tab (opens the layout editor of the bound host). */
    static final int MOVE_HUD = 40;

    /** The Theme tab's own rows: the swatch cards of a group (key {@code darkCards} / {@code lightCards}), the preview, the hue slider. */
    static final int THEME_CARDS = 41, THEME_PREVIEW = 42, THEME_HUE = 43;

    /** Whether {@code kind} is one of the page-entry kinds drawn as "◀ value ▶" (or a text) at the right. */
    static boolean entryKind(int kind) {
        return kind >= STEPPER && kind <= CUSTOM;
    }

    /**
     * A settings tab: a module of the mod and its rows. {@code module} is the switch id of the module the tab follows
     * (null: the tab is always shown); a tab is hidden while the module, or a parent of it, is off. The switch itself is
     * on the Modules tab only.
     */
    record Category(String id, String title, List<Row> rows, String module) {
        Category(String id, String title, List<Row> rows) {
            this(id, title, rows, null);
        }
    }

    /** The group headings that belong to a child module: the group is hidden while that module does not run. */
    private static final Map<String, String> GROUP_MODULE = new java.util.HashMap<>();

    /** The rows of a module's page that need another module to run ({@code tab.key} to module id), from {@link SettingsEntry#requires}. */
    private static final Map<String, String> ROW_REQUIRES = new java.util.HashMap<>();

    /** The number of module pages the tabs were built from: a host that registered more since rebuilds them. */
    private static int builtFromPages = -1;

    /** The tabs the player sees: those whose module is on, and every tab that follows no module. */
    static List<Category> visibleCategories() {
        List<Category> out = new ArrayList<>();
        for (Category c : categories()) if (tabShown(c)) out.add(c);
        return out;
    }

    /** The tabs the player sees, each with the rows of the groups that run (what the search looks through). */
    static List<Category> shownCategories() {
        List<Category> out = new ArrayList<>();
        for (Category c : visibleCategories()) out.add(shown(c));
        return out;
    }

    static boolean tabShown(Category c) {
        return c.module() == null || ModuleTree.on(c.module());
    }

    /** The tab {@code id} when it is shown, else the Modules tab (always shown). */
    static Category shownCategory(String id) {
        Category c = category(id);
        return tabShown(c) ? c : category("modules");
    }

    /**
     * The rows of a tab the player can see: a group of a child module that does not run is left out, . The tab itself when nothing is left out.
     */
    static Category shown(Category c) {
        List<Row> rows = new ArrayList<>();
        boolean hide = false;
        for (Row r : c.rows()) {
            if (r.kind() == 0) {
                String m = GROUP_MODULE.get(c.id() + "." + r.key());
                hide = m != null && !ModuleTree.on(m);
            }
            String need = ROW_REQUIRES.get(c.id() + "." + r.key());
            if (need != null && !ModuleTree.on(need)) continue;
            if (!hide) rows.add(r);
        }
        return rows.size() == c.rows().size() ? c : new Category(c.id(), c.title(), rows, c.module());
    }

    private static final List<Category> CATEGORIES = new ArrayList<>();
    /** The folded groups, as {@code tab.group}; kept while the screen is closed. */
    private static final Set<String> FOLDED = new HashSet<>();

    /** The tabs, defined on first use. */
    static List<Category> categories() {
        if (builtFromPages != ModuleStates.settingsPages().size()) reset();
        define();
        refreshDiagnostics();
        return CATEGORIES;
    }

    private static Health shownHealth;
    private static long shownHealthVersion = -1;
    private static long shownStamp = -1;

    /** Changes when the Diagnostics rows would: an issue opened or closed, or a module's state moved. */
    static long diagnosticsStamp() {
        Health h = ModuleStates.health();
        long perf = Perf.measuring() ? Perf.last().seq() + 1 : 0;
        long mode = (SafetyControl.safe() ? 1 : 0) + (SafetyControl.bisecting() ? 2 : 0);
        return ((System.identityHashCode(h) * 31L + h.version()) * 1_000_003L + perf) * 4 + mode;
    }

    /** The Diagnostics tab lists what is open now: its rows are built again when {@link #diagnosticsStamp} moved. */
    private static void refreshDiagnostics() {
        Health h = ModuleStates.health();
        long stamp = diagnosticsStamp();
        if (h == shownHealth && h.version() == shownHealthVersion && stamp == shownStamp) return;
        int at = indexOf("diagnostics");
        if (at < 0) return;
        shownHealth = h;
        shownHealthVersion = h.version();
        shownStamp = stamp;
        String saved = tab;
        tab = "diagnostics";
        CATEGORIES.set(at, new Category("diagnostics", title("diagnostics"), diagnosticsRows(h)));
        tab = saved;
    }

    private static List<Row> diagnosticsRows(Health h) {
        List<Row> rows = new ArrayList<>();
        rows.add(new Row(BUG_REPORT, "bugReport", n("bugReport"), d("bugReport"), null));
        rows.add(opt("measurePerf", Settings.MEASURE_PERF));
        if (SafetyControl.safe())
            rows.add(new Row(7, "safeOn", Lang.get("drtcompanion.settings.diagnostics.safeOn.name"), null, null));
        else rows.add(new Row(DIAG_ACTION, "safe", n("safe"), d("safe"), null));
        rows.add(new Row(DIAG_ACTION, "bisect", n("bisect"), d("bisect"), null));
        Row perfHead = head("performance");
        String perfWait = n("performanceWait");
        if (Perf.measuring()) {
            rows.add(perfHead);
            List<String> lines = Perf.topLines(10);
            if (lines.isEmpty()) rows.add(new Row(7, "perf.wait", perfWait, null, null));
            for (int i = 0; i < lines.size(); i++) rows.add(new Row(7, "perf." + i, lines.get(i), null, null));
        }
        List<Issue> open = h.open();
        if (open.isEmpty()) rows.add(new Row(7, "none", n("none"), null, null));
        for (Issue.Severity sev :
                new Issue.Severity[] {Issue.Severity.ERROR, Issue.Severity.WARN, Issue.Severity.INFO}) {
            boolean head = false;
            for (Issue i : open) {
                if (i.severity() != sev) continue;
                if (!head) {
                    rows.add(head(
                            switch (sev) {
                                case ERROR -> "errors";
                                case WARN -> "warnings";
                                case INFO -> "notes";
                            }));
                    head = true;
                }
                String detail = i.detailKey() == null
                        ? null
                        : Lang.get(i.detailKey(), i.detailArgs().toArray());
                rows.add(new Row(
                        ISSUE,
                        i.id().toString(),
                        Lang.get(i.titleKey(), i.titleArgs().toArray()),
                        detail,
                        "diagnostics"));
            }
        }
        rows.add(head("modules"));
        rows.add(new Row(7, "verboseNote", n("verboseNote"), null, null));
        for (ModuleInfo m : ModuleStates.infos()) {
            if (m.id() == null || ModuleHost.CORE.equals(m.id())) continue;
            rows.add(new Row(VERBOSE, m.id().toString(), ModuleNames.of(m.id()) + ": " + n("verbose"), null, null));
            String reason = m.reason().isEmpty() ? "" : " (" + m.reason() + ")";
            rows.add(new Row(
                    7, "m." + m.id(), ModuleNames.of(m.id()) + ": " + stateText(m.state()) + reason, null, null));
        }
        return rows;
    }

    private static String stateText(ModuleState s) {
        return switch (s) {
            case ACTIVE -> Lang.get("drtcompanion.menu.mod.active");
            case CRASHED -> Lang.get("drtcompanion.menu.mod.crashed");
            case UNSATISFIED -> Lang.get("drtcompanion.menu.mod.missing");
            case DISABLED -> Lang.get("drtcompanion.menu.mod.off");
            default -> s.name();
        };
    }

    /** Forgets the tabs: they are built again, with the texts of the language now selected, at the next use. */
    static synchronized void reset() {
        CATEGORIES.clear();
        KEYS.clear();
        ROW_REQUIRES.clear();
        GROUP_MODULE.keySet().removeAll(PAGE_GROUPS);
        PAGE_GROUPS.clear();
        shownHealthVersion = -1;
        builtFromPages = -1;
    }

    /** The tab with this id, the first one when there is none. */
    static Category category(String id) {
        for (Category c : categories()) if (c.id().equals(id)) return c;
        return categories().get(0);
    }

    static boolean folded(String tab, String group) {
        return FOLDED.contains(tab + "." + group);
    }

    /** Folds a group, or opens it when it is folded. */
    static void toggleFold(String tab, String group) {
        if (!FOLDED.remove(tab + "." + group)) FOLDED.add(tab + "." + group);
    }

    /** The tab whose rows {@link #define} is building: row texts are looked up by {@code drtcompanion.settings.<tab>.<key>}. */
    private static String tab;

    /** Every text key the rows asked for (the lang test checks each exists and the file has no other settings keys). */
    static final Set<String> KEYS = new java.util.TreeSet<>();

    private static String text(String key, String part) {
        String k = "drtcompanion.settings." + tab + "." + key + "." + part;
        KEYS.add(k);
        return Lang.get(k);
    }

    /** The name of the row {@code key} of the tab being built (lang key {@code ....<key>.name}). */
    private static String n(String key) {
        return text(key, "name");
    }

    /** The description of the row {@code key} of the tab being built (lang key {@code ....<key>.desc}). */
    private static String d(String key) {
        return text(key, "desc");
    }

    /** The title of the tab {@code id} (lang key {@code drtcompanion.settings.<id>.title}). */
    private static String title(String id) {
        String k = "drtcompanion.settings." + id + ".title";
        KEYS.add(k);
        return Lang.get(k);
    }

    private static Row head(String key) {
        return new Row(0, key, n(key), null, null);
    }

    private static Row opt(String key) {
        return new Row(1, key, n(key), d(key), null);
    }

    /** A plain on/off row: the {@link Setting} is the one place that knows where the switch lives in the config. */
    private static Row opt(String key, Setting<Boolean> setting) {
        Setting<Boolean> gate = setting.gate();
        String needs = gate == null || "modules".equals(gate.category())
                ? null
                : Lang.get(
                        "drtcompanion.menu.needs",
                        Lang.get("drtcompanion.settings." + tab + "." + gate.key() + ".name"));
        String desc = d(key);
        SkillCatalog.Entry node = SkillCatalog.ofPassiveKey(key);
        if (node != null && !node.description().isEmpty()) desc = node.description();
        return new Row(1, key, n(key), desc, null, setting, null, needs);
    }

    /** A row whose texts come from an enum (the debug streams, the map layers and the advanced map settings), not from the lang file. */
    private static Row opt(String key, String label, String desc) {
        return new Row(1, key, label, desc, null);
    }

    private static Row opt(String key, Setting<Boolean> setting, String label, String desc) {
        return new Row(1, key, label, desc, null, setting);
    }

    /** A row of the Modules tab for an official module: its switch and, painted from the host, its state. */
    private static Row moduleRow(ModuleTree.Node nd) {
        String name = Lang.find("drtcompanion.settings.modules.m." + nd.name() + ".name") == null
                ? nd.id()
                : n("m." + nd.name());
        String desc = Lang.find("drtcompanion.settings.modules.m." + nd.name() + ".desc") == null
                ? null
                : d("m." + nd.name());
        return new Row(24, nd.id(), name, desc, nd.parent());
    }

    /** The keys of {@link #GROUP_MODULE} that came from a module's page, so a rebuild drops them. */
    private static final Set<String> PAGE_GROUPS = new HashSet<>();

    private static void define() {
        if (!CATEGORIES.isEmpty()) return;
        builtFromPages = ModuleStates.settingsPages().size();
        tab = "modules";
        List<Row> mods = new ArrayList<>();
        mods.add(new Row(7, "modulesNote", n("modulesNote"), null, null));
        mods.add(entryRow(CUSTOM, new SettingsEntry.Custom("uiHost", UiHostRow.running())));
        mods.add(opt("inventoryMenuButton", Settings.INVENTORY_MENU_BUTTON));
        for (ModuleTree.Node nd : ModuleTree.nodes()) mods.add(moduleRow(nd));
        mods.add(head("share"));
        mods.add(entryRow(CUSTOM, SettingsShare.exportRow()));
        mods.add(entryRow(CUSTOM, SettingsShare.importRow()));
        mods.add(entryRow(CUSTOM, SettingsShare.restoreRow()));
        CATEGORIES.add(new Category("modules", title("modules"), mods));

        CATEGORIES.add(themeTab());

        tab = "wipes";
        List<Row> wipes = new ArrayList<>();
        wipes.add(head("wipes"));
        wipes.add(new Row(7, "wipesNote", n("wipesNote"), null, null));
        wipes.add(new Row(7, "wipesNote2", n("wipesNote2"), null, null));
        wipes.add(new Row(7, "wipesNote3", n("wipesNote3"), null, null));
        wipes.add(new Row(16, "wipeStatus", "", null, null));
        CATEGORIES.add(new Category("wipes", title("wipes"), wipes));

        tab = "diagnostics";
        shownHealth = null;
        for (String key : List.of("errors", "warnings", "notes", "modules", "none"))
            n(key); // the rows are built per refresh
        CATEGORIES.add(new Category("diagnostics", title("diagnostics"), new ArrayList<>()));
        addPages();
    }

    /** The Theme tab: a base tab of the core (every jar has it), after Modules. */
    private static Category themeTab() {
        tab = "theme";
        List<Row> rows = new ArrayList<>();
        rows.add(new Row(THEME_PREVIEW, "preview", null, null, null));
        rows.add(head("dark"));
        rows.add(new Row(THEME_CARDS, "darkCards", null, null, null));
        rows.add(head("light"));
        rows.add(new Row(THEME_CARDS, "lightCards", null, null, null));
        rows.add(head("accent"));
        rows.add(new Row(THEME_HUE, "hue", n("hue"), null, null));
        rows.add(entryRow(COLOUR, new SettingsEntry.Colour("accentHex", Settings.THEME_ACCENT)));
        rows.add(entryRow(
                ACTION,
                new SettingsEntry.Action("accentReset", () -> CompanionConfig.update(Settings.THEME_ACCENT, ""))));
        rows.add(opt("chroma", Settings.THEME_CHROMA));
        return new Category("theme", title("theme"), rows);
    }

    /** The row of a page entry: the texts are {@code drtcompanion.settings.<page>.<key>.name / .desc}, read with {@link #tab} set to the page. */
    @SuppressWarnings("unchecked")
    private static Row pageRow(SettingsEntry e) {
        return switch (e) {
            case SettingsEntry.Header h -> head(h.key());
            case SettingsEntry.Note n -> new Row(7, n.key(), n(n.key()), null, null);
            case SettingsEntry.Toggle t -> {
                if (!(t.setting() instanceof Setting<?> st) || !(st.stored() instanceof Boolean))
                    throw new IllegalArgumentException("not a boolean host setting: " + t.key());
                yield opt(t.key(), (Setting<Boolean>) st);
            }
            case SettingsEntry.Stepper st -> entryRow(STEPPER, st);
            case SettingsEntry.Choice c -> entryRow(CHOICE, c);
            case SettingsEntry.Action a -> entryRow(ACTION, a);
            case SettingsEntry.Text t -> entryRow(TEXT, t);
            case SettingsEntry.Colour c -> entryRow(COLOUR, c);
            case SettingsEntry.Custom c -> entryRow(CUSTOM, c);
        };
    }

    private static Row entryRow(int kind, SettingsEntry e) {
        if (e instanceof SettingsEntry.Custom c && c.cell().label() != null)
            return new Row(kind, e.key(), c.cell().label(), c.cell().desc(), tab, null, e);
        return new Row(kind, e.key(), n(e.key()), d(e.key()), tab, null, e);
    }

    /**
     * Adds what the modules' pages declare: a page without {@code joins} is a tab placed before the tab it names
     * (before Modules when none), a page with {@code joins} is a group of that tab placed before its {@code beforeGroup}.
     */
    @SuppressWarnings("unchecked")
    private static void addPages() {
        List<SettingsPage> pages = new ArrayList<>(ModuleStates.settingsPages());
        pages.sort(java.util.Comparator.comparingInt(SettingsPage::order)); // stable: ties keep registration order
        String saved = tab;
        for (SettingsPage p : pages) {
            String name = p.id().module();
            tab = name;
            List<Row> rows = new ArrayList<>();
            for (SettingsEntry e : p.entries()) {
                rows.add(pageRow(e));
                if (e.requires() != null)
                    ROW_REQUIRES.put(
                            joinsOrId(p, name) + "." + e.key(), e.requires().toString());
            }
            if (p.joins() == null) {
                if (rows.isEmpty()) continue; // nothing to set: a module without settings has no tab
                int at = indexOf(p.beforeGroup() != null ? p.beforeGroup() : "modules");
                CATEGORIES.add(
                        at < 0 ? CATEGORIES.size() : at,
                        new Category(name, title(name), rows, p.owner().toString()));
            } else {
                int ci = indexOf(p.joins());
                if (ci < 0) continue; // the host tab is not there (the core-only shape): the group has nowhere to go
                Category c = CATEGORIES.get(ci);
                List<Row> merged = new ArrayList<>(c.rows());
                int at = merged.size();
                for (int i = 0; i < merged.size(); i++)
                    if (merged.get(i).kind() == 0 && merged.get(i).key().equals(p.beforeGroup())) at = i;
                merged.addAll(at, rows);
                for (SettingsEntry e : p.entries())
                    if (e instanceof SettingsEntry.Header h) {
                        GROUP_MODULE.put(c.id() + "." + h.key(), p.owner().toString());
                        PAGE_GROUPS.add(c.id() + "." + h.key());
                    }
                CATEGORIES.set(ci, new Category(c.id(), c.title(), merged, c.module()));
            }
        }
        tab = saved;
        int hud = indexOf("hud");
        if (hud >= 0) {
            Category c = CATEGORIES.get(hud);
            List<Row> rows = new ArrayList<>(c.rows());
            rows.add(
                    0,
                    new Row(
                            MOVE_HUD,
                            "moveHud",
                            Lang.get("drtcompanion.menuButtons.moveHud"),
                            Lang.get("drtcompanion.settings.hud.moveHud.desc"),
                            null));
            CATEGORIES.set(hud, new Category(c.id(), c.title(), rows, c.module()));
        }
    }

    private static String joinsOrId(SettingsPage p, String name) {
        return p.joins() != null ? p.joins() : name;
    }

    private static int indexOf(String id) {
        for (int i = 0; i < CATEGORIES.size(); i++) if (CATEGORIES.get(i).id().equals(id)) return i;
        return -1;
    }

    /** The settings that have a plain on/off row on some tab (the settings test checks the rest are named). */
    static List<Setting<Boolean>> toggleSettings() {
        define();
        List<Setting<Boolean>> out = new ArrayList<>();
        for (Category c : CATEGORIES) for (Row r : c.rows()) if (r.setting() != null) out.add(r.setting());
        return out;
    }
}
