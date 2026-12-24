package com.drtheory.companion.feature.maptools.view;

import com.mojang.blaze3d.platform.InputConstants;

/**
 * What a mouse press does in the map's paint mode (plan region-dev-view D11): the panel takes any button; left and middle pan the map as outside
 * paint mode; right paints, or erases while the panel's Erase toggle is on. Pure apart from the button constants.
 */
final class PaintClick {

    enum Action {
        PANEL,
        PAN,
        PAINT,
        ERASE,
        NONE
    }

    static Action route(boolean onPanel, int button, boolean erase) {
        if (onPanel) return Action.PANEL;
        if (button == InputConstants.MOUSE_BUTTON_LEFT || button == InputConstants.MOUSE_BUTTON_MIDDLE)
            return Action.PAN;
        if (button == InputConstants.MOUSE_BUTTON_RIGHT) return erase ? Action.ERASE : Action.PAINT;
        return Action.NONE;
    }

    private PaintClick() {}
}
