package com.drtheory.companion.platform;

import com.drtheory.companion.core.id.Id;
import java.util.function.BooleanSupplier;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * What the base reads from the Quality of Life module: the fish glow (a mixin), the held item name above the hotbar
 * and the equip lines in the main chat. The module binds its readers when it registers; each answers false while the
 * module is absent from the jar, switched off or not running ({@link GameHooks#ownerRuns}).
 */
public final class QolPolicy {

    private static final BooleanSupplier OFF = () -> false;

    private static volatile Id owner;
    private static volatile BooleanSupplier fishGlow = OFF;
    private static volatile BooleanSupplier hideHeldName = OFF;
    private static volatile BooleanSupplier hideEquipLines = OFF;

    /** The pixels (offsets from the crosshair's centre pixel) and colour of the module's crosshair. */
    public record CrosshairShape(int[] dx, int[] dy, int argb) {}

    /** The module's crosshair now, or null for vanilla's. */
    @FunctionalInterface
    public interface CrosshairSource {
        CrosshairShape now();
    }

    /** The pixel size vanilla lays its crosshair sprite out on (its centre pixel is at 7). */
    private static final int SPRITE = 15;

    private static volatile CrosshairSource crosshair;

    private QolPolicy() {}

    /** Binds the crosshair source of the module bound with {@link #bind}. */
    public static void bindCrosshair(CrosshairSource source) {
        crosshair = source;
    }

    /** Called where vanilla draws its crosshair sprite: true when the module's crosshair was drawn instead. */
    public static boolean paintCrosshair(GuiGraphicsExtractor g) {
        CrosshairSource src = crosshair;
        Id id = owner;
        if (src == null || id == null || !GameHooks.ownerRuns(id)) return false;
        return GameHooks.call(
                "crosshair",
                () -> {
                    CrosshairShape shape = src.now();
                    if (shape == null) return false;
                    int cx = (g.guiWidth() - SPRITE) / 2 + SPRITE / 2;
                    int cy = (g.guiHeight() - SPRITE) / 2 + SPRITE / 2;
                    for (int i = 0; i < shape.dx().length; i++) {
                        int x = cx + shape.dx()[i];
                        int y = cy + shape.dy()[i];
                        g.fill(x, y, x + 1, y + 1, shape.argb());
                    }
                    return true;
                },
                () -> false);
    }

    /** Binds the three readers of the module {@code module}. */
    public static void bind(Id module, BooleanSupplier glow, BooleanSupplier heldName, BooleanSupplier equipLines) {
        owner = module;
        fishGlow = glow;
        hideHeldName = heldName;
        hideEquipLines = equipLines;
    }

    /** Forgets the readers: every policy is off again (a module that goes away, and the tests). */
    public static void unbind() {
        owner = null;
        crosshair = null;
        fishGlow = OFF;
        hideHeldName = OFF;
        hideEquipLines = OFF;
    }

    public static boolean fishGlow() {
        return on(fishGlow);
    }

    public static boolean hideHeldName() {
        return on(hideHeldName);
    }

    public static boolean hideEquipLines() {
        return on(hideEquipLines);
    }

    private static boolean on(BooleanSupplier reader) {
        Id id = owner;
        return id != null && GameHooks.ownerRuns(id) && reader.getAsBoolean();
    }
}
