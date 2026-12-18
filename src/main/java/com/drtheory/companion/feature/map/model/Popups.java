package com.drtheory.companion.feature.map.model;

import com.drtheory.companion.feature.map.DungeonWorlds;
import com.drtheory.companion.feature.map.WorldOptions;
import java.util.List;
import java.util.function.ToIntFunction;

/**
 * The map screen's two drop-down lists above the bottom bar: the instance list ("Dungeons" / "Conquest" chip) and the
 * "Other Locations" presets. Which is open, what it lists and where its rows are.
 */
public final class Popups {

    private final ChipBar bar;
    private final InstanceMaps instances;
    private final MapNav nav;
    private final ToIntFunction<String> textW;
    private WorldOptions.Kind openKind;
    private boolean presetsOpen;
    private List<String> instanceList = List.of();

    public Popups(ChipBar bar, InstanceMaps instances, MapNav nav, ToIntFunction<String> textW) {
        this.bar = bar;
        this.instances = instances;
        this.nav = nav;
        this.textW = textW;
    }

    public WorldOptions.Kind openKind() {
        return openKind;
    }

    public boolean presetsOpen() {
        return presetsOpen;
    }

    public List<String> instanceList() {
        return instanceList;
    }

    public void openPresets() {
        presetsOpen = true;
        openKind = null;
    }

    public void closeInstances() {
        openKind = null;
    }

    public void closePresets() {
        presetsOpen = false;
    }

    /** Opens the instance list of a kind (re-read from disk); stays closed when it is empty. */
    public void openList(WorldOptions.Kind k) {
        instances.invalidate();
        instanceList = instances.of(k);
        openKind = instanceList.isEmpty() ? null : k;
    }

    /** Closes the instance list or the presets list, whichever is open; false when none is. */
    public boolean closeOne() {
        if (openKind != null) openKind = null;
        else if (presetsOpen) presetsOpen = false;
        else return false;
        return true;
    }

    public List<String> presetRows() {
        return BandStep.presetRows(nav.preset(), nav.world());
    }

    public int presetsTop(int py, int ph) {
        return PopupRows.top(bar.worldRowY(py, ph), presetRows().size());
    }

    public int presetsWidth() {
        int w = bar.presetsChipW();
        for (String r : presetRows()) w = Math.max(w, textW.applyAsInt(r) + 12);
        return w;
    }

    /** Index of the presets row under the pointer, or -1. */
    public int presetsChoice(double mx, double my, int py, int ph) {
        return PopupRows.choice(
                mx,
                my,
                bar.presetsChipX(),
                presetsWidth(),
                presetsTop(py, ph),
                presetRows().size());
    }

    public int instanceWidth() {
        int w = bar.kindW(openKind);
        for (String d : instanceList) w = Math.max(w, textW.applyAsInt(DungeonWorlds.label(d)) + 12);
        return w;
    }

    public int instanceTop(int py, int ph) {
        return PopupRows.top(bar.worldRowY(py, ph), instanceList.size());
    }

    /** Index of the instance row under the pointer, or -1. */
    public int instanceChoice(double mx, double my, int py, int ph) {
        return PopupRows.choice(mx, my, bar.kindX(openKind), instanceWidth(), instanceTop(py, ph), instanceList.size());
    }
}
