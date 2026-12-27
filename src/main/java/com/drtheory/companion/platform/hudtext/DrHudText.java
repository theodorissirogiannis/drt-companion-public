package com.drtheory.companion.platform.hudtext;

import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.core.config.ModInfo;
import com.drtheory.companion.core.text.Glyphs;
import com.drtheory.companion.core.text.Nameplate;
import com.drtheory.companion.core.text.Strip;
import com.drtheory.companion.platform.hudtext.parse.PlateRules;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.Reader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.jspecify.annotations.Nullable;

/**
 * DR's 2026-11 HUD: the server draws its own HUD (region tab + HP bar, food row + energy / mana ring, enemy frames,
 * tab-list book…) as boss-bar / tab-list text built from private-use glyphs of its resource pack font
 * {@code dungeonrealms:hud}. The text colour of each run is a position code for the pack's text shader, not a colour.
 * <p>
 * This reads the glyph table from the loaded pack (so a codepoint reshuffle in a new pack version doesn't break us) and
 * turns one such component into what the mod needs:
 *  - the visible text runs, split wherever a glyph sits between them ("Cyrene ›", "Cyrene Plains", "22036", "-4");
 *  - bars drawn as binary-width segments: {@code top_bar_<style>_track_N} / {@code _health_N} / {@code _overhealth_N}
 *    (N = 1, 2, 4 … 128 px). Fraction = Σ health / Σ track ({@code top_bar_tall_*} = the player's own bar);
 *  - the energy / mana ring around the crosshair: {@code ring_energy} / {@code ring_mana} sprite strips of 41 frames,
 *    frame 0 the empty track and frame N = N / 40 full ({@code ring_energy_out} = empty);
 *  - food icons ({@code food_*});
 *  - status effects: {@code effect_<vanilla id>} icons, each followed by an optional tiny-digit value
 *    ({@code tiny_0..9}, {@code tiny_pct}: seconds left in the samples, e.g. slowness 3 → 2 → 1). The player's own sit in
 *    the status row (hud font); a mob's debuffs end its nameplate's health line ({@code dungeonrealms:nameplate} font,
 *    which minecraft:default includes);
 *  - text in the {@code dungeonrealms:hud_rewind} font is a negative space as wide as that text (DR draws bold text, then
 *    rewinds over it): skipped, so "PPAARRTTYY" reads "PARTY";
 *  - swatches ({@code strip_N}, N px wide): their exact colour is a code for the shader (red = 1 + anchor * 4 + kind, one
 *    higher from 21 on; kinds 1 / 3: blue = height index << 4 | colour) — kept as {@link Swatch};
 *  - status-row slots: an item sprite in a slot frame (the class ability, "ability"), {@code dash} (double jump / dash),
 *    {@code potion_health}, each with the swatches over it (its recharge: full while active, then shrinking to 0) and a
 *    count after it (potion charges); single letters after them are key labels, shown only while that action is ready
 *    ("F" ability, "J" dash);
 *  - the zone's alignment icon ({@code align_safe / wild / lawless / chaotic / war});
 *  - {@link #seq}: everything in order (text, glyph names, "@HEAD" for a player head) for the party / objectives panels.
 */
public final class DrHudText {

    private static final Pattern DIGITS = Pattern.compile("^\\d+$");

    private static final Pattern SLOT_LETTER = Pattern.compile("^([A-Z])\\1?$");

    /** A glyph of DR's fonts: the bitmap's name, its frame in a sprite strip (0 for single glyphs), the font it is in. */
    /** One glyph of the table (public as the parameter type of the table-taking {@code parse} and {@code plate}). */
    public record Glyph(String name, int frame, String font) {}

    /** A status effect icon: "slowness" (vanilla effect id), its codepoint / font for drawing, value after it ("3", ""). */
    public static final class Effect {
        public final String name;
        final int cp;
        final String font;
        /** The effect's value text, filled as the parse reads it (public for the replay test). */
        public final StringBuilder value = new StringBuilder();

