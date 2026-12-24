package com.drtheory.companion.feature.map.view;

import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.core.domain.world.MapLayers;
import com.drtheory.companion.feature.map.DungeonWorlds;
import com.drtheory.companion.feature.map.MapPresets;
import com.drtheory.companion.feature.map.MapTokens;
import com.drtheory.companion.feature.map.WorldOptions;
import com.drtheory.companion.feature.map.model.ChipBar;
import com.drtheory.companion.feature.map.model.CoordsMenu;
import com.drtheory.companion.feature.map.model.MapFrame;
import com.drtheory.companion.feature.map.model.MapNav;
import com.drtheory.companion.feature.map.model.Popups;
import com.drtheory.companion.ui.CoreTokens;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntPredicate;
import java.util.function.Predicate;
import net.minecraft.network.chat.Component;

/** Drawing of the map screen's bottom-bar chips and the small pop-up lists (coordinates menu, drop-downs). */
final class MapPopupsView {

    private static final String LOCK_TIP = "Clear the preset to change layer";

    private MapPopupsView() {}

    /** A boxed list of 14 px rows; the hovered row and the {@code current} ones are highlighted. */
    static void drawList(Painter g, int x, int top, int w, List<String> labels, int hover, IntPredicate current) {
        MapDraw.rect(g, x - 1, top - 1, x + w + 1, top + labels.size() * 14 + 1, CoreTokens.ACCENT);
        MapDraw.rect(g, x, top, x + w, top + labels.size() * 14, MapTokens.SCREEN_BG);
        for (int i = 0; i < labels.size(); i++) {
            boolean lit = hover == i || current.test(i);
            if (lit) MapDraw.rect(g, x, top + i * 14, x + w, top + i * 14 + 14, CoreTokens.ROW);
            MapDraw.text(
                    g, labels.get(i), x + 6, top + i * 14 + 3, lit ? CoreTokens.WHITE : MapTokens.LIST_TEXT, false);
        }
    }

    static void drawMenu(Painter g, CoordsMenu menu, int w, int hover) {
        List<String> items = menu.items();
        drawList(g, menu.x(), menu.y(), w, items, hover, i -> false);
        MapDraw.text(
                g, menu.bx() + ", " + menu.bz(), menu.x(), menu.y() + items.size() * 14 + 3, CoreTokens.MUTED, true);
    }

    static void drawChips(
            Painter g,
            List<ChipBar.Chip> chips,
            int py,
            int ph,
            int mx,
            int my,
            Predicate<ChipBar.Chip> selected,
            Predicate<ChipBar.Chip> lockedChip) {
        for (ChipBar.Chip c : chips) {
            int y = ChipBar.chipY(c, py, ph);
            boolean sel = selected.test(c);
            boolean hover = mx >= c.x() && mx < c.x() + c.w() && my >= y && my < y + 18;
            boolean locked = lockedChip.test(c);
            if (locked && hover) g.hoverTooltip(List.of(Component.literal(LOCK_TIP)), mx, my);
            MapDraw.rect(
                    g,
                    c.x(),
                    y,
                    c.x() + c.w(),
                    y + 18,
                    sel && !locked ? CoreTokens.ROW : hover && !locked ? CoreTokens.HOVER_STRONG : CoreTokens.TAB_IDLE);
            if (sel && !locked) MapDraw.rect(g, c.x(), y + 16, c.x() + c.w(), y + 18, CoreTokens.ACCENT);
            boolean arrow =
                    c.type().equals("up") || c.type().equals("down") || c.type().equals("clearpreset");
            int tx = arrow
                    ? c.x() + (c.w() - MapDraw.width(g, c.label())) / 2
                    : c.x() + 6; // arrows sit centred in their chip
            MapDraw.text(
                    g,
                    c.label(),
                    tx,
                    y + 5,
                    locked ? MapTokens.CHIP_LOCKED_TEXT : sel ? CoreTokens.WHITE : CoreTokens.TAB_TEXT,
                    false);
        }
    }

    static boolean chipSelected(ChipBar.Chip c, MapNav nav, Popups pop) {
        String world = nav.world();
        return switch (c.type()) {
            case "world" -> c.value().equals(world);
            case "presets" -> nav.preset() != null || pop.presetsOpen();
            case "dungeons" ->
                WorldOptions.kind(world) == WorldOptions.Kind.DUNGEON || pop.openKind() == WorldOptions.Kind.DUNGEON;
            case "conquest" ->
                WorldOptions.kind(world) == WorldOptions.Kind.CONQUEST || pop.openKind() == WorldOptions.Kind.CONQUEST;
            case "villages" ->
                WorldOptions.kind(world) == WorldOptions.Kind.VILLAGE || pop.openKind() == WorldOptions.Kind.VILLAGE;
            case "mode" -> c.value().equals(nav.mode());
            case "band" -> MapLayers.isBand(nav.layer()) && !ChipBar.AUTO.equals(nav.mode());
            default -> false;
        };
    }

    static void drawPresets(Painter g, MapNav nav, Popups pop, ChipBar bar, MapFrame f, int mx, int my) {
        int off = nav.preset() != null ? 1 : 0;
        drawList(
                g,
                bar.presetsChipX(),
                pop.presetsTop(f.py(), f.ph()),
                pop.presetsWidth(),
                pop.presetRows(),
                pop.presetsChoice(mx, my, f.py(), f.ph()),
                i -> nav.preset() != null
                        && i >= off
                        && MapPresets.of(nav.world()).get(i - off) == nav.preset());
    }

    static void drawInstances(Painter g, MapNav nav, Popups pop, ChipBar bar, MapFrame f, int mx, int my) {
        List<String> labels = new ArrayList<>();
        for (String d : pop.instanceList()) labels.add(DungeonWorlds.label(d));
        drawList(
                g,
                bar.kindX(pop.openKind()),
                pop.instanceTop(f.py(), f.ph()),
                pop.instanceWidth(),
                labels,
                pop.instanceChoice(mx, my, f.py(), f.ph()),
                i -> pop.instanceList().get(i).equals(nav.world()));
    }
}
