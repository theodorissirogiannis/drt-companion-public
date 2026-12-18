package com.drtheory.companion.platform;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

/**
 * The movement keys while a screen is open. The game releases every key mapping when a screen opens and ignores the keyboard for them
 * while it is up; {@link #follow} sets the mappings of forward, back, left, right, jump, sprint and sneak from their physical keys
 * each tick, so the player walks as usual. Only forward, back, left, right and jump count as moving: sprint and sneak alone do not.
 * Attack and use are not mappings it sets.
 */
public final class MoveKeys {

    private static List<KeyMapping> mappings(Minecraft mc) {
        var o = mc.options;
        return List.of(o.keyUp, o.keyDown, o.keyLeft, o.keyRight, o.keyJump, o.keySprint, o.keyShift);
    }

    /**
     * Sets every movement mapping from its key (a keyboard key; a mouse binding is left alone); returns whether the player is moving:
     * forward, back, left, right or jump is held. Sneak and sprint are passed on but do not count.
     */
    public static boolean follow(Minecraft mc) {
        var o = mc.options;
        boolean moving = false;
        for (KeyMapping m : mappings(mc)) {
            boolean down = held(m);
            m.setDown(down);
            moving |= down && m != o.keyShift && m != o.keySprint;
        }
        return moving;
    }

    /** Whether forward, back, left, right or jump is held (a keyboard key), without setting any mapping. */
    public static boolean moving(Minecraft mc) {
        var o = mc.options;
        return held(o.keyUp) || held(o.keyDown) || held(o.keyLeft) || held(o.keyRight) || held(o.keyJump);
    }

    /** Lets go of every movement mapping (the screen is closing or the feature is off). */
    public static void release(Minecraft mc) {
        for (KeyMapping m : mappings(mc)) m.setDown(false);
    }

    private static boolean held(KeyMapping m) {
        if (m.isUnbound()) return false;
        InputConstants.Key key = InputConstants.getKey(m.saveString());
        return key.getType() == InputConstants.Type.KEYBOARD && InputConstants.isKeyDown(key.getValue());
    }

    private MoveKeys() {}
}