        /** The effect's icon: its glyph in DR's pack font. */
        public Component glyph() {
            return Component.literal(new String(Character.toChars(cp)))
                    .withStyle(Style.EMPTY.withFont(
                            new FontDescription.Resource(Identifier.fromNamespaceAndPath("dungeonrealms", font))));
        }

        /** An effect with the given glyph name, code point and font. */
        public Effect(String name, int cp, String font) {
            this.name = name;
            this.cp = cp;
            this.font = font;
        }

        public String value() {
            return value.toString();
        }

        /** "slowness" → "Slowness", "trial_omen" → "Trial Omen". */
        public String pretty() {
            StringBuilder b = new StringBuilder();
            for (String w : name.split("_"))
                if (!w.isEmpty())
                    b.append(b.length() > 0 ? " " : "")
                            .append(Character.toUpperCase(w.charAt(0)))
                            .append(w.substring(1));
            return b.toString();
        }

        @Override
        public String toString() {
            return name + (value.length() > 0 ? ":" + value : "");
        }
    }

    /** A swatch (coloured rectangle) as the shader reads its colour code. */
    public record Swatch(int width, int anchor, int kind, int heightIndex, int colour) {
        private static final float[] HEIGHTS = {1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 16, 20, 24};

        static Swatch of(int width, int rgb) {
            int red = rgb >> 16 & 255, blue = rgb & 255;
            int r = red > 21 ? red - 1 : red;
            if (r < 1) return new Swatch(width, -1, -1, 0, 0);
            int kind = (r - 1) % 4, anchor = (r - 1) / 4;
            return new Swatch(
                    width,
                    anchor,
                    kind,
                    kind == 1 || kind == 3 ? blue >> 4 : 0,
                    kind == 1 ? blue & 15 : kind == 3 ? (blue & 15) + 16 : blue);
        }

        /** Pixel height for kinds 1 / 3, 0 otherwise. */
        public float height() {
            return kind == 1 || kind == 3 ? HEIGHTS[heightIndex & 15] : 0;
        }

        @Override
        public String toString() {
            return width + "w/a" + anchor + "k" + kind + "h" + (int) height() + "c" + colour;
        }
    }

    /** A status-row slot: the class ability (dash icon), double jump or the health potion, with what is drawn over it. */
    public static final class Slot {
        public final String name;
        public final List<Swatch> swatches = new ArrayList<>();
        /** Digits drawn with it (potion charges). */
        public String count = "";

        /** The item sprite drawn in a slot frame ({@code atlas sprite id}), "" for DR's own glyphs: tells abilities and artifacts apart. */
        public String sprite = "";

        /** An empty slot of the given name. */
        public Slot(String name) {
            this.name = name;
        }

        /** Recharging = something is drawn over the icon. */
        public boolean cooling() {
            return !swatches.isEmpty();
        }

        /**
         * DR's recharge fill: the overlay's height / the icon's 16 px (1 = just started, 0 = ready). DR has no 14 / 15 px
         * swatch, so those are two stacked (13 + 1, 13 + 2); the whole set is drawn twice (two passes), so only the
         * first half counts when the halves repeat.
         */
        public float overlay() {
            List<Swatch> l = swatches;
            int n = l.size();
            if (n % 2 == 0 && n > 0 && l.subList(0, n / 2).equals(l.subList(n / 2, n))) l = l.subList(0, n / 2);
            float h = 0;
            for (Swatch w : l) h += w.height();
            return Math.min(1F, h / 16F);
        }

        @Override
        public String toString() {
            return name
                    + (sprite.isEmpty() ? "" : "@" + sprite)
                    + (count.isEmpty() ? "" : "#" + count)
                    + (swatches.isEmpty() ? "" : swatches.toString());
        }
    }

