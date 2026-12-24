package com.drtheory.companion.feature.map.model;

import com.drtheory.companion.core.domain.world.MapLayers;
import com.drtheory.companion.core.domain.world.MapWorld;
import com.drtheory.companion.feature.map.ChipRow;
import com.drtheory.companion.feature.map.DungeonWorlds;
import com.drtheory.companion.feature.map.MapPresets;
import com.drtheory.companion.feature.map.WorldOptions;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.ToIntFunction;

/**
 * The map screen's bottom bar: which chips exist, how they are laid out (one row or two, normal or compact padding)
 * and where each ended up. Pure: text widths come in as a function.
 */
public final class ChipBar {

    public static final int CLOSE_W = 70, ROW_H = 20;
    public static final String AUTO = "auto";
    private static final String[][] WORLDS = {
        {MapWorld.WEFERI, "Weferi Island"}, {MapWorld.ANDALUCIA, "Andalucia"}, {MapWorld.AVALON, "Avalon City"}
    };

    /** type: world, mode, up / down (band picker buttons) or band (the picker's label). */
    public record Chip(String label, int x, int w, String type, String value, boolean upper) {}

    /** One chip before it is placed: text width (or a fixed width for the arrows), group (worlds / layer modes / band picker) and the narrowest text it may be cut to. */
    record Entry(String label, String type, String value, int group, int textW, int fixedW, int minTextW) {}

    /** What the chips depend on: the viewed world and layer, the active preset and view, and the maps of each instance kind. */
    public record Inputs(
            String world,
            String layer,
            MapPresets.Preset preset,
            MapPresets.View presetView,
            Function<WorldOptions.Kind, List<String>> maps) {}

    private final ToIntFunction<String> textW;
    private boolean twoRows, compact, tight;
    private int presetsChipX, presetsChipW;
    private final int[] chipX = new int[WorldOptions.Kind.values().length], chipW = new int[chipX.length];

    public ChipBar(ToIntFunction<String> textW) {
        this.textW = textW;
    }

    public boolean twoRows() {
        return twoRows;
    }

    public int presetsChipX() {
        return presetsChipX;
    }

    public int presetsChipW() {
        return presetsChipW;
    }

    /** Where the chip of this instance kind sat in the last layout. */
    public int kindX(WorldOptions.Kind k) {
        return chipX[k.ordinal()];
    }

    public int kindW(WorldOptions.Kind k) {
        return chipW[k.ordinal()];
    }

    public static int chipY(Chip c, int py, int ph) {
        return py + ph - 24 - (c.upper() ? ROW_H : 0);
    }

    /** The y of the row that holds the world chips and the two drop-down chips (the drop-downs open upward from it). */
    public int worldRowY(int py, int ph) {
        return py + ph - 24 - (twoRows ? ROW_H : 0);
    }

    /** The chip under the point, or null. */
    public static Chip hit(List<Chip> chips, double x, double y, int py, int ph) {
        for (Chip c : chips) {
            int cy = chipY(c, py, ph);
            if (x >= c.x() && x < c.x() + c.w() && y >= cy && y < cy + 18) return c;
        }
        return null;
    }

    private int pad() {
        return compact ? 6 : 12;
    }

    private int gap() {
        return compact ? 2 : 4;
    }

    private int groupGap() {
        return compact ? 4 : 8;
    }

    private int w(String s) {
        return textW.applyAsInt(s);
    }

    /** The chips of the bottom bar, unplaced. {@code worst}: the longest labels they can take (for deciding the layout). */
    List<Entry> entries(boolean worst, Inputs in) {
        List<Entry> es = new ArrayList<>();
        for (String[] wd : WORLDS) es.add(new Entry(wd[1], "world", wd[0], 0, w(wd[1]), 0, w(wd[1])));
        int dmin = w("Dungeons ▾");
        for (WorldOptions.Kind k : new WorldOptions.Kind[] {
            WorldOptions.Kind.DUNGEON, WorldOptions.Kind.CONQUEST, WorldOptions.Kind.VILLAGE
        }) {
            String dl = WorldOptions.chipLabel(k, in.maps().apply(k), in.world(), DungeonWorlds::label);
            if (dl == null) continue;
            es.add(new Entry(
                    dl,
                    k == WorldOptions.Kind.CONQUEST
                            ? "conquest"
                            : k == WorldOptions.Kind.VILLAGE ? "villages" : "dungeons",
                    "",
                    0,
                    w(dl),
                    0,
                    Math.min(w(dl), dmin)));
        }
        if (!MapPresets.of(in.world()).isEmpty()) {
            String pl = "Other Locations ▾";
            if (worst) {
                for (MapPresets.Preset p : MapPresets.of(in.world()))
                    if (w(p.name() + " ▾") > w(pl)) pl = p.name() + " ▾";
            } else if (in.preset() != null) {
                pl = in.preset().name() + " ▾";
            }
            es.add(new Entry(pl, "presets", "", 0, w(pl), 0, Math.min(w(pl), w("Other Locations ▾"))));
            if (in.preset() != null || worst) es.add(new Entry("×", "clearpreset", "", 0, 0, 16, 16));
        }
        for (String[] m : new String[][] {{"Auto", AUTO}, {"Surface", MapLayers.SURFACE}, {"Caves", MapLayers.CAVE}}) {
            es.add(new Entry(m[0], "mode", m[1], 1, w(m[0]), 0, w(m[0])));
        }
        es.add(new Entry("▲", "up", "", 2, 0, 16, 16));
        String bl = in.presetView() != null
                ? in.presetView().label()
                : MapLayers.bandNumber(in.layer()) != null
                        ? MapLayers.bandRange(MapLayers.bandNumber(in.layer()))
                        : "Y ---";
        int bw = Math.max(Math.max(w("Y -999–-984"), w("Y 48–79 (both)")), w(bl));
        es.add(new Entry(bl, "band", "", 2, bw, 0, Math.min(bw, w("Y -999–-984"))));
        es.add(new Entry("▼", "down", "", 2, 0, 16, 16));
        return es;
    }

