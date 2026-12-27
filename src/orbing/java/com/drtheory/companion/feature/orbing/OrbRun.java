package com.drtheory.companion.feature.orbing;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.Locale;
import java.util.function.IntPredicate;

/** Click decisions of the orbing run loop, free of Minecraft types so they can be tested. */
public final class OrbRun {

    /** What the cursor holds, relative to the selected orb type. */
    public enum Cursor {
        EMPTY,
        ORB,
        OTHER
    }

    /** The next action of an idle run. */
    public enum Step {
        PICKUP_ORB,
        CLICK_ITEM,
        NO_ORBS,
        FOREIGN_CURSOR
    }

    /**
     * Cursor empty: pick the orb stack up (or stop when there is none); orb on the cursor: click the item; anything else
     * on the cursor: stop (a click would swap or merge it).
     *
     * @param orbSlot menu slot of an orb stack of the selected type, -1 when there is none
     */
    public static Step next(Cursor cursor, int orbSlot) {
        return switch (cursor) {
            case ORB -> Step.CLICK_ITEM;
            case OTHER -> Step.FOREIGN_CURSOR;
            case EMPTY -> orbSlot >= 0 ? Step.PICKUP_ORB : Step.NO_ORBS;
        };
    }

    /** First candidate slot whose stack is an orb of the selected type, else -1. */
    public static int findOrbSlot(int[] candidates, IntPredicate isOrb) {
        for (int c : candidates) if (isOrb.test(c)) return c;
        return -1;
    }

    /**
     * Where to put the cursor stack back: the slot it came from while that is still empty, else the first empty
     * candidate, else -1 (leave it on the cursor; the server returns it when the screen closes).
     */
    public static int returnSlot(int origin, int[] candidates, IntPredicate isEmpty) {
        if (origin >= 0 && isEmpty.test(origin)) return origin;
        for (int c : candidates) if (isEmpty.test(c)) return c;
        return -1;
    }

    /** Where a click outside the panel goes. */
    public enum Route {
        PANEL,
        MARK_SLOT,
        CANCEL_MARK,
        SWALLOW,
        PASS
    }

    /**
     * Click routing. The panel's own area (handle included) is always the panel's. Otherwise, while a run is going or an
     * orb stack still has to be returned ({@code busy}), EVERY click is swallowed, collapsed or not: a slot click would
     * disturb the cursor and a click outside the window (slot -999) would drop the whole orb stack. Else, in mark mode a
     * left click marks and any other cancels; otherwise the click is the game's.
     */
    public static Route route(boolean inPanel, boolean busy, boolean markMode, int button) {
        if (inPanel) return Route.PANEL;
        if (busy) return Route.SWALLOW;
        if (markMode) return button == InputConstants.MOUSE_BUTTON_LEFT ? Route.MARK_SLOT : Route.CANCEL_MARK;
        return Route.PASS;
    }

    /** Whether a slot can be marked: main inventory and hotbar only (menu slots 9..44). */
    public static boolean markable(int slotIndex) {
        return slotIndex >= 9 && slotIndex <= 44;
    }

    /** Menu slots of the survival inventory menu: 0 craft result .. 45 offhand. */
    public static final int MENU_SLOTS = 46;

    /**
     * Whether a slot index may be clicked by the module: a real slot of the player inventory menu. Never -999 (outside the
     * window: throws the whole cursor stack) and never -1.
     */
    public static boolean safeSlot(int slot, int menuSlots) {
        return slot >= 0 && slot < Math.min(menuSlots, MENU_SLOTS);
    }

    /**
     * Whether a mouse RELEASE on the inventory screen must be swallowed. The game turns every release with a stack on the
     * cursor into a click: released outside the window (over our panel) it is slot -999, which throws the whole stack. So the
     * release of a press we swallowed (Start, Stop, Orb x1, panel buttons) must be swallowed too, and so must every release
     * while a run or a return is going.
     */
    public static boolean swallowRelease(boolean pressWasSwallowed, boolean busy) {
        return pressWasSwallowed || busy;
    }

    /**
     * Whether Esc / the inventory key must NOT close the screen: the module is involved (run, return or orb stack taken) and
     * the stack is still on the cursor or an orb is in flight. The caller puts the stack back first and the player presses
     * again once it is.
     */
    public static boolean blockClose(boolean involved, boolean orbOnCursor, boolean orbInFlight) {
        return involved && (orbOnCursor || orbInFlight);
    }

    /** What a stopped run does about the orb stack it holds on the cursor. */
    public enum Return {
        WAIT,
        CLICK_TO,
        DONE
    }

    /**
     * Returning the cursor stack is never clicked while an orb is in flight ({@code clicked}) or while the cursor shows
     * something else (the predicted marked item): that click would be a second orb. Once the cursor shows the orb stack
     * again and the item is back in its slot, click the free slot; an empty cursor means nothing is left to return.
     *
     * @param target slot to put the stack in, -1 when there is no free slot (the server returns it on close)
     */
    public static Return returnAction(boolean clicked, Cursor cursor, boolean itemInSlot, int target) {
        if (clicked) return Return.WAIT;
        return switch (cursor) {
            case EMPTY -> Return.DONE;
            case OTHER -> Return.WAIT;
            case ORB -> !itemInSlot ? Return.WAIT : target >= 0 ? Return.CLICK_TO : Return.DONE;
        };
    }

    /** An orb is settled when the item's rolls changed and the cursor shows the orb stack again (or is empty after the last orb). */
    public static boolean settled(boolean rollsChanged, Cursor cursor) {
        return rollsChanged && cursor != Cursor.OTHER;
    }

    /** Whether the run is over because the limit is used up (0 = no limit). */
    public static boolean limitReached(int limit, int used) {
        return limit > 0 && used >= limit;
    }

    /** The stop text when {@code line} rolled under the floor of the {@code minPct} % minimum: the buff seems inactive. */
    public static String buffOffMessage(String line, int minPct) {
        return "§cMinimum buff inactive: " + line + " rolled under the " + minPct
                + "% minimum: the buff seems inactive, or the setting does not match DR. The estimate is wrong. Fix"
                + " Settings > Orbing minimum, then start again";
    }

    /** A roll fraction as the panel prints it: "73.4%". */
    public static String pct1(double q) {
        return String.format(Locale.ROOT, "%.1f%%", q * 100);
    }

    private OrbRun() {}
}
