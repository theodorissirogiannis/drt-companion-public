package com.drtheory.companion.app.menu;

import static com.drtheory.companion.ui.Theme.ACCENT;
import static com.drtheory.companion.ui.Theme.BG;
import static com.drtheory.companion.ui.Theme.HOVER;
import static com.drtheory.companion.ui.Theme.ON;
import static com.drtheory.companion.ui.Theme.PANE;
import static com.drtheory.companion.ui.Theme.SEL;

import com.drtheory.companion.core.domain.Tier;
import com.drtheory.companion.core.io.Lang;
import com.drtheory.companion.feature.hud.StatPanel;
import com.drtheory.companion.feature.map.Waypoints;
import com.drtheory.companion.feature.wiki.WikiData;
import com.drtheory.companion.feature.wiki.WikiDungeons;
import com.drtheory.companion.feature.wiki.WikiGuild;
import com.drtheory.companion.feature.wiki.WikiRanges;
import com.drtheory.companion.feature.wiki.model.WikiContent;
import com.drtheory.companion.feature.wiki.model.WikiLine;
import com.drtheory.companion.feature.wiki.model.WikiState;
import com.drtheory.companion.feature.wiki.model.WikiText;
import com.drtheory.companion.platform.item.ItemIcons;
import com.drtheory.companion.ui.FitText;
import com.drtheory.companion.ui.ScrollBar;
import com.drtheory.companion.ui.Theme;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * DRT window → Wiki (button next to Settings). The views:
 *  - Regions: the regions on the left (tier coloured); the selected one on the right — its stronghold (location,
 *    rewards, tablets), outposts (size, tablet, sub-region), named elites seen there and sub-regions (mob tiers).
 *  - Tablets: every Fated Tablet, what it rewards, its odds, and which strongholds / outposts give it (their tiers
 *    are the tiers the tablet comes in).
 *  - Elites: every named elite by tier and level (filters: tier, weapon type, armour type; see EliteFilter), with where it spawns once DRT has seen it, and its two mythic pieces
 *    (icon, stat ranges, flavour) from DR's Mythics and Sets menu; the search also finds pieces and stats.
 *  - Dungeons: the five dungeons (tier, entrance, key, mount) with their challenges in play order (puzzles, locks, bosses with numbered phases
 *    and abilities; Mark sets a waypoint tagged with the dungeon's map world), and a Modifiers entry: how the Dungeoneer's modifiers work, the 23
 *    every dungeon lists by rarity and the 15 only the T5 lists by boss (wiki/dungeons.json, text in DungeonWikiText).
 *  - Guild: the webapp's Guild Village page. OVERVIEW: a T1-T5 selector, the recommended upgrade path on the left and the tier's building grid on the
 *    right (each building a tile with its icon and name, numbered in build order, glowing in its tier's colour when the path names it); STRUCTURES: the
 *    catalogue by type with costs, build times, limits, Rations and perks (wiki/guild.json, text in WikiGuildLines, rules and icons in WikiGuild).
 *  - Item Ranges: DR's min-max of every stat and attribute of a weapon class, armour slot or the crossbow at a tier's first and last level, for a
 *    chosen tier and rarity (wiki/item_ranges.json, built by scripts/itemdb from the items the mod recorded; lines in WikiRangeLines).
 *  - Trinkets, Orbs & Affixes, Food / Ores / Fish, Treasure scroll objectives, Ability artifacts: reference lists from
 *    DR's menus, tier-free where DR's text is the same at every tier.
 *  - Tips: the server's ">> TIP" chat messages (wiki/tips.json) by topic, "All topics" first, older wordings after the
 *    current ones.
 *  - FAQ: the DRT site's frequent questions (wiki/faq.json) by section, "All sections" first, counts following the search.
 * Every region, sub-region, stronghold, outpost and located elite has a Mark button: a waypoint on the HUD in the
 * tier's colour (Waypoints), removed within 32 blocks or with the same button (Unmark). The search box filters the
 * list on the left (and the Elites view) by any name inside.
 */
public class GuiWiki extends Screen {

    private static final int LIST_H = 13;

    /** The view, the selections and the elite filters, kept while the screen is closed. */
    private static final WikiState STATE = new WikiState();

    private record Hit(int x0, int y0, int x1, int y1, Runnable action) {}

    private final Screen parent;
    private int px, py, pw, ph, listW, scroll, listScroll;
    private final ScrollBar listBar = new ScrollBar(), rightBar = new ScrollBar();
    /** Content top: below the title and the (wrapping) row(s) of view tabs. */
    private int ct;

    private EditBox search;
    private final List<Hit> hits = new ArrayList<>();
    private WikiHost host;

    /** The filter drop-down that is open (0 tier, 1 weapon, 2 armour), or -1. Closed by a click outside it, Esc, or leaving the view. */
    private int openDrop = -1;

    public GuiWiki(Screen parent) {
        super(Component.literal(Lang.get("drtcompanion.wikiScreen.drtCompanionWiki")));
        this.parent = parent;
        STATE.newWindow();
    }

    @Override
    protected void init() {
        if (host == null) host = new WikiHost(font);
        pw = Math.min(width - 20, 600);
        ph = Math.min(height - 20, 340);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        listW = Math.max(140, pw / 4);
        ct = layoutTabs(null, -1, -1) + 4;
        int by = py + ph - 24;
        addRenderableWidget(Button.builder(
                        Component.literal(Lang.get("drtcompanion.wikiScreen.back")),
                        b -> minecraft.gui.setScreen(parent))
                .bounds(px + 6, by, 70, 18)
                .build());
        addRenderableWidget(Button.builder(
                        Component.literal(Lang.get("drtcompanion.wikiScreen.close")),
                        b -> minecraft.gui.setScreen(null))
                .bounds(px + pw - 8 - 70, by, 70, 18)
                .build());
        search = addRenderableWidget(new EditBox(
                font, px + 6, ct, listW - 6, 14, Component.literal(Lang.get("drtcompanion.wikiScreen.search"))));
        search.setHint(Component.literal(Lang.get("drtcompanion.wikiScreen.search2")));
        search.setValue(STATE.query());
        search.setResponder(s -> {
            STATE.setQuery(s);
            listScroll = 0;
            scroll = 0;
            STATE.rebuildLeft();
        });
        search.visible = !STATE.view().equals("guild") && !STATE.view().equals("ranges");
        search.setWidth(STATE.view().equals("elites") ? Math.min(listW - 6, 120) : listW - 6);
        STATE.rebuildLeft();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }

    /** The three filter drop-downs of the Named elites page, right of the search box: click a box to open its list, pick an entry. */
    private void drawEliteFilters(GuiGraphicsExtractor g, int mx, int my) {
        WikiState.EliteBar bar = STATE.eliteBar();
        String[] names = bar.names();
        List<List<String>> options = bar.options();
        int[] chosen = bar.chosen();
        int w = font.width("Armor: Chestplate") + 20, y = ct, x = search.getX() + search.getWidth() + 6;
        int[] xs = new int[3];
        int firstHit = hits.size();
        for (int i = 0; i < 3; i++) {
            xs[i] = x;
            boolean active = chosen[i] != 0,
                    isOpen = openDrop == i,
                    hov = mx >= x && mx < x + w && my >= y && my < y + 14;
            g.fill(x, y, x + w, y + 14, active ? 0xFF1E3A5F : hov || isOpen ? 0xFF334155 : Theme.ROW);
            g.fill(x, y + 12, x + w, y + 14, active ? ACCENT : 0xFF475569);
            g.text(
                    font,
                    FitText.cut(font, names[i] + ": " + options.get(i).get(chosen[i]), w - 18),
                    x + 6,
                    y + 3,
                    active ? 0xFFFFFFFF : 0xFFA0A8B8,
                    false);
            g.text(font, isOpen ? "▴" : "▾", x + w - 10, y + 3, 0xFFA0A8B8, false);
            int idx = i;
            hits.add(new Hit(x, y, x + w, y + 14, () -> openDrop = openDrop == idx ? -1 : idx));
            x += w + 4;
        }
        if (openDrop < 0) return;
        // The open list, drawn last so it covers the page. A click anywhere else closes it: that catch-all goes under
        // the three boxes
        // (so a box still toggles or switches lists) and over the rest of the page.
        int d = openDrop, rowH = 13, lx = xs[d], ly = y + 15;
        List<String> opts = options.get(d);
        int lh = opts.size() * rowH + 2;
        hits.add(firstHit, new Hit(0, 0, width, height, () -> openDrop = -1));
        g.nextStratum();
        g.fill(lx - 1, ly - 1, lx + w + 1, ly + lh + 1, 0xFF475569);
        g.fill(lx, ly, lx + w, ly + lh, 0xFF111827);
        for (int i = 0; i < opts.size(); i++) {
            int ry = ly + 1 + i * rowH;
            boolean sel = i == chosen[d], hov = mx >= lx && mx < lx + w && my >= ry && my < ry + rowH;
            if (sel) g.fill(lx, ry, lx + w, ry + rowH, 0xFF1E3A5F);
            else if (hov) g.fill(lx, ry, lx + w, ry + rowH, 0xFF334155);
            g.text(font, opts.get(i), lx + 6, ry + 3, sel ? 0xFFFFFFFF : 0xFFC7CDD8, false);
            int pick = i;
            hits.add(new Hit(lx, ry, lx + w, ry + rowH, () -> {
                STATE.pickElite(bar, d, pick);
                openDrop = -1;
                scroll = 0;
            }));
        }
    }

    @Override
    public boolean keyPressed(KeyEvent e) {
        if (openDrop >= 0 && e.key() == InputConstants.KEY_ESCAPE) {
            openDrop = -1;
            return true;
        }
        return super.keyPressed(e);
    }

    // ------------------------------------------------------------------ drawing

    private int rightX() {
        return STATE.hasList() ? px + listW + 8 : px + 6;
    }

    private int rightTop() {
        return STATE.view().equals("guild") || STATE.view().equals("ranges") ? ct + 36 : ct + 18;
    }

    private int bottom() {
        return py + ph - 30;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float pt) {
        hits.clear();
        listBar.hide();
        rightBar.hide();
        g.fill(px, py, px + pw, py + ph, BG);
        g.fill(px, py, px + 2, py + ph, ACCENT);
        g.text(font, Lang.get("drtcompanion.wikiScreen.drtCompanionWiki2"), px + 10, py + 8, StatPanel.VALUE, true);
        layoutTabs(g, mx, my);
        if (STATE.hasList()) drawList(g, mx, my);
        if (STATE.view().equals("guild")) drawGuildBars(g, mx, my);
        if (STATE.view().equals("ranges")) drawRangeBars(g, mx, my);
        drawRight(g, mx, my);
        if (STATE.view().equals("elites")) drawEliteFilters(g, mx, my); // after the page: its open list covers it
        super.extractRenderState(g, mx, my, pt);
    }

    /**
     * The view tabs in rows under the title, wrapping when the window is narrow. Draws them (and their click areas)
     * when g is given; returns the y below the last row.
     */
    private int layoutTabs(GuiGraphicsExtractor g, int mx, int my) {
        int x = px + 10, y = py + 21;
        for (WikiState.View v : WikiState.VIEWS) {
            String label = v.label();
            int w = font.width(label) + 12;
            if (x + w > px + pw - 8) {
                x = px + 10;
                y += 16;
            }
            if (g != null) {
                boolean sel = v.id().equals(STATE.view()), hov = mx >= x && mx < x + w && my >= y && my < y + 14;
                g.fill(x, y, x + w, y + 14, sel ? Theme.ROW : hov ? Theme.HOVER_STRONG : 0x40141923);
                if (sel) g.fill(x, y + 12, x + w, y + 14, ACCENT);
                g.text(font, label, x + 6, y + 3, sel ? 0xFFFFFFFF : 0xFFA0A8B8, false);
                String id = v.id();
                hits.add(new Hit(x, y, x + w, y + 14, () -> {
                    STATE.setView(id);
                    scroll = 0;
                    listScroll = 0;
                    openDrop = -1;
                    rebuildWidgets();
                }));
            }
            x += w + 4;
        }
        return y + 16;
    }

    private void drawList(GuiGraphicsExtractor g, int mx, int my) {
        int top = ct + 18, x0 = px + 6, x1 = px + listW;
        g.fill(x0, top - 2, x1, bottom(), PANE);
        int rows = (bottom() - top) / LIST_H;
        List<Object> left = STATE.left();
        listScroll = Math.max(0, Math.min(listScroll, Math.max(0, left.size() - rows)));
        for (int row = 0; row < rows && row + listScroll < left.size(); row++) {
            int i = row + listScroll, y = top + row * LIST_H;
            Object o = left.get(i);
            boolean sel = i == STATE.selected();
            boolean hov = mx >= x0 && mx < x1 && my >= y && my < y + LIST_H;
            if (sel) g.fill(x0, y, x1, y + LIST_H - 1, SEL);
            else if (hov) g.fill(x0, y, x1, y + LIST_H - 1, HOVER);
            String label;
            if (o instanceof WikiDungeons.Dungeon d) {
                label = WikiText.tc(d.tier()) + d.name();
                String tag = WikiText.tierTag(d.tier());
                StatPanel.text(g, font, tag, x1 - 10 - StatPanel.width(font, tag), y + 3, StatPanel.VALUE, false);
            } else if (STATE.view().equals("dungeons")) {
                label = "§e§l" + o;
            } else if (o instanceof WikiData.TipSection
                    || (o instanceof String && STATE.view().equals("tips"))) {
                int n = o instanceof WikiData.TipSection ts ? STATE.tipMatches(ts) : STATE.tipMatchesAll();
                label = (o instanceof String ? "§f§l" + o : "§f" + ((WikiData.TipSection) o).name());
                String cnt = "§7" + n;
                StatPanel.text(g, font, cnt, x1 - 10 - StatPanel.width(font, cnt), y + 3, StatPanel.VALUE, false);
            } else if (o instanceof WikiData.FaqSection || o instanceof String) {
                int n = o instanceof WikiData.FaqSection fs ? STATE.faqMatches(fs) : STATE.faqMatchesAll();
                label = (o instanceof String ? "§f§l" + o : "§f" + ((WikiData.FaqSection) o).name());
                String cnt = "§7" + n;
                StatPanel.text(g, font, cnt, x1 - 10 - StatPanel.width(font, cnt), y + 3, StatPanel.VALUE, false);
            } else if (o instanceof WikiData.Region r) {
                label = WikiText.tc(r.place().tier()) + r.place().name();
                String tag = WikiText.tierTag(r.place().tier());
                StatPanel.text(g, font, tag, x1 - 10 - StatPanel.width(font, tag), y + 3, StatPanel.VALUE, false);
            } else {
                label = "§f" + ((WikiData.Tablet) o).name();
            }
            g.text(font, FitText.cut(font, label, listW - 36), x0 + 5, y + 2, 0xFFFFFFFF, false);
            hits.add(new Hit(x0, y, x1, y + LIST_H, () -> {
                STATE.select(i);
                scroll = 0;
            }));
        }
        listBar.update(x1 - ScrollBar.W - 2, top, bottom() - top - 2, left.size(), rows, listScroll);
        listBar.draw(g, mx, my);
    }

    private void drawRight(GuiGraphicsExtractor g, int mx, int my) {
        int x0 = rightX(), x1 = px + pw - 6, top = rightTop(), bot = bottom();
        g.fill(x0, top - 2, x1, bot, PANE);
        if (STATE.view().equals("guild") && STATE.guildPage().equals(WikiState.OVERVIEW)) {
            drawGuildOverview(g, mx, my, x0, x1, top, bot);
            return;
        }
        List<WikiLine> lines = WikiContent.lines(STATE, host, pw, listW);
        int total = 0;
        for (WikiLine l : lines) total += l.height();
        int viewH = bot - top - 4;
        scroll = Math.max(0, Math.min(scroll, Math.max(0, total - viewH)));
        g.enableScissor(x0, top, x1, bot - 1);
        int y = top + 3 - scroll;
        int bw = 52;
        for (WikiLine l : lines) {
            int h = l.height();
            if (y + h >= top && y <= bot) {
                switch (l.kind()) {
                    case WikiLine.HEAD ->
                        StatPanel.text(g, font, "§l" + l.text(), x0 + 6, y + 2, StatPanel.MUTED, false);
                    case WikiLine.TEXT -> {
                        if (l.text().startsWith("      "))
                            StatPanel.text(g, font, l.text(), x0 + 6, y + 1, StatPanel.VALUE, false);
                        else g.text(font, FitText.cut(font, l.text(), x1 - x0 - 12), x0 + 6, y + 1, 0xFFFFFFFF, false);
                    }
                    case WikiLine.ITEM -> {
                        int tx = x0 + 6;
                        if (l.icon() != null) {
                            StatPanel.icon(g, ItemIcons.of(l.icon()), x0 + 14, y + 1, 1F);
                            tx = x0 + 34;
                        }
                        g.text(font, l.text(), tx, y + 1, 0xFFFFFFFF, false);
                        StatPanel.text(g, font, l.sub(), tx, y + 10, StatPanel.LABEL, false);
                    }
                    case WikiLine.PLACE -> {
                        boolean hov = mx >= x0 && mx < x1 && my >= y && my < y + h && my >= top && my < bot;
                        if (hov) g.fill(x0, y, x1, y + h - 1, HOVER);
                        int tw = x1 - x0 - 16 - bw;
                        if (l.chip() != null && !l.chip().isEmpty())
                            tw -= chips(g, l.chip(), x1 - 6 - bw - 6, y + (h - 12) / 2) + 6;
                        g.text(font, FitText.cut(font, l.text(), tw), x0 + 6, y + 2, 0xFFFFFFFF, false);
                        if (l.sub() != null)
                            StatPanel.text(
                                    g,
                                    font,
                                    FitText.cut(font, l.sub(), (int) (tw / StatPanel.TEXT)),
                                    x0 + 6,
                                    y + 12,
                                    StatPanel.LABEL,
                                    false);
                        boolean act = Waypoints.isActive(l.place());
                        int bx = x1 - 6 - bw, by = y + (h - 14) / 2;
                        boolean bhov = mx >= bx && mx < bx + bw && my >= by && my < by + 14 && my >= top && my < bot;
                        int rgb = 0xFF000000
                                | (l.place().tier() > 0
                                        ? Theme.tierText(Tier.of(l.place().tier()))
                                        : 0xAAAAAA);
                        g.fill(bx, by, bx + bw, by + 14, act ? 0xFF14532D : bhov ? 0xFF334155 : Theme.ROW);
                        g.fill(bx, by, bx + 2, by + 14, rgb);
                        String lab = act
                                ? Lang.get("drtcompanion.wikiScreen.marked")
                                : Lang.get("drtcompanion.wikiScreen.mark");
                        g.text(font, lab, bx + (bw - font.width(lab)) / 2 + 1, by + 3, act ? ON : Theme.TEXT, false);
                        WikiData.Place p = l.place();
                        if (by + 14 > top && by < bot)
                            hits.add(new Hit(bx, Math.max(by, top), bx + bw, Math.min(by + 14, bot), () -> {
                                Waypoints.toggle(p);
                            }));
                    }
                    case WikiLine.ROW -> {
                        int avail = x1 - x0 - 12, nameW = Math.min(avail / 3, 120), colW = (avail - nameW) / 2;
                        g.text(font, FitText.cut(font, l.text(), nameW - 4), x0 + 6, y + 1, 0xFFFFFFFF, false);
                        for (int c = 0; c < 2; c++)
                            g.text(
                                    font,
                                    FitText.cut(font, l.chip().get(c), colW - 4),
                                    x0 + 6 + nameW + c * colW,
                                    y + 1,
                                    0xFFFFFFFF,
                                    false);
                    }
                    default -> {}
                }
            }
            y += h;
        }
        g.disableScissor();
        rightBar.update(x1 - ScrollBar.W - 1, top, bot - top - 2, total, viewH, scroll);
        rightBar.draw(g, mx, my);
    }

    // ------------------------------------------------------------------ Guild tab

    private static final int PATH_W = 176;

    /** One button of a Guild bar; returns its width. */
    private int guildButton(
            GuiGraphicsExtractor g,
            int x,
            int y,
            String label,
            boolean sel,
            int accent,
            int mx,
            int my,
            Runnable action) {
        int w = font.width(label) + 12;
        boolean hov = mx >= x && mx < x + w && my >= y && my < y + 14;
        g.fill(x, y, x + w, y + 14, sel ? Theme.ROW : hov ? Theme.HOVER_STRONG : 0x40141923);
        if (sel) g.fill(x, y + 12, x + w, y + 14, accent);
        g.text(font, label, x + 6, y + 3, sel ? 0xFFFFFFFF : 0xFFA0A8B8, false);
        hits.add(new Hit(x, y, x + w, y + 14, action));
        return w + 4;
    }

    /** OVERVIEW / STRUCTURES, and under them the tier buttons (T1 Leather ...) or the structure types. */
    private void drawGuildBars(GuiGraphicsExtractor g, int mx, int my) {
        int x = px + 6;
        for (String page : List.of(WikiState.OVERVIEW, WikiState.STRUCTURES)) {
            String p = page;
            x += guildButton(
                    g,
                    x,
                    ct,
                    page.toUpperCase(java.util.Locale.ROOT),
                    STATE.guildPage().equals(page),
                    ACCENT,
                    mx,
                    my,
                    () -> {
                        STATE.setGuildPage(p);
                        scroll = 0;
                    });
        }
        x = px + 6;
        int y = ct + 18;
        if (STATE.guildPage().equals(WikiState.OVERVIEW)) {
            for (WikiGuild.Tier t : WikiGuild.tiers()) {
                int n = t.tier();
                x += guildButton(
                        g,
                        x,
                        y,
                        "T" + n + " " + t.label(),
                        STATE.guildTier() == n,
                        0xFF000000 | Theme.tierText(Tier.of(n)),
                        mx,
                        my,
                        () -> {
                            STATE.setGuildTier(n);
                            scroll = 0;
                        });
            }
        } else {
            for (int i = 0; i < WikiGuild.TYPES.size(); i++) {
                int idx = i;
                x += guildButton(g, x, y, WikiGuild.TYPES.get(i), STATE.guildType() == i, ACCENT, mx, my, () -> {
                    STATE.setGuildType(idx);
                    scroll = 0;
                });
            }
        }
    }

    // ------------------------------------------------------------------ Item Ranges tab

    /** The kind buttons (Sword ... Boots) and under them the tier and rarity buttons; each picks what the lines on the right show. */
    private void drawRangeBars(GuiGraphicsExtractor g, int mx, int my) {
        int x = px + 6;
        for (WikiRanges.Kind k : WikiRanges.kinds()) {
            String id = k.id();
            x += guildButton(g, x, ct, k.label(), STATE.rangeKind().equals(id), ACCENT, mx, my, () -> {
                STATE.setRangeKind(id);
                scroll = 0;
            });
        }
        x = px + 6;
        int y = ct + 18;
        for (int n = 1; n <= 5; n++) {
            int t = n;
            x += guildButton(
                    g, x, y, "T" + n, STATE.rangeTier() == n, 0xFF000000 | Theme.tierText(Tier.of(n)), mx, my, () -> {
                        STATE.setRangeTier(t);
                        scroll = 0;
                    });
        }
        x += 8;
        for (int i = 0; i < WikiRanges.RARITIES.size(); i++) {
            int idx = i;
            String r = WikiRanges.RARITIES.get(i);
            x += guildButton(
                    g,
                    x,
                    y,
                    r.charAt(0) + r.substring(1).toLowerCase(java.util.Locale.ROOT),
                    STATE.rangeRarity() == i,
                    ACCENT,
                    mx,
                    my,
                    () -> {
                        STATE.setRangeRarity(idx);
                        scroll = 0;
                    });
        }
    }

    /** The tile colour of a building kind (the webapp's greys and browns). */
    private static int tileColor(WikiGuild.Kind k) {
        return switch (k) {
            case HQ -> 0xFF6B4A2A;
            case FUNCTIONAL -> 0xFF553F26;
            case ROAD -> 0xFF3A404C;
            case HOUSE -> 0xFF4A5160;
            case RIVER -> 0xFF1F4E6B;
            case STORAGE -> 0xFF42362A;
            case OTHER -> 0xFF2B323F;
        };
    }

    /**
     * The overview: the recommended upgrade path on the left, the tier's grid on the right, both scrolling together. Like the webapp the grid is
     * re-centred on the HQ, a building named by the path glows in its tier's colour and carries its build-order number (green = new build, gold =
     * upgrade), and a building's name is on its tile when the tile is big enough (hover for any).
     */
    private void drawGuildOverview(GuiGraphicsExtractor g, int mx, int my, int x0, int x1, int top, int bot) {
        WikiGuild.Tier t = WikiGuild.tier(STATE.guildTier());
        if (t == null) {
            g.text(font, Lang.get("drtcompanion.wikiScreen.theGuildDataIs"), x0 + 6, top + 3, 0xFFFFFFFF, false);
            return;
        }
        List<WikiLine> lines = WikiContent.lines(STATE, host, pw, listW);
        int pathH = 0;
        for (WikiLine l : lines) pathH += l.height();
        WikiGuild.Grid gr = WikiGuild.grid(t);
        int gx = x0 + PATH_W + 10, availW = x1 - 8 - gx;
        int tile = Math.max(18, Math.min(26, availW / gr.cols()));
        int gridH = 14 + gr.rows() * tile;
        int total = Math.max(pathH, gridH) + 6, viewH = bot - top - 4;
        scroll = Math.max(0, Math.min(scroll, Math.max(0, total - viewH)));
        g.enableScissor(x0, top, x1, bot - 1);
        // the path
        int y = top + 3 - scroll;
        for (WikiLine l : lines) {
            if (l.kind() == WikiLine.HEAD)
                StatPanel.text(g, font, "§l" + l.text(), x0 + 6, y + 2, StatPanel.MUTED, false);
            else StatPanel.text(g, font, l.text(), x0 + 6, y + 1, StatPanel.VALUE, false);
            y += l.height();
        }
        // the grid
        int gy0 = top + 3 - scroll;
        StatPanel.text(
                g,
                font,
                Lang.get("drtcompanion.wikiScreen.tier") + t.tier() + Lang.get("drtcompanion.wikiScreen.layout"),
                gx,
                gy0 + 1,
                StatPanel.MUTED,
                false);
        gy0 += 14;
        for (int r = 0; r < gr.rows(); r++)
            for (int c = 0; c < gr.cols(); c++)
                g.fill(gx + c * tile, gy0 + r * tile, gx + (c + 1) * tile - 1, gy0 + (r + 1) * tile - 1, 0x40334155);
        Map<String, WikiGuild.Order> order = WikiGuild.order(t);
        List<Component> tip = null;
        for (WikiGuild.Building b : t.buildings()) {
            if (b.name().equals("Storage")) continue; // a legacy placeholder for the real storage yards
            int bx = gx + (b.x() - gr.minX()) * tile, by = gy0 + (b.y() - gr.minY()) * tile;
            int bw = b.w() * tile - 1, bh = b.h() * tile - 1;
            WikiGuild.Kind kind = WikiGuild.kind(b.name());
            WikiGuild.Order o = kind == WikiGuild.Kind.ROAD ? null : order.get(WikiGuild.norm(b.name()));
            String action = o == null ? null : WikiGuild.actionOf(o, b.id());
            g.fill(bx, by, bx + bw, by + bh, tileColor(kind));
            int edge = o != null ? 0xFF000000 | Theme.tierText(Tier.of(b.tier())) : 0x30FFFFFF;
            g.fill(bx, by, bx + bw, by + 1, edge);
            g.fill(bx, by + bh - 1, bx + bw, by + bh, edge);
            g.fill(bx, by, bx + 1, by + bh, edge);
            g.fill(bx + bw - 1, by, bx + bw, by + bh, edge);
            g.enableScissor(Math.max(bx, x0), Math.max(by, top), Math.min(bx + bw, x1), Math.min(by + bh, bot - 1));
            drawTileContent(g, b, bx, by, bw, bh, tile);
            if (o != null)
                StatPanel.text(
                        g,
                        font,
                        (action.equals("upgrade") ? "§e" : "§a") + o.n(),
                        bx + 2,
                        by + 2,
                        StatPanel.VALUE,
                        true);
            g.disableScissor();
            if (mx >= bx && mx < bx + bw && my >= by && my < by + bh && my >= top && my < bot && mx < x1) {
                tip = new ArrayList<>();
                tip.add(Component.literal(WikiGuild.display(b.name()) + " (T" + b.tier() + ")"));
                if (o != null)
                    tip.add(Component.literal("§7#" + o.n() + " — "
                            + (action.equals("upgrade") ? "upgrade" : Lang.get("drtcompanion.wikiScreen.newBuild"))));
                tip.add(Component.literal("§7" + b.w() + "x" + b.h()));
            }
        }
        g.disableScissor();
        rightBar.update(x1 - ScrollBar.W - 1, top, bot - top - 2, total, viewH, scroll);
        rightBar.draw(g, mx, my);
        if (tip != null) g.setComponentTooltipForNextFrame(font, tip, mx, my);
    }

    /** A tile's name only (small, wrapped to the tile). */
    private void drawTileContent(
            GuiGraphicsExtractor g, WikiGuild.Building b, int bx, int by, int bw, int bh, int tile) {
        String name = WikiGuild.display(b.name());
        int longest = 1;
        for (String w : name.split(" ")) longest = Math.max(longest, font.width(w));
        float ns = Math.max(0.35F, Math.min(0.7F, (bw - 4) / (float) longest));
        List<String> rows = StatPanel.wrap(font, name, (int) ((bw - 4) / ns));
        int rowH = (int) Math.ceil(9 * ns);
        int y = by + Math.max(1, (bh - rows.size() * rowH) / 2);
        for (String r : rows) {
            int w = (int) Math.ceil(font.width(r) * ns);
            g.pose().pushMatrix();
            g.pose().translate(bx + (bw - w) / 2F, y);
            g.pose().scale(ns, ns);
            g.text(font, r, 0, 0, 0xFFFFFFFF, false);
            g.pose().popMatrix();
            y += rowH;
        }
    }

    /** Tablet badges right-aligned ending at `right`: a gold-framed pill with the tablet's name. Returns their width. */
    private int chips(GuiGraphicsExtractor g, List<String> names, int right, int y) {
        int x = right;
        for (int i = names.size() - 1; i >= 0; i--) {
            String label = "\u2756 " + names.get(i);
            int w = font.width(label) + 8;
            x -= w;
            g.fill(x, y, x + w, y + 12, 0xFFB45309);
            g.fill(x + 1, y + 1, x + w - 1, y + 11, 0xFF2A1F0A);
            g.text(font, label, x + 4, y + 2, 0xFFFCD34D, false);
            x -= 3;
        }
        return right - x;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
        if (e.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            int v = listBar.press(e.x(), e.y());
            if (v >= 0) {
                listScroll = v;
                return true;
            }
            v = rightBar.press(e.x(), e.y());
            if (v >= 0) {
                scroll = v;
                return true;
            }
        }
        if (super.mouseClicked(e, doubleClick)) return true;
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            if (e.x() >= h.x0() && e.x() < h.x1() && e.y() >= h.y0() && e.y() < h.y1()) {
                h.action().run();
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        int v = listBar.drag(e.y());
        if (v >= 0) {
            listScroll = v;
            return true;
        }
        v = rightBar.drag(e.y());
        if (v >= 0) {
            scroll = v;
            return true;
        }
        return super.mouseDragged(e, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent e) {
        listBar.release();
        rightBar.release();
        return super.mouseReleased(e);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        int step = sy > 0 ? -1 : 1;
        if (STATE.hasList() && mx < px + listW) listScroll = Math.max(0, listScroll + step * 2);
        else scroll = Math.max(0, scroll + step * 22);
        return true;
    }
}