    /** Widths of one row's entries for the current padding, or null when they do not fit {@code avail} even at their minimums. */
    private int[] rowWidths(List<Entry> row, int avail) {
        int[] nat = new int[row.size()], min = new int[row.size()];
        int gaps = 0;
        for (int i = 0; i < row.size(); i++) {
            Entry e = row.get(i);
            nat[i] = e.fixedW() > 0 ? e.fixedW() : e.textW() + pad();
            min[i] = minWidth(e);
            if (i > 0) gaps += row.get(i - 1).group() != e.group() ? groupGap() : gap();
        }
        return ChipRow.fit(nat, min, gaps, avail);
    }

    /** The narrowest a chip may get: its minimum text, or in the tight layout (very narrow windows) 40 % of its text. */
    private int minWidth(Entry e) {
        if (e.fixedW() > 0) return e.fixedW();
        int text = tight ? Math.min(e.minTextW(), Math.max(w("…"), e.textW() * 2 / 5)) : e.minTextW();
        return text + pad();
    }

    private static List<Entry> rowOf(List<Entry> es, boolean upper, boolean two) {
        List<Entry> out = new ArrayList<>();
        for (Entry e : es) if (!two || (e.group() == 0) == upper) out.add(e);
        return out;
    }

    private static int rowAvail(int pw, boolean upper, boolean two) {
        return pw - 12 - (two && upper ? 0 : CLOSE_W + 8); // the Close button sits at the right of the bottom row
    }

    /**
     * The rule for the bottom bar, evaluated with the longest labels so it does not jump while you pick things: try one row with normal padding, one
     * row compact (6 px padding, 2 px gaps), then two rows (worlds and drop-downs above, layer chips and Close below), normal then compact, and last the compact two rows
     * with labels allowed down to 40 % of their text (windows narrower than about 400 px). The first
     * that fits without cutting a label below its minimum wins.
     */
    public void decideRows(int pw, Inputs in) {
        List<Entry> es = entries(true, in);
        for (int attempt = 0; attempt < 5; attempt++) {
            twoRows = attempt >= 2;
            compact = attempt % 2 == 1 || attempt == 4;
            tight = attempt == 4;
            boolean fits = true;
            for (boolean upper : twoRows ? new boolean[] {true, false} : new boolean[] {false}) {
                if (rowWidths(rowOf(es, upper, twoRows), rowAvail(pw, upper, twoRows)) == null) fits = false;
            }
            if (fits) return;
        }
    }

    private String ellipsize(String label, int maxText) {
        if (w(label) <= maxText) return label;
        String t = label;
        while (t.length() > 1 && w(t + "…") > maxText) t = t.substring(0, t.length() - 1);
        return t + "…";
    }

    /** Places the chips for the window and remembers where the drop-down chips sat. */
    public List<Chip> chips(int px, int pw, Inputs in) {
        List<Entry> es = entries(false, in);
        List<Chip> out = new ArrayList<>();
        for (boolean upper : twoRows ? new boolean[] {false, true} : new boolean[] {false}) {
            List<Entry> row = rowOf(es, upper, twoRows);
            int[] ws = rowWidths(row, rowAvail(pw, upper, twoRows));
            if (ws == null) { // not even the tight layout fits: the minimums, the row runs under Close rather than
                // overlapping chips
                ws = new int[row.size()];
                for (int i = 0; i < ws.length; i++) ws[i] = minWidth(row.get(i));
            }
            int x = px + 6;
            for (int i = 0; i < row.size(); i++) {
                Entry e = row.get(i);
                if (i > 0) x += row.get(i - 1).group() != e.group() ? groupGap() : gap();
                String label = e.fixedW() > 0 ? e.label() : ellipsize(e.label(), ws[i] - pad());
                out.add(new Chip(label, x, ws[i], e.type(), e.value(), upper && twoRows));
                remember(e.type(), x, ws[i]);
                x += ws[i];
            }
        }
        return out;
    }

    private void remember(String type, int x, int w) {
        switch (type) {
            case "presets" -> {
                presetsChipX = x;
                presetsChipW = w;
            }
            case "dungeons" -> {
                chipX[WorldOptions.Kind.DUNGEON.ordinal()] = x;
                chipW[WorldOptions.Kind.DUNGEON.ordinal()] = w;
            }
            case "conquest" -> {
                chipX[WorldOptions.Kind.CONQUEST.ordinal()] = x;
                chipW[WorldOptions.Kind.CONQUEST.ordinal()] = w;
            }
            case "villages" -> {
                chipX[WorldOptions.Kind.VILLAGE.ordinal()] = x;
                chipW[WorldOptions.Kind.VILLAGE.ordinal()] = w;
            }
            default -> {}
        }
    }
}