    public static final class Parsed {
        /** Everything in order: text runs, "#glyph_name" (spaces and swatches left out), "@HEAD" (a player head). */
        public final List<String> seq = new ArrayList<>();
        /** Indexes in {@link #seq} of the text runs DR drew in faux bold (each letter doubled): a quest's name words, "OBJECTIVES". */
        public final Set<Integer> bold = new HashSet<>();

        private boolean runBold;
        /** Zone alignment icon: "safe", "wild", "lawless", "chaotic", "war", or null. */
        public String zone;
        /** Status-row slots (ability, double jump, potion) in order, and single-letter key labels after them. */
        public final List<Slot> slots = new ArrayList<>();

        public final List<String> keys = new ArrayList<>();
        private Slot openSlot;
        /** Name of the last drawn (non-space) glyph; item sprites in slot frames so far. */
        private String lastGlyph;

        private int sprites;
        /** Visible text runs, trimmed, in order. */
        public final List<String> texts = new ArrayList<>();
        /** Any private-use glyph at all (a DR HUD component, whether or not the pack's font could be read). */
        public boolean glyphs;
        /**
         * Bar segment widths; tall = the player's own HP bar (region tab). {@code guard}: the grey cells with the shield icon
         * DR draws over the left end while Divine Protection lasts ({@code top_bar_tall_guard_N}).
         */
        public int track, health, overhealth, guard;

        public boolean tall, food;
        /** Ring frames 0–40, -1 when the ring is not drawn (DR hides it while full). */
        public int energy = -1, mana = -1;
        /** Status effects drawn in this component, in order. */
        public final List<Effect> effects = new ArrayList<>();
        /** The effect tiny digits currently attach to (closed by any other drawn glyph). */
        private Effect open;

        /** HP fraction of the bar in this component, or -1 without one. */
        public float fraction() {
            return track > 0 ? Math.max(0F, Math.min(1F, health / (float) track)) : -1F;
        }

        public boolean hasBar() {
            return track > 0;
        }

        /** The names of the glyphs drawn, in order; consecutive repeats of one are written {@code name*n}. */
        List<String> glyphNames() {
            List<String> out = new ArrayList<>();
            String last = null;
            int n = 0;
            for (String t : seq) {
                if (!t.startsWith("#")) continue;
                String name = t.substring(1);
                if (name.equals(last)) {
                    n++;
                    continue;
                }
                if (last != null) out.add(n > 1 ? last + "*" + n : last);
                last = name;
                n = 1;
            }
            if (last != null) out.add(n > 1 ? last + "*" + n : last);
            return out;
        }

        /** The text runs DR drew in faux bold, in order. */
        List<String> boldRuns() {
            List<String> out = new ArrayList<>();
            for (int i = 0; i < seq.size(); i++) if (bold.contains(i)) out.add(seq.get(i));
            return out;
        }

        public String describe() {
            return describe(false);
        }

        /**
         * {@link #describe()} for the debug log: with {@code detail}, the names of the glyphs drawn (in order, a run of one glyph as
         * {@code name*3}) and the text runs DR drew in bold, after the keys and before the panel sequence. Read by people only, never parsed back.
         */
        public String describe(boolean detail) {
            StringBuilder b = new StringBuilder("texts=").append(texts);
            if (track > 0)
                b.append(" bar=").append(health).append('/').append(track).append(tall ? " tall" : "");
            if (overhealth > 0) b.append(" over=").append(overhealth);
            if (guard > 0) b.append(" guard=").append(guard);
            if (energy >= 0) b.append(" energy=").append(energy).append("/40");
            if (mana >= 0) b.append(" mana=").append(mana).append("/40");
            if (food) b.append(" food");
            if (!effects.isEmpty()) b.append(" effects=").append(effects);
            if (zone != null) b.append(" zone=").append(zone);
            if (!slots.isEmpty()) b.append(" slots=").append(slots);
            if (!keys.isEmpty()) b.append(" keys=").append(keys);
            if (detail) {
                List<String> names = glyphNames();
                if (!names.isEmpty()) b.append(" glyphs=").append(names);
                List<String> boldRuns = boldRuns();
                if (!boldRuns.isEmpty()) b.append(" bold=").append(boldRuns);
            }
            // Panel swatches in order with the text around them (width:colour:kind) — to read DR's objective bars.
            if (texts.contains("OBJECTIVES")) {
                StringBuilder sw = new StringBuilder();
                for (String t : seq)
                    if (t.startsWith("%") || (!t.startsWith("#") && !t.startsWith("@")))
                        sw.append(t.startsWith("%") ? t : "|" + t + "|").append(' ');
                b.append(" seq=").append(sw.toString().trim());
            }
            return b.toString();
        }
    }

