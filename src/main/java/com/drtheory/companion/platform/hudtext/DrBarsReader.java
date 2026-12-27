package com.drtheory.companion.platform.hudtext;

import static com.drtheory.companion.platform.hudtext.parse.BarRules.ELITE;
import static com.drtheory.companion.platform.hudtext.parse.BarRules.PANEL;
import static com.drtheory.companion.platform.hudtext.parse.BarRules.PASS;
import static com.drtheory.companion.platform.hudtext.parse.BarRules.PLAYER_BAR;
import static com.drtheory.companion.platform.hudtext.parse.BarRules.QUEST;
import static com.drtheory.companion.platform.hudtext.parse.BarRules.SKIP;
import static com.drtheory.companion.platform.hudtext.parse.BarRules.STATUS;
import static com.drtheory.companion.platform.hudtext.parse.BarRules.ZONE_POPUP;

import com.drtheory.companion.api.v0.fact.ConquestBarSeen;
import com.drtheory.companion.core.text.Strip;
import com.drtheory.companion.platform.BossEvents;
import com.drtheory.companion.platform.TabList;
import com.drtheory.companion.platform.hudtext.DrBarsState.BarReading;
import com.drtheory.companion.platform.hudtext.DrBarsState.Player;
import com.drtheory.companion.platform.hudtext.parse.BarRules;
import com.drtheory.companion.platform.hudtext.parse.DrPanels;
import com.drtheory.companion.platform.input.Inputs;
import com.drtheory.companion.platform.session.PartyStatus;
import com.drtheory.companion.platform.session.PlayerState;
import com.drtheory.companion.platform.session.SessionLocation;
import com.drtheory.companion.platform.text.Legacy;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.BossEvent;

/**
 * Reads DR's boss bars each client tick, whichever modules run: the region tab and the party panel go to the session
 * location and party status (run logs, map), the objectives panel and conquest bars to the event sinks, and the rest
 * (player, ring frames, effects, slots, cards, enemy bars) into {@link DrBarsState}, which the DRT HUD module draws from.
 * <p>
 * Since the 2026-11 update DR draws its own HUD as glyph text in boss bars (decoded by {@link DrHudText}); older
 * plain-text bars ("Lv 28 Rogue - HP 523 - XP 17%", quests, named elites) are read too. Class, level and alignment come
 * from the tab list header ("Player1 | Lawful | Warrior | Level 105").
 */
public final class DrBarsReader {

    private static final Pattern HP_NUMBER = Pattern.compile("^([\\d,]+) HP$");
    private static final Pattern ALIGNMENT = Pattern.compile("^(Lawful|Neutral|Chaotic)$");
    private static final Pattern CAPITALISED_WORD = Pattern.compile("^[A-Z][a-z]+$");
    private static final Pattern TAB_LEVEL = Pattern.compile("^Level (\\d+)$");

    /** Full HP: "Lv 28 Rogue - HP 523 - XP 17%"; damaged: "Lv 29 Rogue - HP 487 / 523 - XP 15%". */
    public static final Pattern PLAYER =
            Pattern.compile("^Lv\\.? ?(\\d+) (.+?) - HP ([\\d,]+)(?: ?/ ?([\\d,]+))? - XP (\\d+)%$");

    /** The first region tab among the (classified) bars, or null: the player's tall HP bar names the area and the region. */
    static SessionLocation.Tab regionTabIn(Collection<Bar> bars) {
        for (Bar b : bars)
            if (b.kind == PLAYER_BAR && (b.area != null || b.region != null))
                return new SessionLocation.Tab(b.area, b.region, b.p.zone);
        return null;
    }

    /** The bar's reading: share of the bar (DR's segments), the HP number it prints and HP / share, or null when it prints no HP. */
    static BarReading reading(String name, float progress, String right) {
        Matcher hm = HP_NUMBER.matcher(right == null ? "" : right);
        if (!hm.matches() || progress <= 0) return null;
        int hp = Integer.parseInt(hm.group(1).replace(",", ""));
        return new BarReading(Strip.strip(name).trim(), progress, hp, Math.round(hp / progress));
    }

    /** On disconnect: forgets the last frame, the parsed bars, the level progress and what the parse fed the session. */
    public static void reset() {
        PlayerState.resetXp();
        SessionLocation.reset();
        PartyStatus.reset();
        DrBarsState.clear();
        BARS.clear();
        tabCls = null;
        tabRead = 0;
        fullHp = 0;
    }

    /** One boss bar, parsed once per name change. */
    public static final class Bar {
        public Component name;
        public DrHudText.Parsed p;
        public int kind;
        public String clean = "", right = "", label = "";
        public float progress;
        public int hp;
        /** Overhealth DR prints after the HP: "25655" "+25654" (2026-11-29 capture), 0 when none. */
        public int over;

        public String region, area;
        public DrPanels.Panel panel;
    }

    private static final Map<UUID, Bar> BARS = new HashMap<>();

    /** The glyph table generation {@link #BARS} was parsed under. */
    private static int barsGeneration = -1;

