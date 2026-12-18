package com.drtheory.companion.platform.input;

import com.drtheory.companion.platform.BossEvents;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.network.chat.Component;

/**
 * The boss bars the client shows (DR's "Spawn Progress", boss health and its glyph HUD). Read per poll, not pushed by
 * a packet.
 *
 * @param bars the bars in the overlay's order
 */
public record BossBarState(List<Bar> bars) {

    /**
     * One bar.
     *
     * @param name the bar's text as the server sent it
     * @param progress 0 to 1, as the overlay currently draws it
     */
    public record Bar(Component name, float progress) {}

    public static BossBarState take(Minecraft mc) {
        List<Bar> bars = new ArrayList<>();
        for (LerpingBossEvent b : BossEvents.of(mc).values()) bars.add(new Bar(b.getName(), b.getProgress()));
        return new BossBarState(bars);
    }
}
