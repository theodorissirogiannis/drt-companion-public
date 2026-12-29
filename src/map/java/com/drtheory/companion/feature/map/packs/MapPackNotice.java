package com.drtheory.companion.feature.map.packs;

import com.drtheory.companion.api.v0.Issue;
import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.feature.map.MapSettings;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;

/**
 * Two notices about the map pack, each a warning issue in Settings, Diagnostics announced once per launch as a toast:
 * <ul>
 *   <li>the pack is not installed or lacks one of the folders a complete pack has ({@link PackCheck}); the map screen shows a
 *       banner for as long as it lasts. It follows the pack: it closes when the pack is complete, and the map pack warning
 *       setting switches it off;</li>
 *   <li>{@code config/drt-map-pack.zip} exists but is not read (the player jar reads a pack from the DRT Companion Map jar only):
 *       the file is left untouched and the notice says to install the Map jar. It does not show when the maptools dev jar reads
 *       the zip.</li>
 * </ul>
 */
public final class MapPackNotice {

    static final Id ID = Id.of("map", "pack_missing");

    static final Id ZIP_ID = Id.of("map", "pack_zip");

    /** At registration: the issues follow the pack and the setting. */
    public static void register(ModuleContext ctx) {
        install(ctx.health(), ctx.module(), () -> MapSettings.MAP_PACK_WARNING.get() && inWorld(), PackRuntime::notice);
        installZip(ctx.health(), ctx.module(), () -> PackRuntime.zipExists() && !PackRuntime.zipIsRead());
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

    /** The wiring of the old zip notice: {@code unread} is true while the zip is there and nothing reads it. */
    static void installZip(ModuleContext.Health health, Id owner, BooleanSupplier unread) {
        health.condition(ZIP_ID, unread, () -> zipIssue(owner));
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

    static Issue zipIssue(Id owner) {
        return new Issue(
                ZIP_ID,
                owner,
                Issue.Severity.WARN,
                "drtcompanion.health.map.packzip.title",
                List.of(),
                "drtcompanion.health.map.packzip.detail",
                List.of(),
                List.of());
    }

    private MapPackNotice() {}
}