    /** The classified parse of a bar, shared with the HUD module's drawing decisions. */
    public static Bar bar(UUID id, LerpingBossEvent e) {
        return bar(id, e.getName());
    }

    /**
     * The parse of a boss bar, re-done when its name changes and when the glyph table does (a bar first read with an empty or old table
     * is misread until DR changes its text otherwise).
     */
    public static Bar bar(UUID id, Component name) {
        int gen = DrHudText.generation();
        if (gen != barsGeneration) {
            BARS.clear();
            barsGeneration = gen;
        }
        Bar b = BARS.get(id);
        if (b != null && b.name == name) return b;
        b = new Bar();
        b.name = name;
        b.p = DrHudText.parse(b.name);
        classify(b);
        BARS.put(id, b);
        return b;
    }

    public static void classify(Bar b) {
        BarRules.Verdict v = BarRules.classify(b.p);
        b.kind = v.kind();
        b.label = v.label();
        b.clean = v.clean();
        b.right = v.right();
        b.progress = v.progress();
        b.hp = v.hp();
        b.over = v.over();
        b.region = v.region();
        b.area = v.area();
        b.panel = v.panel();
    }

    private static String tabCls;
    private static long tabRead = 0;

    /**
     * "Player1 | Lawful | Warrior | Level 105" in DR's tab-list header (read once a second). The class is the word right
     * before "Level N" (a section title like "Statistics" can follow the level).
     */
    private static void readTab(Minecraft mc) {
        long now = System.currentTimeMillis();
        if (now - tabRead < 1000L) return;
        tabRead = now;
        Component header = TabList.header(mc);
        if (header == null || mc.player == null) return;
        List<String> t = DrHudText.parse(header).texts;
        String me = mc.player.getName().getString();
        int at = t.indexOf(me);
        if (at < 0) return;
        for (int i = at + 1; i < Math.min(t.size(), at + 5); i++) {
            String s = t.get(i);
            Matcher m = TAB_LEVEL.matcher(s);
            if (m.matches()) {
                DrBarsState.setTabLevel(Integer.parseInt(m.group(1)));
                String prev = t.get(i - 1);
                if (i - 1 > at
                        && CAPITALISED_WORD.matcher(prev).matches()
                        && !ALIGNMENT.matcher(prev).matches()) tabCls = prev;
                break;
            }
            if (ALIGNMENT.matcher(s).matches() && !s.equals(PlayerState.alignment())) PlayerState.setAlignment(s);
        }
    }

    /** Max HP last seen at full health (the HUD shows only the current HP and the bar). */
    private static int fullHp = 0;

    private static Player playerFrom(Bar b, Minecraft mc) {
        Player p = new Player();
        p.hp = b.hp;
        float f = b.p.fraction();
        // Overhealth: the "+N" DR prints after the HP; else overhealth segments on its bar; else the vanilla absorption
        // hearts DR fills ("golden hearts", each 10 % of max HP, vanilla 2 points per heart).
        int maxNow = Math.max(b.hp, fullHp);
        if (b.over > 0) p.over = b.over;
        else if (b.p.track > 0 && b.p.overhealth > 0) p.over = Math.round(maxNow * b.p.overhealth / (float) b.p.track);
        else if (mc.player.getAbsorptionAmount() > 0)
            p.over = Math.round(maxNow * mc.player.getAbsorptionAmount() / 20F);
        // With overhealth on the bar it may be rescaled to health + overhealth: keep the max HP learned so far.
        boolean learn = p.over == 0 || fullHp <= 0;
        if (learn && (f >= 0.999F || f < 0)) fullHp = b.hp;
        else if (learn && (fullHp <= 0 || fullHp < b.hp || Math.abs(b.hp / (float) fullHp - f) > 0.03F))
            fullHp = Math.round(b.hp / Math.max(0.01F, f));
        p.hpMax = Math.max(b.hp, fullHp);
        if (b.p.track > 0 && b.p.guard > 0) p.guard = Math.round(p.hpMax * b.p.guard / (float) b.p.track);
        p.progress = f < 0 ? 1F : f;
        p.cls = tabCls != null ? tabCls : "";
        p.level = DrBarsState.tabLevel();
        p.region = b.region;
        p.area = b.area;
        p.zone = b.p.zone;
        // The vanilla XP bar carries the real level progress once its level matches DR's.
        if (DrBarsState.tabLevel() > 0 && mc.player.experienceLevel == DrBarsState.tabLevel())
            p.xpPct = Math.round(mc.player.experienceProgress * 100);
        else if (PlayerState.xpMax() > 0) p.xpPct = (int) Math.round(100.0 * PlayerState.xpCur() / PlayerState.xpMax());
        else p.xpPct = -1;
        return p;
    }

    /** One boss bar as the parse reads it. */
    public record Src(UUID id, Component name, float progress, BossEvent.BossBarColor color) {}

