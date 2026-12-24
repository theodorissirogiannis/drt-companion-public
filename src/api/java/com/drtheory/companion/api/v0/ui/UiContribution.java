package com.drtheory.companion.api.v0.ui;

import com.drtheory.companion.api.v0.HudPhase;
import com.drtheory.companion.api.v0.SettingRef;
import com.drtheory.companion.core.id.Id;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.jspecify.annotations.Nullable;

/**
 * One thing a module puts on a surface. The host draws it while its module runs and {@code visible} (when given) holds.
 *
 * @param id unique across all modules; also the name in the failure log and the profiler ({@code drtcompanion:<owner>/<path>})
 * @param surface one of {@link UiSurface#ALL}
 * @param anchor the default position
 * @param order position among the contributions of the surface: ascending, ties keep registration order
 * @param visible the owner's boolean setting that shows or hides it (its toggle appears on the owner's settings page), or
 *     null: always visible
 * @param model the component tree (every surface but SLOT); rebuilt at tick rate or after {@code markDirty(id)}
 * @param slotModel the tree of one slot (SLOT only); built when that slot is drawn
 * @param screen which screens a SCREEN_SIDE panel docks to (null: every container screen)
 * @param input the input handlers by component key
 * @param phase OVERLAY only: the {@link HudPhase} after which it draws (null: {@link HudPhase#PANELS}); the host draws each
 *     phase's contributions in {@code renderOverlay(phase, ...)}
 * @param fixed true: the host places it at its anchor only, with no stored offset or scale and no entry in the layout editor
 *     (a screen tint, the world layer: nothing the player would move)
 * @param fullWindow SCREEN only: the screen's window is the whole screen minus a small margin, with no width cap (the title,
 *     tabs and footer chrome stay; the body fills the rest). Host screens never pause the game, with or without it.
 */
