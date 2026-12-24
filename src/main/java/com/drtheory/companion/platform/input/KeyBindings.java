package com.drtheory.companion.platform.input;

import com.drtheory.companion.core.config.CompanionConfig;
import com.drtheory.companion.core.config.ModInfo;
import com.drtheory.companion.core.config.Rebrand;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

/**
 * Keybinds (Options → Controls → Key Binds → "DRT Companion", all rebindable):
 *   Numpad 9 -> dump the full item data of the inventory (inside a chest / bank screen: the container too)
 *   Numpad 8 -> run history & HUD settings
 *   Numpad 7 -> start a farming run (ends the current one); Shift / Ctrl + Numpad 7 -> end the current run
 *   Numpad 6 -> toggle runs (the stats panel)
 *   M -> open the map (DRT window, Map tab; M again or Esc closes; free in vanilla 26.3)
 *   = / - -> minimap zoom in / out (1/2, 1, 2, 4 px per block; remembered); unbound -> toggle the minimap
 * Capture on/off lives in Run history → HUD settings (no key).
 */
public final class KeyBindings {

    public static final KeyMapping.Category CATEGORY =
            KeyMapping.Category.register(Identifier.fromNamespaceAndPath(ModInfo.MODID, "main"));

    private static KeyMapping dump, toggleHud, run, runHistory, openMap, minimapZoomIn, minimapZoomOut, toggleMinimap;

    /** The "dump" binding (null before {@link #adopt}). */
    public static KeyMapping dump() {
        return dump;
    }

    /** The "toggleHud" binding (null before {@link #adopt}). */
    public static KeyMapping toggleHud() {
        return toggleHud;
    }

    /** The "run" binding (null before {@link #adopt}). */
    public static KeyMapping run() {
        return run;
    }

    /** The "runHistory" binding (null before {@link #adopt}). */
    public static KeyMapping runHistory() {
        return runHistory;
    }

    /** The "openMap" binding (null before {@link #adopt}). */
    public static KeyMapping openMap() {
        return openMap;
    }

    /** The "minimapZoomIn" binding (null before {@link #adopt}). */
    public static KeyMapping minimapZoomIn() {
        return minimapZoomIn;
    }

    /** The "minimapZoomOut" binding (null before {@link #adopt}). */
    public static KeyMapping minimapZoomOut() {
        return minimapZoomOut;
    }

    /** The "toggleMinimap" binding (null before {@link #adopt}). */
    public static KeyMapping toggleMinimap() {
        return toggleMinimap;
    }

    /** Reads the bindings saved under the old mod id; the host registers the mappings themselves ({@link #adopt}). */
    public static void init() {
        legacyKeys = Rebrand.legacyKeys(FabricLoader.getInstance().getGameDir().resolve("options.txt"));
    }

    /** Keeps a mapping the host has registered, under its name. */
    public static void adopt(KeyMapping m) {
        switch (m.getName()) {
            case "key.drtcompanion.dump" -> dump = m;
            case "key.drtcompanion.toggleHud" -> toggleHud = m;
            case "key.drtcompanion.run" -> run = m;
            case "key.drtcompanion.runHistory" -> runHistory = m;
            case "key.drtcompanion.openMap" -> openMap = m;
            case "key.drtcompanion.minimapZoomIn" -> minimapZoomIn = m;
            case "key.drtcompanion.minimapZoomOut" -> minimapZoomOut = m;
            case "key.drtcompanion.toggleMinimap" -> toggleMinimap = m;
            default -> throw new IllegalArgumentException("unknown key mapping " + m.getName());
        }
    }

    /**
     * options.txt stores every binding, so new defaults never reach an existing install. Once (config
     * ui.keysNumpad): a binding still on its old default (K / O / P / U) moves to the new numpad default; keys the
     * player rebound are left alone.
     */
    private static boolean migrated = false;
    /** Bindings saved under the old mod id (key.drtelemetry.*), read at startup before options.txt is rewritten. */
    private static Map<String, String> legacyKeys = Map.of();

    private static void migrateDefaults(Minecraft mc) {
        migrated = true;
        migrateLegacyIds(mc);
        if (CompanionConfig.getBool("ui", "keysNumpad", false)) return;
        boolean changed = false;
        KeyMapping[] maps = {dump, toggleHud, run, runHistory};
        int[] old = {InputConstants.KEY_K, InputConstants.KEY_O, InputConstants.KEY_P, InputConstants.KEY_U};
        for (int i = 0; i < maps.length; i++) {
            if (maps[i].saveString()
                    .equals(InputConstants.Type.KEYBOARD.getOrCreate(old[i]).getName())) {
                maps[i].setKey(maps[i].getDefaultKey());
                changed = true;
            }
        }
        if (changed) {
            KeyMapping.resetMapping();
            mc.options.save();
        }
        CompanionConfig.setBool("ui", "keysNumpad", true);
    }

    /** Once (ui.keysCompanion): the mod id went drtelemetry → drtcompanion; keys the player bound under the old ids carry over. */
    private static void migrateLegacyIds(Minecraft mc) {
        if (CompanionConfig.getBool("ui", "keysCompanion", false)) return;
        boolean changed = false;
        for (KeyMapping m : new KeyMapping[] {
            dump, toggleHud, run, runHistory, openMap, minimapZoomIn, minimapZoomOut, toggleMinimap
        }) {
            String saved = legacyKeys.get(m.getName());
            if (saved == null) continue;
            try {
                m.setKey(InputConstants.getKey(saved));
                changed = true;
            } catch (RuntimeException ignored) {
                // a saved key name this version does not know: the default key stays
            }
        }
        if (changed) {
            KeyMapping.resetMapping();
            mc.options.save();
        }
        CompanionConfig.setBool("ui", "keysCompanion", true);
    }

    /** The one-off migrations of saved bindings, once options are available (called every tick until done). */
    public static void migrateOnce(Minecraft mc) {
        if (!migrated && mc.options != null) migrateDefaults(mc);
    }

    private KeyBindings() {}
}
