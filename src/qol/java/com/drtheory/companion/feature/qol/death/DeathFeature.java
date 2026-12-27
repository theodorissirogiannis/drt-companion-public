package com.drtheory.companion.feature.qol.death;

import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.api.v0.TickGate;
import com.drtheory.companion.api.v0.fact.ItemAcquired;
import com.drtheory.companion.api.v0.fact.ItemEnchanted;
import com.drtheory.companion.api.v0.fact.PlayerDied;
import com.drtheory.companion.api.v0.fact.PlayerKilledPlayer;
import com.drtheory.companion.api.v0.fact.PlayerSlain;
import com.drtheory.companion.api.v0.fact.PvpKill;
import com.drtheory.companion.platform.map.PlaceNames;
import net.minecraft.client.Minecraft;

/**
 * The death messages, a part of the QoL module: the death watch's tick and reset, the message on the HUD's foreground
 * layer, its five fact subscribers (the player died or was slain, a PvP kill, an enchanted item, gathered gear) and the system-line
 * listener that ends the enchant streak on a failed scroll, counts the player's elimination in a dungeon or rift passage as a death and announces level-ups. Its subscribers run after the host's own (the map's death
 * waypoint comes first). The setting {@code death.deathMessages} switches it.
 */
public final class DeathFeature {

    /** The official tick position (after {@code durability-pop}); {@code FeaturesTest} pins the sequence. */
    static final int TICK_ORDER = 280;

    /** The first element of the foreground layer. */
    static final int HUD_ORDER = 200; // after the map's elements in the foreground phase

    /** Registers the settings, the tick, the subscribers and the announcement with the host. */
    public static void register(ModuleContext ctx) {
        DeathSettings.register(ctx);
        DeathWatch.bind(ctx.services().ref(PlaceNames.class));
        ctx.lifecycle().onReset("death-watch", DeathWatch::reset);
        ctx.ticks().every("death-messages", TICK_ORDER, TickGate.NONE, () -> DeathWatch.tick(Minecraft.getInstance()));
        // Delivered after the table's own subscribers of the fact: the map's "death-waypoint" runs before
        // "death-snapshot".
        ctx.facts().subscribe(PlayerDied.class, "death-snapshot", f -> DeathWatch.died());
        ctx.facts().subscribe(PlayerSlain.class, "death-slain", DeathWatch::slain);
        ctx.facts().subscribe(PvpKill.class, "death-kill", f -> DeathWatch.killed(f.victim(), f.runKills()));
        ctx.facts().subscribe(PlayerKilledPlayer.class, "death-rampage", f -> DeathWatch.playerKilled(f.killer()));
        ctx.facts().subscribe(ItemEnchanted.class, "death-enchant", f -> DeathWatch.itemChanged(f.before(), f.after()));
        ctx.facts().subscribe(ItemAcquired.class, "death-drop", f -> DeathWatch.dropped(f.rarity()));
        // A failed enchant scroll ends the line-80 streak; independent of the other modules' line listeners.
        ctx.chat().onSystemLine("death-chat", DeathWatch::onChat);
        // Ungated: its own setting switches it (Quality of Life); under the chat, over everything.
        ctx.ui().contribute(DeathAnnouncement.contribution());
    }

    private DeathFeature() {}
}
