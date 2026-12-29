package com.drtheory.companion.feature.hud.guild.api;

import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.feature.hud.guild.Refinery;
import com.drtheory.companion.feature.hud.guild.RefineryHud;
import com.drtheory.companion.feature.hud.guild.RefinerySettings;
import com.drtheory.companion.platform.hudtext.parse.DrPanels;
import net.minecraft.client.Minecraft;
import org.jspecify.annotations.Nullable;

/** The guild tracker (refinery orbs and ores, bakery restock) as the rest of the HUD module sees it. */
public final class GuildTracker {

    private GuildTracker() {}

    /** Declares the tracker's settings and page. */
    public static void register(ModuleContext ctx) {
        RefinerySettings.register(ctx);
    }

    /** One tick of the tracker. */
    public static void tick(Minecraft mc) {
        Refinery.tick(mc);
    }

    /** A click on the refinery window. */
    public static void onClick() {
        Refinery.onClick();
    }

    /** A system chat line (the guild village refinery's). */
    public static void onChat(String clean) {
        Refinery.onChat(clean);
    }

    /** The refinery block for the objectives stack, or null when off or empty. */
    public static DrPanels.@Nullable Objective entry(boolean sample, long now) {
        return RefineryHud.entry(sample, now);
    }

    /** The bakery block, or null when off or without a timer. */
    public static DrPanels.@Nullable Objective bakeryEntry(boolean sample, long now) {
        return RefineryHud.bakeryEntry(sample, now);
    }
}
