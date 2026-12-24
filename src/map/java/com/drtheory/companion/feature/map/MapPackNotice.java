package com.drtheory.companion.feature.map;

import com.drtheory.companion.api.v0.Issue;
import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.core.id.Id;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;

/**
 * The map pack ({@code config/drt-map-pack.zip}) is not installed, or lacks one of the folders a complete pack has
 * ({@link PackCheck}): a warning issue in Settings, Diagnostics, announced once per launch as a toast (the map screen shows a
 * banner for as long as it lasts). It follows the pack: it closes when the pack is complete, and the map pack warning setting
 * switches it off.
 */
public final class MapPackNotice {

    static final Id ID = Id.of("map", "pack_missing");

    /** At registration: the issue follows the pack and the setting. */
    public static void register(ModuleContext ctx) {
        install(
                ctx.health(),
                ctx.module(),
                () -> MapSettings.MAP_PACK_WARNING.get() && inWorld(),
                MapModule::packNotice);
    }

    /** The pack is read once a world is joined (before that it is not loaded yet, which is not a missing pack). */
    private static boolean inWorld() {
        Minecraft mc = Minecraft.getInstance();
        return mc != null && mc.player != null;
    }

    /** The wiring, apart from the game: {@code enabled} is the setting, {@code notice} the pack's text (null when it is complete). */
    static void install(ModuleContext.Health health, Id owner, BooleanSupplier enabled, Supplier<String> notice) {
        health.condition(ID, () -> enabled.getAsBoolean() && notice.get() != null, () -> issue(owner, notice.get()));
    }

    static Issue issue(Id owner, String text) {
        return new Issue(
                ID,
                owner,
                Issue.Severity.WARN,
                "drtcompanion.health.map.pack.title",
                List.of(),
                "drtcompanion.health.map.pack.detail",
                List.of(text == null ? "" : text),
                List.of());
    }

    private MapPackNotice() {}
}
