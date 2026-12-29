package com.drtheory.companion.feature.maptools.model;

import com.drtheory.companion.feature.map.region.RegionPaint;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Undo / redo of paint strokes. One stroke (a drag, a fill) is one step: {@link #begin}, then {@link #touch} each chunk
 * before it is changed, then {@link #end}, which records the chunks' before and after. Keeps the last {@value #LIMIT} steps
 * (the owner asked for at least 50); a new stroke clears the redo stack. Pure.
 */
public final class PaintHistory {

    public static final int LIMIT = 100;

    private record Step(Map<Long, List<RegionPaint.Entry>> before, Map<Long, List<RegionPaint.Entry>> after) {}

    private final Deque<Step> undo = new ArrayDeque<>(), redo = new ArrayDeque<>();
    private Map<Long, List<RegionPaint.Entry>> open;

    public void begin() {
        open = new HashMap<>();
    }

    /** Remembers a chunk's entries before its first change in this stroke. */
    public void touch(RegionPaint paint, long pos) {
        if (open != null && !open.containsKey(pos)) open.put(pos, paint.get(pos));
    }

    /** Closes the stroke; a stroke that changed nothing is not recorded. Returns whether a step was recorded. */
    public boolean end(RegionPaint paint) {
        Map<Long, List<RegionPaint.Entry>> before = open;
        open = null;
        if (before == null) return false;
        Map<Long, List<RegionPaint.Entry>> after = new HashMap<>();
        before.forEach((pos, b) -> {
            List<RegionPaint.Entry> a = paint.get(pos);
            if (!a.equals(b)) after.put(pos, a);
        });
        if (after.isEmpty()) return false;
        before.keySet().retainAll(after.keySet());
        undo.addLast(new Step(before, after));
        while (undo.size() > LIMIT) undo.removeFirst();
        redo.clear();
        return true;
    }

    public boolean undo(RegionPaint paint) {
        Step s = undo.pollLast();
        if (s == null) return false;
        s.before().forEach(paint::set);
        redo.addLast(s);
        return true;
    }

    public boolean redo(RegionPaint paint) {
        Step s = redo.pollLast();
        if (s == null) return false;
        s.after().forEach(paint::set);
        undo.addLast(s);
        return true;
    }

    public int undoSize() {
        return undo.size();
    }

    public int redoSize() {
        return redo.size();
    }
}