public record UiContribution(
        Id id,
        Id surface,
        UiAnchor anchor,
        int order,
        @Nullable SettingRef visible,
        @Nullable Supplier<UiNode> model,
        @Nullable Function<UiSlot, UiNode> slotModel,
        @Nullable Predicate<Screen> screen,
        UiInput input,
        @Nullable Id phase,
        boolean fixed,
        boolean fullWindow,
        @Nullable Supplier<UiAnchor> anchorSource) {

    /** The form before {@code anchorSource}: a static anchor. */
    public UiContribution(
            Id id,
            Id surface,
            UiAnchor anchor,
            int order,
            @Nullable SettingRef visible,
            @Nullable Supplier<UiNode> model,
            @Nullable Function<UiSlot, UiNode> slotModel,
            @Nullable Predicate<Screen> screen,
            UiInput input,
            @Nullable Id phase,
            boolean fixed,
            boolean fullWindow) {
        this(id, surface, anchor, order, visible, model, slotModel, screen, input, phase, fixed, fullWindow, null);
    }

    /** The form before {@code fullWindow}. */
    public UiContribution(
            Id id,
            Id surface,
            UiAnchor anchor,
            int order,
            @Nullable SettingRef visible,
            @Nullable Supplier<UiNode> model,
            @Nullable Function<UiSlot, UiNode> slotModel,
            @Nullable Predicate<Screen> screen,
            UiInput input,
            @Nullable Id phase,
            boolean fixed) {
        this(id, surface, anchor, order, visible, model, slotModel, screen, input, phase, fixed, false);
    }

    /** A movable contribution (the form before {@code fixed}). */
    public UiContribution(
            Id id,
            Id surface,
            UiAnchor anchor,
            int order,
            @Nullable SettingRef visible,
            @Nullable Supplier<UiNode> model,
            @Nullable Function<UiSlot, UiNode> slotModel,
            @Nullable Predicate<Screen> screen,
            UiInput input,
            @Nullable Id phase) {
        this(id, surface, anchor, order, visible, model, slotModel, screen, input, phase, false);
    }

    /** Position of a contribution whose module names none: after every official one. */
    public static final int DEFAULT_ORDER = 1000;

    public UiContribution {
        if (phase == null) phase = HudPhase.PANELS;
        if (!HudPhase.ORDER.contains(phase)) throw new IllegalArgumentException("unknown HUD phase: " + phase);
        if (!UiSurface.ALL.contains(surface)) throw new IllegalArgumentException("unknown UI surface: " + surface);
        boolean slot = surface.equals(UiSurface.SLOT);
        if (slot && slotModel == null) throw new IllegalArgumentException("a SLOT contribution needs a slotModel");
        if (!slot && model == null) throw new IllegalArgumentException("a contribution needs a model");
    }

    /** A contribution of any surface but SLOT. */
    public static UiContribution of(Id id, Id surface, UiAnchor anchor, int order, Supplier<UiNode> model) {
        return new UiContribution(
                id, surface, anchor, order, null, model, null, null, UiInput.NONE, null, false, false);
    }

    /**
     * A SCREEN contribution: {@code model} builds the screen's {@link UiScreenModel} (rebuilt at tick rate or after
     * {@code markDirty}); {@code input} gets the clicks (tab, footer button and list row keys), keys and the close.
     */
    public static UiContribution screen(Id id, int order, Supplier<UiScreenModel> model, UiInput input) {
        return new UiContribution(
                id,
                UiSurface.SCREEN,
                UiAnchor.at(UiAnchor.Edge.TOP_LEFT),
                order,
                null,
                () -> new UiNode.ScreenRoot(model.get()),
                null,
                null,
                input,
                null,
                true,
                false);
    }

    /** A SLOT contribution. */
    public static UiContribution slot(Id id, int order, Function<UiSlot, UiNode> slotModel) {
        return slot(id, order, UiAnchor.at(UiAnchor.Edge.TOP_LEFT), slotModel);
    }

    /**
     * A SLOT contribution placed by {@code anchor} on the 16 x 16 slot: the anchor's edge picks the slot corner and its
     * offsets move the tree from there (a decoration that extends past the slot starts at {@code -1, -1}).
     */
    public static UiContribution slot(Id id, int order, UiAnchor anchor, Function<UiSlot, UiNode> slotModel) {
        return new UiContribution(
                id, UiSurface.SLOT, anchor, order, null, null, slotModel, null, UiInput.NONE, null, false, false);
    }

    /** This contribution with the owner's visibility setting. */
    public UiContribution visibleWhen(SettingRef setting) {
        return new UiContribution(
                id,
                surface,
                anchor,
                order,
                setting,
                model,
                slotModel,
                screen,
                input,
                phase,
                fixed,
                fullWindow,
                anchorSource);
    }

    /** This contribution with a screen predicate. */
    public UiContribution onScreens(Predicate<Screen> screens) {
        return new UiContribution(
                id,
                surface,
                anchor,
                order,
                visible,
                model,
                slotModel,
                screens,
                input,
                phase,
                fixed,
                fullWindow,
                anchorSource);
    }

    /**
     * This OVERLAY or TOAST contribution drawn under every screen but a container screen. The host hides overlay and toast
     * contributions while a screen is open (except under the chat and in the layout editor), unless this or
     * {@link #onScreens} says otherwise: for what must stay on the screen whatever opens (a title, a notice), see
     * {@link #overContainers}. This is the rule of the world HUD (armour, hotbar items, status strip, ...): it is behind a
     * container screen and not relevant to it, so it is not drawn there.
     */
    public UiContribution underScreens() {
        return onScreens(s -> !(s instanceof AbstractContainerScreen<?>));
    }

    /** This OVERLAY or TOAST contribution drawn under every screen, containers too (a notice that must be seen whatever is open). */
    public UiContribution overContainers() {
        return onScreens(s -> true);
    }

    /** This contribution with input handlers. */
    public UiContribution withInput(UiInput handlers) {
        return new UiContribution(
                id,
                surface,
                anchor,
                order,
                visible,
                model,
                slotModel,
                screen,
                handlers,
                phase,
                fixed,
                fullWindow,
                anchorSource);
    }

    /** The HUD phase an OVERLAY contribution draws after ({@link HudPhase#PANELS} when none was given). */
    public Id phase() {
        return phase == null ? HudPhase.PANELS : phase;
    }

    /** This (OVERLAY) contribution drawn after HUD phase {@code p} (one of {@link HudPhase#ORDER}). */
    public UiContribution inPhase(Id p) {
        return new UiContribution(
                id,
                surface,
                anchor,
                order,
                visible,
                model,
                slotModel,
                screen,
                input,
                p,
                fixed,
                fullWindow,
                anchorSource);
    }

    /** This (SCREEN) contribution with a full-window screen: see {@code fullWindow}. */
    public UiContribution asFullWindow() {
        return new UiContribution(
                id, surface, anchor, order, visible, model, slotModel, screen, input, phase, fixed, true, anchorSource);
    }

    /** This contribution as {@code fixed}: placed at its anchor, never moved, scaled or listed in the layout editor. */
    public UiContribution asFixed() {
        return new UiContribution(
                id,
                surface,
                anchor,
                order,
                visible,
                model,
                slotModel,
                screen,
                input,
                phase,
                true,
                fullWindow,
                anchorSource);
    }

    /**
     * This contribution with its anchor read at placement: {@code source} is asked every time the host places it (a
     * setting the contribution follows, such as a corner), and the static {@link #anchor} stays the default a host that
     * does not ask uses. A Move HUD offset of the player still overrides it.
     */
    public UiContribution withAnchor(Supplier<UiAnchor> source) {
        return new UiContribution(
                id, surface, anchor, order, visible, model, slotModel, screen, input, phase, fixed, fullWindow, source);
    }

    /** The anchor to place by now: the {@link #withAnchor} source's, else {@link #anchor}. */
    public UiAnchor currentAnchor() {
        Supplier<UiAnchor> s = anchorSource;
        if (s == null) return anchor;
        try {
            UiAnchor a = s.get();
            return a == null ? anchor : a;
        } catch (RuntimeException e) {
            return anchor;
        }
    }
}
