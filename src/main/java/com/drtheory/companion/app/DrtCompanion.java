package com.drtheory.companion.app;

import com.drtheory.companion.app.menu.MenuShell;
import com.drtheory.companion.core.config.CompanionConfig;
import com.drtheory.companion.core.config.ModInfo;
import com.drtheory.companion.core.config.Rebrand;
import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.core.io.Failures;
import com.drtheory.companion.platform.MixinSelfTest;
import com.drtheory.companion.platform.ModVersion;
import com.drtheory.companion.platform.text.LangBridge;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;

/**
 * DRT (Dungeon Realms Theory) Companion — Minecraft 26.3 / Fabric port of the 1.12.2 Forge mod.
 * Client-only: records drops (item custom data), kills, chat-derived events and automatic farming runs to local JSONL
 * files in .minecraft/drt-companion, with a HUD and a run history screen. Nothing is sent anywhere.
 */
public class DrtCompanion implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        Wiring.installPure();
        LangBridge.install();
        ResourceLoader.get(PackType.CLIENT_RESOURCES)
                .registerReloadListener(
                        Identifier.fromNamespaceAndPath("drtcompanion", "lang_texts"),
                        (ResourceManagerReloadListener) rm -> MenuShell.refreshTexts());
        // The data folder is known before the config is read: the game data lives in its state/ folder.
        CompanionConfig.load(
                Rebrand.configFile(FabricLoader.getInstance().getConfigDir().toFile()),
                Rebrand.dataDir(FabricLoader.getInstance().getGameDir().toFile()));
        Features.init();
        Hooks.register();
        HudTable.register();
        Failures.onDiskFull(SessionControl::pauseForDiskFull);
        ModInfo.LOGGER.info(
                "{} {} initialised. Capture is {}.",
                ModInfo.NAME,
                ModVersion.VERSION,
                Settings.CAPTURE_ON_START.get() ? "ON" : "OFF");
        if (Boolean.getBoolean("drt.selftest")) MixinSelfTest.run(ModInfo.LOGGER);
    }
}
