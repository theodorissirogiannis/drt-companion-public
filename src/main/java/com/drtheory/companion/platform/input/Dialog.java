package com.drtheory.companion.platform.input;

/**
 * A dialog the server showed or cleared (DR's smiths and the Enchanter are dialogs).
 *
 * @param shown the dialog, or null when the server cleared it
 */
public record Dialog(net.minecraft.server.dialog.Dialog shown) {

    public static Dialog shown(net.minecraft.server.dialog.Dialog dialog) {
        return new Dialog(dialog);
    }

    public static Dialog cleared() {
        return new Dialog(null);
    }

    public boolean isCleared() {
        return shown == null;
    }
}
