package com.drtheory.companion.feature.hud;

import static com.drtheory.companion.feature.hud.parse.BarRules.ELITE;
import static com.drtheory.companion.feature.hud.parse.BarRules.PANEL;
import static com.drtheory.companion.feature.hud.parse.BarRules.PASS;
import static com.drtheory.companion.feature.hud.parse.BarRules.PLAYER_BAR;
import static com.drtheory.companion.feature.hud.parse.BarRules.QUEST;
import static com.drtheory.companion.feature.hud.parse.BarRules.SKIP;
import static com.drtheory.companion.feature.hud.parse.BarRules.STATUS;
import static com.drtheory.companion.feature.hud.parse.BarRules.ZONE_POPUP;

import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.core.text.Strip;
import com.drtheory.companion.feature.hud.parse.BarRules;
import com.drtheory.companion.feature.hud.parse.DrPanels;
import com.drtheory.companion.platform.BossEvents;
import com.drtheory.companion.platform.TabList;
import com.drtheory.companion.platform.text.Legacy;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.BossEvent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * DR's boss bars, restyled (BossHealthOverlayMixin keeps vanilla from drawing the bars this class takes over).
 * <p>
 * Since the 2026-11 update DR draws its own HUD as glyph text in boss bars (decoded by {@link DrHudText}):
 *  - region tab: "Cyrene › Cyrene Plains", the player's HP number and a tall HP bar → {@link #player} (class, level and
 *    alignment come from the tab list: "Player1 | Lawful | Warrior | Level 105") — the unit frame in EnergyHud;
 *  - status row: food icons, status effects and the energy / mana ring → {@link #energy} / {@link #mana} for the
 *    crescents and {@link #effects} (drawn over the HP frame, logged as status_effect rows); hidden only while DRT
 *    draws its own hunger bar and crescents;
 *  - enemy card: name, "Lv 17", HP number and HP bar → an elite frame; "Mitsuki 32/100 The Dominator" (spawn
 *    progress) → an elite frame filling to the spawn;
 *  - anything else drawn with glyphs (objectives, party frames…) is left to DR's own shader (vanilla draws it).
 * Older plain-text bars keep the previous layout:
 *  - "Lv 28 Rogue - HP 523 - XP 17%" → {@link #player};
 *  - quests → horizontal cards centred above the 1–9 slots (bottom layout, ActionBar);
 *  - named elites → unit frames right of centre in the bottom frame row, mirroring the player frame;
 *  - rift, Infernal Gateway, conquest, anything else → left to vanilla (DR's objectives panel carries rifts and
 *    gateways since 2026-11; the mod no longer draws a separate event bar).
 */
public final class BossBars {

    private static final Pattern HP_NUMBER = Pattern.compile("^([\\d,]+) HP$");

    private static final Pattern ALIGNMENT = Pattern.compile("^(Lawful|Neutral|Chaotic)$");

    private static final Pattern CAPITALISED_WORD = Pattern.compile("^[A-Z][a-z]+$");

    public static final class Player {
        /** level 0 = not known yet; xpPct -1 = not known (DR's HUD shows no XP %). */
        public int level, hp, hpMax, xpPct;
        /** cls from the tab list; area › region from DR's region tab ("Cyrene" › "Cyrene Plains"); zone from its icon. */
        public String cls, region, area, zone;

        public float progress;
        /** Overhealth in HP (DR's "+N" after the HP; else its bar segments or vanilla absorption hearts), 0 when none. */
        public int over;
    }

    /** Full HP: "Lv 28 Rogue - HP 523 - XP 17%"; damaged: "Lv 29 Rogue - HP 487 / 523 - XP 15%". */
    private static final Pattern PLAYER =
            Pattern.compile("^Lv\\.? ?(\\d+) (.+?) - HP ([\\d,]+)(?: ?/ ?([\\d,]+))? - XP (\\d+)%$");
    /** Level progress from the last "+ N EXP … [x/X]" chat line (0 = not seen yet). */
    private static long xpCur, xpMax;

    private static final int QUEST_COLOUR = 0xFFFACC15;
    private static ItemStack[] ICONS;

    /** Player bar from the last frame, or null. */
    private static Player player;
    /** DR's region tab as of the last {@link #readRegionTab}; null when DR shows none. */
    private static Tab regionTab;

    private static long regionTabAt;

    /** DR's region tab: the area and region it names ("Cyrene" and "Cyrene Plains") and its zone icon. */
    public record Tab(String area, String region, String zone) {}
    /** When {@link #render} last ran; {@link #player} is stale once the HUD stops drawing (F1, HUD off). */
    private static long renderedAt;
    /** DR's energy / mana ring frame (0–40) from the last frame; -1 = ring not drawn (full). */
    private static int energy = -1, mana = -1;
    /** The player's status effects from DR's status row (last frame). */
    private static List<DrHudText.Effect> effects = List.of();
    /** DR's party frames / objectives panel from the last frame (null when DR shows neither). */
    private static DrPanels.Panel panel;
    /** Status-row slots (class ability, double jump, potion) and their key labels ("F", "J") from the last frame. */
    private static List<DrHudText.Slot> slots = List.of();

    /** Key labels of {@link #slots}. */
    private static List<String> keys = List.of();
    /** Names of the enemy frames drawn last frame (the mob health frame skips a mob that has one). */
    private static Set<String> eliteNames = Set.of();
    /** Level progress from the last "+ N EXP" line: current XP. */
    public static long xpCur() {
        return xpCur;
    }

    /** Level progress: XP needed for the level. */
    public static long xpMax() {
        return xpMax;
    }

    public static void setXp(long cur, long max) {
        xpCur = cur;
        xpMax = max;
    }

    /** The player bar from the last frame, or null (nothing drawn yet, or the HUD stopped drawing). */
    public static Player player() {
        return player;
    }

    /**
     * DR's region tab as the last {@link #readRegionTab} saw it, or null. It is read from the boss bars on the client tick, not by the HUD
     * element, so it does not depend on a HUD setting (the HUD module, "Restyle boss bars", the stats panel's switch) or on the HUD being drawn (F1).
     */
    public static Tab regionTab() {
        return regionTab;
    }

    /** When {@link #regionTab} was last read with a tab present (0 = never since the last reset). */
    public static long regionTabAt() {
        return regionTabAt;
    }

    /** The first region tab among the (classified) bars, or null: the player's tall HP bar names the area and the region. */
    static Tab regionTabIn(Collection<Bar> bars) {
        for (Bar b : bars)
            if (b.kind == PLAYER_BAR && (b.area != null || b.region != null))
                return new Tab(b.area, b.region, b.p.zone);
        return null;
    }

    /** Client tick: reads DR's region tab from the boss bars, whatever the HUD settings are. */
    public static void readRegionTab(Minecraft mc, long now) {
        Tab t = null;
        if (mc.player != null) {
            Map<UUID, LerpingBossEvent> events = BossEvents.of(mc);
            List<Bar> bars = new ArrayList<>(events.size());
            for (Map.Entry<UUID, LerpingBossEvent> en : events.entrySet()) bars.add(bar(en.getKey(), en.getValue()));
            t = regionTabIn(bars);
        }
        regionTab = t;
        if (t != null) regionTabAt = now;
    }

    /** When {@link #render} last ran (0 before the first frame). */
    public static long renderedAt() {
        return renderedAt;
    }

    /** Energy ring frame (0-40) from the last frame; -1 = not drawn. */
    public static int energy() {
        return energy;
    }

    /** Mana ring frame (0-40) from the last frame; -1 = not drawn. */
    public static int mana() {
        return mana;
    }

    /** Status effects from the last frame (never null). */
    public static List<DrHudText.Effect> effects() {
        return Collections.unmodifiableList(effects);
    }

    /** DR's party / objectives panel from the last frame, or null. */
    public static DrPanels.Panel panel() {
        return panel;
    }

    /** Status-row slots from the last frame (never null). */
    public static List<DrHudText.Slot> slots() {
        return Collections.unmodifiableList(slots);
    }

    /** Key labels of the slots from the last frame (never null). */
    public static List<String> keys() {
        return Collections.unmodifiableList(keys);
    }

    /** Names of the enemy frames drawn last frame (never null). */
    public static Set<String> eliteNames() {
        return Collections.unmodifiableSet(eliteNames);
    }

    /** What DR's enemy bar says about one enemy: the share of its bar, the HP number it prints, and the maximum those two make. */
    public record BarReading(String name, float fraction, int hp, int max) {}

    private static final List<BarReading> TARGET_BARS = new ArrayList<>();

    /**
     * The enemy bar DR draws for {@code plateName}'s entity this frame, or null when it draws none: a name ending in the bar's name (the
     * plate may carry a mark glyph before it). The head card takes its fraction and HP from it, so card and bar never disagree.
     */
    public static BarReading targetBar(String plateName) {
        return targetBar(TARGET_BARS, plateName);
    }

    static BarReading targetBar(List<BarReading> bars, String plateName) {
        if (plateName == null) return null;
        String n = Strip.strip(plateName).trim();
        for (BarReading r : bars) if (!r.name().isEmpty() && n.endsWith(r.name())) return r;
        return null;
    }

    /** The bar's reading: share of the bar (DR's segments), the HP number it prints and HP / share, or null when it prints no HP. */
    static BarReading reading(String name, float progress, String right) {
        Matcher hm = HP_NUMBER.matcher(right == null ? "" : right);
        if (!hm.matches() || progress <= 0) return null;
        int hp = Integer.parseInt(hm.group(1).replace(",", ""));
        return new BarReading(Strip.strip(name).trim(), progress, hp, Math.round(hp / progress));
    }

    /** On disconnect: forgets the last frame, the parsed bars and the level progress, so nothing stale is drawn. */
    public static void reset() {
        xpCur = 0;
        xpMax = 0;
        player = null;
        regionTab = null;
        regionTabAt = 0;
        renderedAt = 0;
        energy = -1;
        mana = -1;
        effects = List.of();
        panel = null;
        slots = List.of();
        keys = List.of();
        eliteNames = Set.of();
        TARGET_BARS.clear();
        BARS.clear();
        drHudSeen = 0;
        tabCls = null;
        tabLevel = 0;
        tabRead = 0;
        fullHp = 0;
        DrSlots.reset();
    }

    /** Last time a DR glyph HUD bar was seen: the crescents read the ring instead of the XP bar while it is recent. */
    private static long drHudSeen = 0;

    public static boolean drHud() {
        return System.currentTimeMillis() - drHudSeen < 3000L;
    }

    // ------------------------------------------------------------------ DR glyph HUD

    private static final Pattern TAB_LEVEL = Pattern.compile("^Level (\\d+)$");

    /** One boss bar, parsed once per name change. */
    static final class Bar {
        Component name;
        DrHudText.Parsed p;
        int kind;
        String clean = "", right = "", label = "";
        float progress;
        int hp;
        /** Overhealth DR prints after the HP: "25655" "+25654" (2026-11-29 capture), 0 when none. */
        int over;

        String region, area;
        DrPanels.Panel panel;
    }

    private static final Map<UUID, Bar> BARS = new HashMap<>();

    /** The glyph table generation {@link #BARS} was parsed under. */
    private static int barsGeneration = -1;

    private static Bar bar(UUID id, LerpingBossEvent e) {
        return bar(id, e.getName());
    }

    /**
     * The parse of a boss bar, re-done when its name changes and when the glyph table does (a bar first read with an empty or old table
     * is misread until DR changes its text otherwise).
     */
    static Bar bar(UUID id, Component name) {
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

    static void classify(Bar b) {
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

    /**
     * Whether DRT draws this bar itself (BossHealthOverlayMixin then keeps vanilla from drawing it). DR glyph bars DRT
     * doesn't understand, and the status row while DRT's own hunger bar / crescents are off, stay DR's.
     */
    public static boolean handles(UUID id, LerpingBossEvent e) {
        if (!restyled()) return false;
        Bar b = bar(id, e);
        if (!b.p.glyphs) return takesPlain(Strip.strip(e.getName().getString()).trim());
        switch (b.kind) {
            case PASS:
                return false;
            case STATUS:
                return statusHidden();
            case PANEL:
                return (!b.panel.party || Settings.PARTY_HUD.get())
                        && (!b.panel.objectives || Settings.OBJECTIVES_HUD.get())
                        && (b.panel.party || b.panel.objectives);
            default:
                return ObjectiveToggles.drtDraws(b.kind, b.right, ObjectiveToggles.Switches.current());
        }
    }

    /**
     * Whether DRT draws a plain-text bar itself: the player bar ("Lv 28 Rogue - HP …"), quests and named elites. Anything else
     * (rift, gateway, conquest …) stays vanilla's. A text that mentions a conquest is never taken.
     */
    static boolean takesPlain(String clean) {
        if (clean.isEmpty()) return true; // nameless bars were always hidden
        if (BarRules.mentionsConquest(List.of(clean))) return false;
        if (PLAYER.matcher(clean).matches()) return true;
        int k = BarRules.nameKind(clean);
        return (k == QUEST || k == ELITE) && ObjectiveToggles.drtDraws(k, "", ObjectiveToggles.Switches.current());
    }

    /** DR's status row (food, effects, ring) is hidden while DRT draws hunger, crescents and the effects strip. */
    public static boolean statusHidden() {
        return restyled() && Settings.ENERGY_HUD.get() && Settings.HIDE_VANILLA_STATUS.get();
    }

    // ------------------------------------------------------------------ tab list: class / level / alignment

    private static String tabCls;
    private static int tabLevel;
    private static long tabRead = 0;

    /** The level in DR's tab-list header, 0 until it was read. */
    public static int tabLevel() {
        return tabLevel;
    }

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
                tabLevel = Integer.parseInt(m.group(1));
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
        p.progress = f < 0 ? 1F : f;
        p.cls = tabCls != null ? tabCls : "";
        p.level = tabLevel;
        p.region = b.region;
        p.area = b.area;
        p.zone = b.p.zone;
        // The vanilla XP bar carries the real level progress once its level matches DR's.
        if (tabLevel > 0 && mc.player.experienceLevel == tabLevel)
            p.xpPct = Math.round(mc.player.experienceProgress * 100);
        else if (xpMax > 0) p.xpPct = (int) Math.round(100.0 * xpCur / xpMax);
        else p.xpPct = -1;
        return p;
    }

    public static boolean restyled() {
        return Settings.RESTYLE_BOSS_BARS.get();
    }

    public static void render(GuiGraphicsExtractor g, DeltaTracker dt) {
        Minecraft mc = Minecraft.getInstance();
        renderedAt = System.currentTimeMillis();
        player = null;
        energy = -1;
        mana = -1;
        if (mc.player == null) return;
        Map<UUID, LerpingBossEvent> events = BossEvents.of(mc);
        BARS.keySet().retainAll(events.keySet());
        // The ring feeds the crescents and the status row the effects, even with the restyle off.
        List<DrHudText.Effect> fx = new ArrayList<>();
        List<DrHudText.Slot> sl = new ArrayList<>();
        List<String> ks = new ArrayList<>();
        DrPanels.Panel pn = null;
        TARGET_BARS.clear();
        for (Map.Entry<UUID, LerpingBossEvent> en : events.entrySet()) {
            Bar b = bar(en.getKey(), en.getValue());
            if (b.p.glyphs && b.kind == ELITE) {
                BarReading r = reading(b.label, b.progress, b.right);
                if (r != null) TARGET_BARS.add(r);
            }
            if (b.kind != PANEL
                    && BarRules.mentionsConquest(
                            b.p.texts.isEmpty() ? List.of(Strip.strip(b.name.getString())) : b.p.texts))
                EventWatch.onBossBar(Legacy.of(b.name));
            if (b.p.glyphs) drHudSeen = System.currentTimeMillis();
            if (b.p.energy >= 0) energy = Math.max(energy, b.p.energy);
            if (b.p.mana >= 0) mana = Math.max(mana, b.p.mana);
            if (b.kind == STATUS) {
                fx.addAll(b.p.effects);
                sl.addAll(b.p.slots);
                ks.addAll(b.p.keys);
            }
            if (b.kind == PANEL) pn = b.panel;
        }
        effects = fx;
        slots = sl;
        keys = ks;
        panel = pn;
        EventWatch.onPanel(pn, System.currentTimeMillis());
        DrSlots.update(sl, ks, drHud());
        EffectLog.seen("self", null, fx);
        eliteNames = Set.of();
        if (!restyled()) return;
        if (drHud()) readTab(mc);
        boolean previewElite = HudPos.preview("elites");
        if (events.isEmpty() && !HudPos.editing() && !previewElite) return;
        if (ICONS == null)
            ICONS = new ItemStack[] {new ItemStack(Items.WRITABLE_BOOK), new ItemStack(Items.WITHER_SKELETON_SKULL)};
        List<Object[]> cards = new ArrayList<>();
        for (Map.Entry<UUID, LerpingBossEvent> en : events.entrySet()) {
            LerpingBossEvent e = en.getValue();
            Bar b = bar(en.getKey(), en.getValue());
            if (b.kind == SKIP || b.kind == STATUS || b.kind == PASS || b.kind == PANEL || b.kind == ZONE_POPUP)
                continue;
            if (b.kind == PLAYER_BAR) {
                if (b.hp > 0) player = playerFrom(b, mc);
                continue;
            }
            if (b.p.glyphs) { // DR glyph enemy card / spawn progress
                cards.add(new Object[] {
                    b.kind,
                    b.clean,
                    b.clean,
                    b.progress,
                    e.getColor(),
                    b.right,
                    b.p.effects,
                    b.label,
                    b.p.track > 0 ? b.p.overhealth / (float) b.p.track : 0F,
                    b.over
                });
                continue;
            }
            String raw = Legacy.of(e.getName()),
                    clean = Strip.strip(e.getName().getString()).trim();
            Matcher m = PLAYER.matcher(clean);
            if (m.matches()) {
                Player p = new Player();
                p.level = Integer.parseInt(m.group(1));
                p.cls = m.group(2);
                p.hp = Integer.parseInt(m.group(3).replace(",", ""));
                p.hpMax = m.group(4) != null ? Integer.parseInt(m.group(4).replace(",", "")) : p.hp;
                p.xpPct = Integer.parseInt(m.group(5));
                p.progress = e.getProgress();
                player = p;
                continue;
            }
            int k = BarRules.nameKind(clean);
            if (k == QUEST || k == ELITE)
                cards.add(new Object[] {k, raw, clean, e.getProgress(), e.getColor(), "", List.of(), clean});
        }
        // DR's 2026-11 objectives panel lists named elite spawns, rifts and gateways (PanelsHud): no separate frames
        // for
        // them. The fight itself (DR's enemy card: name, Lv, HP bar, "693 HP") still gets its elite frame — dropping
        // every non-quest card here hid the named elite's health bar (DR's own card is suppressed by the mixin).
        // Rift / gateway / conquest bars are not drawn at all any more: they stay vanilla's (see handles).
        if (drHud())
            cards.removeIf(
                    c -> (Integer) c[0] != QUEST && !((Integer) c[0] == ELITE && ((String) c[5]).endsWith(" HP")));
        // A bar whose Objectives switch is off is DR's own again (handles() lets vanilla draw it): no DRT card for it.
        ObjectiveToggles.Switches sw = ObjectiveToggles.Switches.current();
        cards.removeIf(c -> !ObjectiveToggles.drtDraws((Integer) c[0], (String) c[5], sw));
        Collections.sort(cards, Comparator.comparingInt(o -> (Integer) o[0]));
        // Preview mode shows the sample elite instead of the real ones; the editor adds one when there is none.
        if (previewElite) cards.removeIf(c -> (Integer) c[0] == ELITE);
        if (previewElite || HudPos.editing()) {
            boolean hasElite = false;
            for (Object[] c : cards) hasElite |= (Integer) c[0] == ELITE;
            if (!hasElite) {
                HudPreview.Boss bo = HudPreview.boss();
                cards.add(new Object[] {
                    ELITE,
                    "",
                    bo.name() + " \u00a77Lv " + bo.level(),
                    bo.fraction(),
                    BossEvent.BossBarColor.RED,
                    String.format("%,d HP", bo.hp()),
                    List.of(),
                    bo.name(),
                    0F,
                    0
                });
            }
        }
        int cx = g.guiWidth() / 2;
        // Quests: centred right above the 1–9 slots (bottom layout, ActionBar), stacking upward.
        int questY = ActionBar.questTop(g);
        // Named elites: frames right of centre, top aligned with the HP / EXP frame; more stack upward.
        // ... above the mob health frame when one is shown (MobHealthHud draws before this).
        int eliteTop = ActionBar.frameTop(g) - MobHealthHud.height(), eliteY = eliteTop, eliteW = 0;
        Set<String> names = new HashSet<>();
        HudPos.push(g, "elites");
        for (Object[] c : cards) {
            if ((Integer) c[0] != ELITE) continue;
            names.add((String) c[7]);
            @SuppressWarnings("unchecked")
            List<DrHudText.Effect> efx = (List<DrHudText.Effect>) c[6];
            float over = c.length > 8 ? (Float) c[8] : 0F;
            int overHp = c.length > 9 ? (Integer) c[9] : 0;
            eliteW = Math.max(
                    eliteW,
                    eliteFrame(
                            g,
                            mc.font,
                            cx + EnergyHud.FRAME_OFFSET,
                            eliteY,
                            (String) c[2],
                            (Float) c[3],
                            (String) c[5],
                            efx,
                            over,
                            overHp,
                            RiftTitan.colour((String) c[7])));
            eliteY -= 24;
        }
        HudPos.pop(g);
        eliteNames = names;
        if (eliteW > 0)
            HudPos.bounds("elites", cx + EnergyHud.FRAME_OFFSET, eliteY + 24, eliteW, eliteTop - eliteY + 18 - 24 + 1);
        for (Object[] c : cards) {
            if ((Integer) c[0] != QUEST) continue;
            questCard(g, mc.font, cx, questY, (String) c[2], (Float) c[3], (BossEvent.BossBarColor) c[4]);
            questY -= 24;
        }
    }

    /** Named elite frame: skull + name, then a red HP bar with % (and DR's HP number / spawn count right). Left edge at x. */
    private static int eliteFrame(
            GuiGraphicsExtractor g,
            Font font,
            int x,
            int top,
            String clean,
            float progress,
            String right,
            List<DrHudText.Effect> efx,
            float over,
            int overHp,
            String rarityColour) {
        StatPanel.icon(g, ICONS[ELITE], x, top - 1, 0.5F);
        String name = (rarityColour != null ? rarityColour : "\u00a76") + "\u00a7l" + clean;
        int nameW = (int) Math.ceil(font.width(name) * 0.65F);
        int w = Math.max(EnergyHud.FRAME_W, nameW + 12);
        EnergyHud.label(g, font, name, x + 10, top, 0.65F, false);
        // DR's debuff icons on the enemy (e.g. trial omen), after the name.
        int ex = x + 12 + nameW;
        for (DrHudText.Effect e : efx) ex += DrHudText.drawEffect(g, font, e, ex, top - 3) + 1;
        int pct = Math.round(Math.max(0, Math.min(1, progress)) * 100);
        // "693 HP" → "693 HP +70": the bar's overhealth share of the HP number DR prints (its max isn't printed).
        int hp = 0;
        Matcher hm = HP_NUMBER.matcher(right);
        if (hm.matches() && progress > 0)
            hp = Math.round(Integer.parseInt(hm.group(1).replace(",", "")) / progress);
        if (overHp > 0 && hp > 0) over = overHp / (float) hp; // DR printed it: exact
        String overStr = overHp > 0 ? String.format(" \u00a76+%,d", overHp) : EnergyHud.overText(over, hp);
        EnergyHud.bar(
                g,
                font,
                x,
                top + 7,
                w,
                11,
                progress,
                EnergyHud.alpha(0xFFB91C1C),
                EnergyHud.alpha(0xFFEF4444),
                pct + "%",
                right + overStr);
        EnergyHud.overhealth(g, x, top + 7, w, 11, progress, over);
        return w;
    }

    /** Horizontal quest card centred on cx, 20 px tall, as wide as its text: book icon, text, progress strip. */
    private static void questCard(
            GuiGraphicsExtractor g,
            Font font,
            int cx,
            int y,
            String clean,
            float progress,
            BossEvent.BossBarColor colour) {
        float sc = 0.75F;
        int maxW = g.guiWidth() - 16;
        int textW = (int) Math.ceil(font.width(clean) * sc);
        int w = Math.min(maxW, 24 + textW + 6);
        int x = cx - w / 2, right = x + w;
        g.fill(x, y, right, y + 20, 0x70101318);
        g.fill(x, y, x + 2, y + 20, QUEST_COLOUR);
        StatPanel.icon(g, ICONS[QUEST], x + 4, y + 2, 1F);
        String t = textW > w - 30 ? font.plainSubstrByWidth(clean, (int) ((w - 34) / sc)) + "\u2026" : clean;
        g.pose().pushMatrix();
        g.pose().translate(x + 24, y + 3);
        g.pose().scale(sc, sc);
        g.text(font, "\u00a7e\u00a7lQUEST", 0, 0, 0xFFFFFFFF, true);
        g.text(font, t, 0, 11, 0xFFFFFFFF, true);
        g.pose().popMatrix();
        int stripW = Math.round((w - 4) * Math.max(0, Math.min(1, progress)));
        g.fill(x + 2, y + 18, right, y + 20, 0x80151821);
        g.fill(x + 2, y + 18, x + 2 + stripW, y + 20, EnergyHud.alpha(0xFF000000 | rgb(colour)));
    }

    static int rgb(BossEvent.BossBarColor c) {
        if (c == null) return 0xFFFFFF;
        switch (c) {
            case PINK:
                return 0xEC4899;
            case BLUE:
                return 0x3B82F6;
            case RED:
                return 0xEF4444;
            case GREEN:
                return 0x22C55E;
            case YELLOW:
                return 0xEAB308;
            case PURPLE:
                return 0xA855F7;
            default:
                return 0xE5E7EB;
        }
    }

    private BossBars() {}
}