    /** DR's fonts with glyphs DRT reads: the HUD (boss bars, tab list) and the nameplates (mob debuff icons). */
    private static final String[] FONTS = {"hud", "nameplate"};

    private static final Pattern BAR =
            Pattern.compile("^top_bar_(tall_)?(?:.*?_)?(track|health|overhealth|guard)_(\\d+)$");
    private static volatile Map<Integer, Glyph> glyphs = Map.of();
    /** Counts every table that was installed (a resource reload, or a retry that found glyphs): readers drop what they parsed with an older one. */
    private static volatile int generation = 0;

    private static volatile boolean loaded = false;
    private static long lastTry = 0;
    private static final String RELOAD_ID = "dr_glyph_table";

    /** Private-use area: DR's HUD glyphs and the spacers between them. U+FFFC = an inline sprite (player head). */
    public static boolean isGlyph(int cp) {
        return Glyphs.isPrivateUse(cp) || cp == 0xFFFC;
    }

    public static Parsed parse(Component c) {
        return parse(c, c == null ? Map.of() : table());
    }

    /** {@link #parse(Component)} against an explicit glyph table. */
    public static Parsed parse(Component c, Map<Integer, Glyph> table) {
        Parsed p = new Parsed();
        if (c == null) return p;
        StringBuilder run = new StringBuilder();
        // Spacers between two text characters: a small step back followed by the same character is DR's faux bold
        // (draw, step back width - 1, draw again) — skipped; any other spacer ends the text run.
        int[] space = {0};
        c.visit(
                (Style style, String text) -> {
                    boolean rewind = isRewind(style);
                    if (rewind) {
                        p.glyphs = true;
                        return Optional.empty();
                    }
                    for (int i = 0; i < text.length(); ) {
                        int cp = text.codePointAt(i);
                        i += Character.charCount(cp);
                        if (!isGlyph(cp)) {
                            if (space[0] != 0) {
                                boolean bold = space[0] < 0
                                        && space[0] >= -9
                                        && run.length() > 0
                                        && run.codePointBefore(run.length()) == cp;
                                space[0] = 0;
                                if (bold) {
                                    p.runBold = true;
                                    continue;
                                }
                                flush(p, run);
                            }
                            run.appendCodePoint(cp);
                            continue;
                        }
                        p.glyphs = true;
                        Glyph sp = table.get(cp);
                        if (sp != null && sp.name().equals("space")) {
                            space[0] += sp.frame();
                            continue;
                        }
                        space[0] = 0;
                        flush(p, run);
                        if (cp == 0xFFFC) {
                            p.seq.add("@HEAD");
                            // An item sprite in DR's slot frame (status row): the class ability's icon, its cooldown
                            // drawn over it.
                            boolean inFrame = p.lastGlyph != null && p.lastGlyph.startsWith("hotbar_offhand");
                            p.openSlot = null;
                            // In order: the class ability's sprite (before the dash icon), then the ability artifact's.
                            if (inFrame) {
                                p.slots.add(p.openSlot = new Slot(p.sprites++ == 0 ? "ability" : "artifact"));
                                if (style.getFont() instanceof FontDescription.AtlasSprite a)
                                    p.openSlot.sprite = a.spriteId().toString();
                            }
                            continue;
                        }
                        Glyph g = table.get(cp);
                        if (g == null) continue;
                        if (g.name().startsWith("strip_")) {
                            if (style.getColor() != null) {
                                Swatch sw = Swatch.of(
                                        Integer.parseInt(g.name().substring(6)),
                                        style.getColor().getValue());
                                if (p.openSlot != null) p.openSlot.swatches.add(sw);
                                // For the panels: "%width:colour:kind" (an objective's bar = its track + fill
                                // swatches).
                                p.seq.add("%" + sw.width() + ":" + sw.colour() + ":" + sw.kind());
                            }
                            continue;
                        }
                        glyph(p, g, cp);
                    }
                    return Optional.empty();
                },
                Style.EMPTY);
        flush(p, run);
        return p;
    }

