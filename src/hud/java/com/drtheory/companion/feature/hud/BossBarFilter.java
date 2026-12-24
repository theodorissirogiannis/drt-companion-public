package com.drtheory.companion.feature.hud;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiPredicate;
import net.minecraft.client.gui.components.LerpingBossEvent;

/**
 * Keeps vanilla from drawing the boss bars DRT draws restyled (BossBars / EnergyHud). Everything else is still drawn by
 * vanilla, which includes DR's own glyph HUD (objectives, party frames…): its resource pack's text shader positions by
 * the text colour, so skipping other bars doesn't move it.
 */
public final class BossBarFilter {

    private BossBarFilter() {}

    /** The bars vanilla should draw: {@code all} (the overlay's own values) unless DRT restyles some of them. */
    public static Collection<LerpingBossEvent> visible(
            Map<UUID, LerpingBossEvent> events, Collection<LerpingBossEvent> all) {
        return visible(events, all, BossBars.restyled(), BossBars::handles);
    }

    /** The filter itself: with {@code restyled} off nothing is hidden, otherwise the bars {@code handled} are. */
    static <E> Collection<E> visible(
            Map<UUID, E> events, Collection<E> all, boolean restyled, BiPredicate<UUID, E> handled) {
        if (!restyled) return all;
        List<E> out = new ArrayList<>(events.size());
        for (Map.Entry<UUID, E> e : events.entrySet())
            if (!handled.test(e.getKey(), e.getValue())) out.add(e.getValue());
        return out;
    }
}