    /**
     * Client tick: parses the boss bars into the player, effects, slots, ring frames, conquest bar and the cards, and
     * publishes the session location and the party status.
     */
    public static void tick(Minecraft mc) {
        long now = System.currentTimeMillis();
        parseBars(mc);
        SessionLocation.Tab tab = null;
        if (mc.player != null) {
            Map<UUID, LerpingBossEvent> events = BossEvents.of(mc);
            List<Bar> bars = new ArrayList<>(events.size());
            for (Map.Entry<UUID, LerpingBossEvent> en : events.entrySet()) bars.add(bar(en.getKey(), en.getValue()));
            tab = regionTabIn(bars);
        }
        publish(tab, now);
    }

    /** What the read tells the session: the region tab (or the player bar's own area) and DR's party panel. */
    static void publish(SessionLocation.Tab tab, long now) {
        Player pl = DrBarsState.player();
        SessionLocation.publish(
                tab, pl == null ? null : new SessionLocation.PlayerBar(pl.area, pl.region, pl.zone), now);
        PartyStatus.publish(DrBarsState.panel());
    }

    private static void parseBars(Minecraft mc) {
        DrBarsState.frameStart();
        if (mc.player == null) return;
        Map<UUID, LerpingBossEvent> events = BossEvents.of(mc);
        BARS.keySet().retainAll(events.keySet());
        List<Src> srcs = new ArrayList<>(events.size());
        for (Map.Entry<UUID, LerpingBossEvent> en : events.entrySet()) {
            LerpingBossEvent e = en.getValue();
            srcs.add(new Src(en.getKey(), e.getName(), e.getProgress(), e.getColor()));
        }
        parse(srcs, b -> playerFrom(b, mc));
        if (DrBarsState.drHud()) readTab(mc);
    }

    /** The parse of {@link #tick} over the given bars; {@code playerOf} builds the player from the tall HP bar. */
    static void parse(Collection<Src> srcs, Function<Bar, Player> playerOf) {
        List<DrHudText.Effect> fx = new ArrayList<>();
        List<DrHudText.Slot> sl = new ArrayList<>();
        List<String> ks = new ArrayList<>();
        DrPanels.Panel pn = null;
        List<BarReading> targets = new ArrayList<>();
        List<Object[]> found = new ArrayList<>();
        for (Src src : srcs) {
            Bar b = bar(src.id(), src.name());
            if (b.p.glyphs && b.kind == ELITE) {
                BarReading r = reading(b.label, b.progress, b.right);
                if (r != null) targets.add(r);
            }
            if (b.kind != PANEL
                    && BarRules.mentionsConquest(
                            b.p.texts.isEmpty() ? List.of(Strip.strip(b.name.getString())) : b.p.texts))
                Inputs.dispatcher().publish(new ConquestBarSeen(Legacy.of(b.name)));
            if (b.p.glyphs) DrBarsState.glyphSeen();
            DrBarsState.ring(b.p.energy, b.p.mana);
            if (b.kind == STATUS) {
                fx.addAll(b.p.effects);
                sl.addAll(b.p.slots);
                ks.addAll(b.p.keys);
            }
            if (b.kind == PANEL) pn = b.panel;
            collect(src, b, playerOf, found);
        }
        DrBarsState.frame(fx, sl, ks, pn, found, targets);
    }

    /** The second read of one bar: sets the player from the HP bar or the plain "Lv 28 Rogue" bar, adds quest and elite rows. */
    private static void collect(Src src, Bar b, Function<Bar, Player> playerOf, List<Object[]> found) {
        if (b.kind == SKIP || b.kind == STATUS || b.kind == PASS || b.kind == PANEL || b.kind == ZONE_POPUP) return;
        if (b.kind == PLAYER_BAR) {
            if (b.hp > 0) DrBarsState.setPlayer(playerOf.apply(b));
            return;
        }
        if (b.p.glyphs) { // DR glyph enemy card / spawn progress
            found.add(new Object[] {
                b.kind,
                b.clean,
                b.clean,
                b.progress,
                src.color(),
                b.right,
                b.p.effects,
                b.label,
                b.p.track > 0 ? b.p.overhealth / (float) b.p.track : 0F,
                b.over,
                null
            });
            return;
        }
        String raw = Legacy.of(src.name()),
                clean = Strip.strip(src.name().getString()).trim();
        Matcher m = PLAYER.matcher(clean);
        if (m.matches()) {
            Player p = new Player();
            p.level = Integer.parseInt(m.group(1));
            p.cls = m.group(2);
            p.hp = Integer.parseInt(m.group(3).replace(",", ""));
            p.hpMax = m.group(4) != null ? Integer.parseInt(m.group(4).replace(",", "")) : p.hp;
            p.xpPct = Integer.parseInt(m.group(5));
            p.progress = src.progress();
            p.barId = src.id();
            DrBarsState.setPlayer(p);
            return;
        }
        int k = BarRules.nameKind(clean);
        if (k == QUEST || k == ELITE)
            found.add(new Object[] {k, raw, clean, src.progress(), src.color(), "", List.of(), clean, 0F, 0, src.id()});
    }

    /** How many cards the last parse collected. */
    static int cardCount() {
        return DrBarsState.cardCount();
    }

    private DrBarsReader() {}
}