    /** Text in DR's rewind font: a negative space as wide as the text (it follows the bold text it rewinds over). */
    private static boolean isRewind(Style style) {
        FontDescription f = style.getFont();
        return f instanceof FontDescription.Resource r && r.id().getPath().endsWith("hud_rewind");
    }

    private static void flush(Parsed p, StringBuilder run) {
        String t = Strip.strip(run.toString()).trim();
        run.setLength(0);
        boolean wasBold = p.runBold;
        p.runBold = false;
        if (t.isEmpty()) return;
        p.texts.add(t);
        p.seq.add(t);
        if (wasBold) p.bold.add(p.seq.size() - 1);
        if (SLOT_LETTER.matcher(t).matches()) {
            p.keys.add(t.substring(0, 1));
            p.openSlot = null;
        } // "F" (or "FF": its shadow copy)
        else if (p.openSlot != null && DIGITS.matcher(t).matches() && p.openSlot.count.isEmpty()) p.openSlot.count = t;
        else p.openSlot = null;
    }

    private static void glyph(Parsed p, Glyph g, int cp) {
        String n = g.name();
        p.lastGlyph = n;
        if (!n.startsWith("space")) p.seq.add("#" + n);
        if (n.equals("dash") || n.equals("double_jump") || n.equals("potion_health")) {
            p.slots.add(p.openSlot = new Slot(n));
            return;
        }
        if (n.startsWith("hotbar_offhand")) return; // the slot frame DR draws behind the potion: keep the open slot
        p.openSlot = null;
        if (n.startsWith("align_")) {
            if (p.zone == null) p.zone = n.substring(6);
            return;
        }
        if (n.startsWith("tiny_")) {
            if (p.open != null) p.open.value.append(n.equals("tiny_pct") ? "%" : n.substring(5));
            return;
        }
        p.open = null;
        if (n.startsWith("effect_")) {
            p.effects.add(p.open = new Effect(n.substring(7), cp, g.font()));
            return;
        }
        Matcher m = BAR.matcher(n);
        if (m.matches()) {
            int w = Integer.parseInt(m.group(3));
            if (m.group(1) != null) p.tall = true;
            switch (m.group(2)) {
                case "track":
                    p.track += w;
                    break;
                case "health":
                    p.health += w;
                    break;
                case "guard":
                    p.guard += w;
                    break;
                default:
                    p.overhealth += w;
                    break;
            }
            return;
        }
        if (n.equals("ring_energy") || n.equals("ring_energy_low")) p.energy = Math.max(p.energy, g.frame());
        else if (n.equals("ring_energy_out")) p.energy = Math.max(p.energy, 0);
        else if (n.equals("ring_mana")) p.mana = Math.max(p.mana, g.frame());
        else if (n.startsWith("food_")) p.food = true;
    }

    /**
     * Registers the reload listener: the glyph table is re-read when a resource reload has completed (the server pack loads
     * after the join, a pack change reloads again), with the resource manager that reload produced. Reading it any earlier
     * (when the selected packs change) can still see the old manager.
     */
    public static void init(ModuleContext ctx) {
        ctx.lifecycle().onResourceReload(RELOAD_ID, DrHudText::reload);
    }

