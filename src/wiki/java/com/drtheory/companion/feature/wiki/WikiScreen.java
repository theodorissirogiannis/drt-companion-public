package com.drtheory.companion.feature.wiki;

import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.api.v0.ServiceRef;
import com.drtheory.companion.api.v0.ui.CanvasDraw;
import com.drtheory.companion.api.v0.ui.UiContribution;
import com.drtheory.companion.api.v0.ui.UiInput;
import com.drtheory.companion.api.v0.ui.UiNode;
import com.drtheory.companion.api.v0.ui.UiScreenModel;
import com.drtheory.companion.core.domain.world.WikiRanges;
import com.drtheory.companion.core.domain.world.WorldCatalog;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.core.io.Lang;
import com.drtheory.companion.feature.wiki.model.WikiContent;
import com.drtheory.companion.feature.wiki.model.WikiLine;
import com.drtheory.companion.feature.wiki.model.WikiState;
import com.drtheory.companion.feature.wiki.model.WikiText;
import com.drtheory.companion.platform.wiki.WikiEnv;
import com.drtheory.companion.platform.wiki.WikiEnvs;
import com.drtheory.companion.ui.CoreTokens;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * The wiki as a SCREEN contribution, drawn by the UI host. The views are the screen's tabs; the five list views (regions, tablets,
 * dungeons, tips, FAQ) are a search box over a list on the left and the selected entry's lines on the right; the Named elites page has
 * the search box and three filter buttons whose choices open in place under them; the Guild and Item Ranges pages have rows of buttons
 * over their lines. The lines (headings, places with a Mark button, items, table rows) and the Guild overview's grid are canvases in a
 * scroll region. {@link WikiState} keeps the view, the selections and the filters while the screen is closed; the search text starts
 * empty with each window.
 *
 * <p>The lines are built for a window {@link #PW} wide with a {@link #LIST_W} list, the width the host gives its frames.
 */
final class WikiScreen implements UiInput {

    static final Id ID = Id.of("wiki", "window");

    /** The key of the Wiki tab in the mod menu's tab row (after Dry). */
    static final String MENU_TAB = "wiki";

    /** The window width the lines are built for, the list's width, a list row's height and the width of the right pane's canvas. */
    static final int PW = 600, LIST_W = 150, ROW_H = 13, RIGHT_W = 420, FULL_W = 574, BODY_W = 588;

    /** The key prefix of the view tabs. */
    static final String VIEW = "view:";

    private static final WikiState STATE = new WikiState();

    private final WikiState st;
    private final Supplier<@Nullable WikiEnv> envs;
    /** The filter drop-down that is open (0 tier, 1 weapon, 2 armour), or -1. */
    private int openDrop = -1;

    /** Changes with each pick, so the right pane starts at the top again. */
    private int nonce;

    private @Nullable String sigOfLeft;
    private @Nullable String sigOfLines;
    private List<WikiLine> lines = List.of();
    private int canvasW = RIGHT_W;

    WikiScreen(WikiState st, Supplier<@Nullable WikiEnv> envs) {
        this.st = st;
        this.envs = envs;
    }

    /** Registers the screen's contribution; the environment comes from the host's {@link WikiEnvs} service. */
    static WikiScreen register(ModuleContext ctx, ServiceRef<WikiEnvs> service) {
        WikiScreen s = new WikiScreen(STATE, () -> {
            WikiEnvs provider = service.find();
            Minecraft mc = Minecraft.getInstance();
            return provider == null || mc == null ? null : provider.forFont(mc.font);
        });
        ctx.ui().contribute(UiContribution.screen(ID, 0, s::model, s));
        return s;
    }

    // ------------------------------------------------------------------ model

    private static Component lit(String s) {
        return Component.literal(s);
    }

    private static UiNode text(String s, com.drtheory.companion.api.v0.ColourToken token) {
        Component c = lit(s);
        return new UiNode.Line(() -> c, Component::empty, token, null);
    }

    UiScreenModel model() {
        Component title = lit(Lang.get("drtcompanion.wikiScreen.drtCompanionWiki2"));
        List<UiNode.Button> footer =
                List.of(new UiNode.Button(UiScreenModel.CLOSE, lit(Lang.get("drtcompanion.wikiScreen.close"))));
        WikiEnv env = envs.get();
        if (env == null) return new UiScreenModel(title, List.of(), null, MENU_TAB, text("", CoreTokens.FAINT), footer);
        syncLeft();
        List<UiScreenModel.Tab> tabs = new ArrayList<>();
        for (WikiState.View v : WikiState.VIEWS) tabs.add(new UiScreenModel.Tab(VIEW + v.id(), lit(v.label())));
        return new UiScreenModel(title, tabs, VIEW + st.view(), MENU_TAB, body(env), footer);
    }

    private String signature() {
        return String.join(
                "|",
                st.view(),
                String.valueOf(st.selected()),
                st.query(),
                String.valueOf(st.eliteTier()),
                String.valueOf(st.eliteWeapon()),
                String.valueOf(st.eliteArmor()),
                st.guildPage(),
                String.valueOf(st.guildTier()),
                String.valueOf(st.guildType()),
                st.rangeKind(),
                String.valueOf(st.rangeTier()),
                String.valueOf(st.rangeRarity()));
    }

    /** Rebuilds the list on the left when the view or the search changed. */
    private void syncLeft() {
        String sig = st.view() + "|" + st.query();
        if (!sig.equals(sigOfLeft)) {
            st.rebuildLeft();
            sigOfLeft = sig;
        }
    }

    private List<WikiLine> lines(WikiEnv env) {
        String sig = signature();
        if (!sig.equals(sigOfLines)) {
            lines = WikiContent.lines(st, env, PW, LIST_W);
            sigOfLines = sig;
        }
        return lines;
    }

    private UiNode.Field search() {
        return new UiNode.Field("search", new UiNode.FieldState() {
            @Override
            public String text() {
                return st.query();
            }

            @Override
            public void set(String text) {
                st.setQuery(text);
                st.rebuildLeft();
                sigOfLeft = st.view() + "|" + st.query();
                nonce++;
            }
        });
    }

    private UiNode body(WikiEnv env) {
        String view = st.view();
        String scroll = "right:" + view + ":" + nonce;
        return switch (view) {
            case "elites" -> new UiNode.Stack(eliteHeader(env), new UiNode.Scroll(scroll, linesCanvas(env)));
            case "guild" -> new UiNode.Stack(guildHeader(env), new UiNode.Scroll(scroll, guildBody(env)));
            case "ranges" -> new UiNode.Stack(rangeHeader(env), new UiNode.Scroll(scroll, linesCanvas(env)));
            default ->
                st.hasList()
                        ? new UiNode.Split(
                                new UiNode.Stack(search(), listView(env)),
                                LIST_W,
                                new UiNode.Scroll(scroll, linesCanvas(env)))
                        : new UiNode.Stack(
                                new UiNode.Grid(4, List.of(search())), new UiNode.Scroll(scroll, linesCanvas(env)));
        };
    }

    // ------------------------------------------------------------------ the list

    private UiNode listView(WikiEnv env) {
        List<UiNode.ListView.Row> rows = new ArrayList<>();
        List<Object> left = st.left();
        for (int i = 0; i < left.size(); i++) rows.add(new UiNode.ListView.Row("row:" + i, leftRow(env, left.get(i))));
        return new UiNode.ListView("list:" + st.view(), rows, st.selected(), ROW_H);
    }

    private UiNode leftRow(WikiEnv env, Object o) {
        String label, tag = "";
        if (o instanceof WikiDungeons.Dungeon d) {
            label = WikiText.tc(d.tier()) + d.name();
            tag = WikiText.tierTag(d.tier());
        } else if (st.view().equals("dungeons")) {
            label = "§e§l" + o;
        } else if (o instanceof WikiPages.TipSection
                || (o instanceof String && st.view().equals("tips"))) {
            int n = o instanceof WikiPages.TipSection ts ? st.tipMatches(ts) : st.tipMatchesAll();
            label = o instanceof String ? "§f§l" + o : "§f" + ((WikiPages.TipSection) o).name();
            tag = "§7" + n;
        } else if (o instanceof WikiPages.FaqSection || o instanceof String) {
            int n = o instanceof WikiPages.FaqSection fs ? st.faqMatches(fs) : st.faqMatchesAll();
            label = o instanceof String ? "§f§l" + o : "§f" + ((WikiPages.FaqSection) o).name();
            tag = "§7" + n;
        } else if (o instanceof WorldCatalog.Region r) {
            label = WikiText.tc(r.place().tier()) + r.place().name();
            tag = WikiText.tierTag(r.place().tier());
        } else {
            label = "§f" + ((WorldCatalog.Tablet) o).name();
        }
        Component name = lit(cut(env, label, LIST_W - 36)), right = lit(tag);
        return new UiNode.Line(() -> name, () -> right, CoreTokens.WHITE, CoreTokens.VALUE);
    }

    /** {@code s} cut to {@code max} pixels with an ellipsis. */
    static String cut(WikiEnv env, String s, int max) {
        if (env.width(s) <= max) return s;
        String t = s;
        while (t.length() > 1 && env.width(t + "…") > max) t = t.substring(0, t.length() - 1);
        if (t.endsWith("§")) t = t.substring(0, t.length() - 1);
        return t + "…";
    }

    // ------------------------------------------------------------------ the right pane

    private UiNode linesCanvas(WikiEnv env) {
        List<WikiLine> ls = lines(env);
        return new UiNode.Canvas(
                "lines", UiNode.Canvas.FILL, WikiLinesCanvas.height(ls), CanvasDraw.hover((p, w, h, pt, mx, my) -> {
                    canvasW = w;
                    WikiLinesCanvas.draw(p, w, ls, env, mx, my);
                }));
    }

    private UiNode guildBody(WikiEnv env) {
        if (!st.guildPage().equals(WikiState.OVERVIEW)) return linesCanvas(env);
        WikiGuild.Tier t = WikiGuild.tier(st.guildTier());
        if (t == null) return text(Lang.get("drtcompanion.wikiScreen.theGuildDataIs"), CoreTokens.WHITE);
        List<WikiLine> ls = lines(env);
        return new UiNode.Canvas(
                "guild",
                UiNode.Canvas.FILL,
                WikiGuildCanvas.height(t, ls, FULL_W),
                CanvasDraw.hover((p, w, h, pt, mx, my) -> WikiGuildCanvas.draw(p, w, t, ls, mx, my)));
    }

    // ------------------------------------------------------------------ the button rows

    private record Choice(String key, String label, boolean selected) {}

    /** A row of buttons as wide as the widest label needs, wrapping into more rows when the pane is narrow; the selected one is bold gold. */
    private UiNode buttons(WikiEnv env, List<Choice> choices) {
        int widest = 0;
        for (Choice c : choices) widest = Math.max(widest, env.width(c.label()));
        int cols = Math.max(1, Math.min(choices.size(), BODY_W / (widest + 14)));
        List<UiNode> out = new ArrayList<>();
        for (Choice c : choices)
            out.add(new UiNode.Button(c.key(), lit(c.selected() ? "§e§l" + c.label() : c.label())));
        return new UiNode.Grid(cols, out);
    }

    private UiNode guildHeader(WikiEnv env) {
        List<Choice> pages = new ArrayList<>();
        for (String page : List.of(WikiState.OVERVIEW, WikiState.STRUCTURES))
            pages.add(new Choice(
                    "gpage:" + page,
                    page.toUpperCase(Locale.ROOT),
                    st.guildPage().equals(page)));
        List<Choice> second = new ArrayList<>();
        if (st.guildPage().equals(WikiState.OVERVIEW)) {
            for (WikiGuild.Tier t : WikiGuild.tiers())
                second.add(
                        new Choice("gtier:" + t.tier(), "T" + t.tier() + " " + t.label(), st.guildTier() == t.tier()));
        } else {
            for (int i = 0; i < WikiGuild.TYPES.size(); i++)
                second.add(new Choice("gtype:" + i, WikiGuild.TYPES.get(i), st.guildType() == i));
        }
        return new UiNode.Grid(1, List.of(buttons(env, pages), buttons(env, second)));
    }

    private UiNode rangeHeader(WikiEnv env) {
        List<Choice> kinds = new ArrayList<>();
        for (WikiRanges.Kind k : WikiRanges.kinds())
            kinds.add(new Choice("rkind:" + k.id(), k.label(), st.rangeKind().equals(k.id())));
        List<Choice> second = new ArrayList<>();
        for (int n = 1; n <= 5; n++) second.add(new Choice("rtier:" + n, "T" + n, st.rangeTier() == n));
        for (int i = 0; i < WikiRanges.RARITIES.size(); i++) {
            String r = WikiRanges.RARITIES.get(i);
            second.add(new Choice(
                    "rrar:" + i, r.charAt(0) + r.substring(1).toLowerCase(Locale.ROOT), st.rangeRarity() == i));
        }
        return new UiNode.Grid(1, List.of(buttons(env, kinds), buttons(env, second)));
    }

    /** The search box and the three filter buttons; the open one's choices are buttons in a row under them. */
    private UiNode eliteHeader(WikiEnv env) {
        WikiState.EliteBar bar = st.eliteBar();
        List<UiNode> row = new ArrayList<>();
        row.add(search());
        for (int i = 0; i < 3; i++) {
            String label =
                    bar.names()[i] + ": " + bar.options().get(i).get(bar.chosen()[i]) + (openDrop == i ? " ▴" : " ▾");
            row.add(new UiNode.Button("drop:" + i, lit(bar.chosen()[i] != 0 ? "§e" + label : label)));
        }
        List<UiNode> col = new ArrayList<>();
        col.add(new UiNode.Grid(4, row));
        if (openDrop >= 0) {
            List<Choice> options = new ArrayList<>();
            List<String> opts = bar.options().get(openDrop);
            for (int i = 0; i < opts.size(); i++)
                options.add(new Choice("pick:" + openDrop + ":" + i, opts.get(i), i == bar.chosen()[openDrop]));
            col.add(buttons(env, options));
        }
        return new UiNode.Grid(1, col);
    }

    // ------------------------------------------------------------------ input

    @Override
    public boolean click(String key, double x, double y, int button) {
        if (button != InputConstants.MOUSE_BUTTON_LEFT) return false;
        if (key.equals("lines")) {
            WikiEnv env = envs.get();
            WorldCatalog.Place p = env == null ? null : WikiLinesCanvas.markAt(lines, canvasW, x, y);
            if (p == null) return false;
            env.toggleMark(p);
            return true;
        }
        if (key.startsWith(VIEW)) {
            st.setView(key.substring(VIEW.length()));
            openDrop = -1;
        } else if (key.startsWith("row:")) {
            st.select(Integer.parseInt(key.substring(4)));
        } else if (key.startsWith("drop:")) {
            int d = Integer.parseInt(key.substring(5));
            openDrop = openDrop == d ? -1 : d;
        } else if (key.startsWith("pick:")) {
            String[] parts = key.split(":");
            st.pickElite(st.eliteBar(), Integer.parseInt(parts[1]), Integer.parseInt(parts[2]));
            openDrop = -1;
        } else if (key.startsWith("gpage:")) {
            st.setGuildPage(key.substring(6));
        } else if (key.startsWith("gtier:")) {
            st.setGuildTier(Integer.parseInt(key.substring(6)));
        } else if (key.startsWith("gtype:")) {
            st.setGuildType(Integer.parseInt(key.substring(6)));
        } else if (key.startsWith("rkind:")) {
            st.setRangeKind(key.substring(6));
        } else if (key.startsWith("rtier:")) {
            st.setRangeTier(Integer.parseInt(key.substring(6)));
        } else if (key.startsWith("rrar:")) {
            st.setRangeRarity(Integer.parseInt(key.substring(5)));
        } else {
            return false;
        }
        nonce++;
        return true;
    }

    @Override
    public void closed() {
        st.newWindow();
        sigOfLeft = null;
        openDrop = -1;
    }

    /** The open filter drop-down (0 tier, 1 weapon, 2 armour), or -1. */
    int openDrop() {
        return openDrop;
    }
}