    private static void reload(ResourceManager rm) {
        install(load(rm));
    }

    /** Makes this the glyph table and counts a new generation. */
    public static void install(Map<Integer, Glyph> table) {
        glyphs = table;
        loaded = true;
        generation++;
    }

    /**
     * The table's generation: it changes whenever the table does. A result parsed under an older one may be wrong (an empty table
     * reads every glyph as nothing) and must be parsed again.
     */
    public static int generation() {
        table();
        return generation;
    }

    /**
     * The glyph table of the loaded pack. A table that is empty is never final: until glyphs were read, the live resource manager is
     * tried again every 10 s (DR's pack may be selected but not loaded yet); the reload listener installs the table of every completed reload.
     */
    private static Map<Integer, Glyph> table() {
        Map<Integer, Glyph> t = glyphs;
        if (!t.isEmpty()) return t;
        long now = System.currentTimeMillis();
        if (loaded && now - lastTry < 10000L) return t;
        lastTry = now;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) return t;
        Map<Integer, Glyph> read = load(mc.getResourceManager());
        if (!read.isEmpty() || !loaded) install(read);
        return glyphs;
    }

    private static Map<Integer, Glyph> load(ResourceManager rm) {
        Map<Integer, Glyph> out = new HashMap<>();
        for (String font : FONTS) {
            try {
                Optional<Resource> res =
                        rm.getResource(Identifier.fromNamespaceAndPath("dungeonrealms", "font/" + font + ".json"));
                if (res.isEmpty()) continue;
                try (Reader r = res.get().openAsReader()) {
                    for (Map.Entry<Integer, Glyph> e : load(r, font).entrySet())
                        out.putIfAbsent(e.getKey(), e.getValue());
                }
            } catch (Exception e) {
                ModInfo.LOGGER.warn("[DRT] could not read DR's " + font + " font", e);
            }
        }
        return out;
    }

    static Map<Integer, Glyph> load(Reader r) {
        return load(r, "hud");
    }

    /** Bitmap glyphs of a font JSON: codepoint → (file name, frame in its strip, font). */
    static Map<Integer, Glyph> load(Reader r, String font) {
        Map<Integer, Glyph> out = new HashMap<>();
        JsonObject root = JsonParser.parseReader(r).getAsJsonObject();
        for (JsonElement el : root.getAsJsonArray("providers")) {
            JsonObject pr = el.getAsJsonObject();
            if (pr.has("type") && "space".equals(pr.get("type").getAsString()) && pr.has("advances")) {
                // Spacers: frame = the advance in pixels (whole pixels; DR's are ±1 … ±256)
                for (Map.Entry<String, JsonElement> a :
                        pr.getAsJsonObject("advances").entrySet())
                    out.putIfAbsent(
                            a.getKey().codePointAt(0),
                            new Glyph("space", Math.round(a.getValue().getAsFloat()), font));
                continue;
            }
            if (!pr.has("type") || !"bitmap".equals(pr.get("type").getAsString()) || !pr.has("chars")) continue;
            String file = pr.get("file").getAsString();
            String name = file.substring(Math.max(file.lastIndexOf('/'), file.indexOf(':')) + 1)
                    .replace(".png", "");
            JsonArray rows = pr.getAsJsonArray("chars");
            int frame = 0;
            for (JsonElement row : rows) {
                String s = row.getAsString();
                for (int i = 0; i < s.length(); ) {
                    int cp = s.codePointAt(i);
                    i += Character.charCount(cp);
                    if (cp != 0) out.put(cp, new Glyph(name, frame, font));
                    frame++;
                }
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ mob nameplates

    /**
     * DR's nameplate (a text display riding a mob or player), 2026-11:
     *   "☣ Friendly Bandit [Lv 15]"  /  "[DOG] Player1 [Lv 105 ROG]" (guild tag, then the name in its alignment colour)
     *   "▮▮▮▮▮▮▮▮▮▮▮▮▮▮▮ 224 ▮▮▮▮▮▮▮▮▮▮▮▮▮▮▮" + a rewind + the charge bar + debuff icons — 30 cells, coloured = HP left.
     * Named elites have a bold name. The charge bar (31 slots, each a third-step glyph in an element's colour, several
     * elements side by side) fills as hits apply an element: on a mob as you hit it, on you as you get hit.
     */
    public static final class Plate {
        public String name = "", cls, guild;
        /** Name colour from DR (§-code of the name's own style; players: their alignment), e.g. white mobs, grey / yellow / red players. */
        public String nameColour = "§f";
        /** The legacy colour of DR's element mark in front of the name ("☣ "), or null when the name has none or it was not coloured. */
        public @Nullable String markColour;
        /** RGB of the name (DR may use a non-legacy colour; nameColour is the nearest legacy code). */
        public int nameRgb = 0xFFFFFF;
        /** DR draws the name bold: named elites / elites. */
        public boolean bold;

        public int level, hp = -1, cells, filled;
        /**
         * Overhealth (gold cells after the health) and guard (white cells from the left), per the 2026-11 notes; not
         * counted in filled. While there is overhealth the bar stands for health + overhealth, so it can't size max HP.
         */
        public int over, guard;
        /** Overhealth in HP when the plate prints it after the HP ("+N"), else 0 (then only the gold cells). */
        public int overHp;

        public final List<Effect> effects = new ArrayList<>();
        /** Charge bar segments in order: {rgb, thirds}; chargeSlots = the bar's length in slots (0 = no bar). */
        public final List<int[]> charge = new ArrayList<>();

        public int chargeSlots;

        public boolean hasHealth() {
            return cells > 0 && hp >= 0;
        }
    }

    /** The nameplate's parts, or null when it isn't a DR mob nameplate with a health line. */
    public static Plate plate(Component c) {
        return c == null ? null : plate(c, table());
    }

    /**
     * The level a mob's nameplate states, 0 when it states none. DR shows a mob at full health as a one-line plate
     * ("\u00a7dRed Wizard\u00a7r\u00a77 [Lv 72]", no bar), which {@link #plate} does not take (it needs a health line), so this
     * reads the level from that first line alone.
     */
    public static int levelOf(Component c) {
        return c == null ? 0 : levelOfText(c.getString());
    }

    static int levelOfText(String text) {
        if (text == null) return 0;
        String first = Strip.strip(text.split("\n", 2)[0]).trim();
        Nameplate np = first.startsWith("[") ? null : Nameplate.parseClean(first);
        if (np == null || np.classTag() != null || np.name().isEmpty()) return 0;
        int level = np.level();
        return level >= 1 && level <= 200 ? level : 0;
    }

    /** {@link #plate(Component)} against an explicit glyph table. */
    public static Plate plate(Component c, Map<Integer, Glyph> table) {
        Parsed fx = new Parsed();
        PlateRules.Scan scan = new PlateRules.Scan(cp -> {
            Glyph g = table.get(cp);
            if (g != null) glyph(fx, g, cp);
        });
        c.visit(
                (Style style, String text) -> {
                    TextColor col = style.getColor();
                    int rgb = col != null ? col.getValue() : -1;
                    boolean bold = style.isBold();
                    for (int i = 0; i < text.length(); ) {
                        int cp = text.codePointAt(i);
                        i += Character.charCount(cp);
                        scan.accept(cp, rgb, bold);
                    }
                    return Optional.empty();
                },
                Style.EMPTY);
        Plate pl = PlateRules.finish(scan);
        if (pl != null) pl.effects.addAll(fx.effects);
        return pl;
    }

    private static Map<Integer, Glyph> byNameFor;
    private static final Map<String, Effect> BY_NAME = new HashMap<>();

    /** DR's glyph for a bitmap name ("golden_sword", "effect_speed") as a drawable, or null when the pack lacks it. */
    public static Effect glyph(String name) {
        Map<Integer, Glyph> t = table();
        if (t != byNameFor) {
            byNameFor = t;
            BY_NAME.clear();
            for (Map.Entry<Integer, Glyph> e : t.entrySet()) {
                Glyph gl = e.getValue();
                if (!"hud".equals(gl.font())) continue;
                if (gl.frame() == 0 && !gl.name().equals("space"))
                    BY_NAME.putIfAbsent(gl.name(), new Effect(gl.name(), e.getKey(), "hud"));
            }
        }
        return BY_NAME.get(name);
    }

    /**
     * Draws DR's own icon for an effect (its pack glyph, white so the pack's text shader leaves it in place) with its
     * value in small print after it; returns the width used. 9 px tall, top at y.
     */
    public static int drawEffect(GuiGraphicsExtractor g, Font font, Effect e, int x, int y) {
        return drawEffect(g, font, e, x, y, false);
    }

    /**
     * The class icons of DR's skill tree (the class tabs of "Profile &gt; Skill Tree"): a glyph of the {@code dungeonrealms:menu}
     * font in the tab's colour (owner's dialogs, 2026-12-24).
     */
    private static final Map<String, int[]> CLASS_ICONS = Map.of(
            "Rogue", new int[] {0xE23B, 0x55FFFF},
            "Reaver", new int[] {0xE23C, 0x555555},
            "Warrior", new int[] {0xE23D, 0xFF5555},
            "Paladin", new int[] {0xE23E, 0x55FF55});

    /** The skill tree's icon of {@code cls} ("Rogue", "Reaver", "Warrior", "Paladin"), or null for another or none. */
    public static @Nullable Component classIcon(@Nullable String cls) {
        int[] g = cls == null ? null : CLASS_ICONS.get(cls.trim());
        if (g == null) return null;
        return Component.literal(new String(Character.toChars(g[0])))
                .withStyle(Style.EMPTY
                        .withFont(
                                new FontDescription.Resource(Identifier.fromNamespaceAndPath("dungeonrealms", "menu")))
                        .withColor(TextColor.fromRgb(g[1])));
    }

    /** The glyph's 1 px outline: it is drawn black at these four offsets before the glyph itself (a white glyph is lost on a light bar). */
    private static final int[][] OUTLINE = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};

    /** {@link #drawEffect(GuiGraphicsExtractor, Font, Effect, int, int)}; {@code outline} first draws the glyph in black at {@link #OUTLINE}'s four offsets. */
    public static int drawEffect(GuiGraphicsExtractor g, Font font, Effect e, int x, int y, boolean outline) {
        Component icon = Component.literal(new String(Character.toChars(e.cp)))
                .withStyle(Style.EMPTY.withFont(
                        new FontDescription.Resource(Identifier.fromNamespaceAndPath("dungeonrealms", e.font))));
        if (outline) for (int[] o : OUTLINE) g.text(font, icon, x + o[0], y + 2 + o[1], 0xFF000000, false);
        g.text(font, icon, x, y + 2, 0xFFFFFFFF, false);
        int w = Math.max(9, font.width(icon));
        String v = e.value();
        if (v.isEmpty()) return w;
        scaledText(g, font, "\u00a7f" + v, x + w, y + 4, 0.55F);
        return w + (int) Math.ceil(font.width(v) * 0.55F) + 1;
    }

    /** {@code s} at {@code (x, y)} scaled by {@code sc}, with shadow. */
    private static void scaledText(GuiGraphicsExtractor g, Font font, String s, int x, int y, float sc) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(sc, sc);
        g.text(font, s, 0, 0, 0xFFFFFFFF, true);
        g.pose().popMatrix();
    }

    private DrHudText() {}
}
