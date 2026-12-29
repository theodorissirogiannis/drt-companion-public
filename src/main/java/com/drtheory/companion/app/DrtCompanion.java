package com.drtheory.companion.app;

import com.drtheory.companion.app.host.ModuleHost;
import com.drtheory.companion.app.menu.MenuShell;
import com.drtheory.companion.core.config.CompanionConfig;
import com.drtheory.companion.core.config.ModInfo;
import com.drtheory.companion.core.config.Rebrand;
import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.core.io.Failures;
import com.drtheory.companion.platform.GameHooks;
import com.drtheory.companion.platform.MixinSelfTest;
import com.drtheory.companion.platform.ModVersion;
import com.drtheory.companion.platform.text.LangBridge;
import java.io.File;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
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
        File configFile =
                Rebrand.configFile(FabricLoader.getInstance().getConfigDir().toFile());
        File dataDir = Rebrand.dataDir(FabricLoader.getInstance().getGameDir().toFile());
        // The one-time 3.2.0 upgrade (full backup first) runs before anything reads the config or the data.
        UpgradeWiring.run(dataDir, configFile);
        DiagWiring.install(dataDir);
        SafetyControl.early(DiagWiring.dir(dataDir));
        CompanionConfig.load(configFile, dataDir);
        ThemeWiring.install(FabricLoader.getInstance().getConfigDir());
        ModuleHost host = new ModuleHost(BuiltInModules::withFabric, DrtCompanion::inSession);
        GuardNotice.announce(host.health());
        Features.init(host);
        Hooks.register();
        GameHooks.screenPanels(ModuleHost.CORE, host.uiSurfaces()::screenSide);
        GameHooks.slotUi(host.uiSurfaces()::slot);
        GameHooks.dialogSkin(com.drtheory.companion.app.host.DialogSkin.hooks());
        com.drtheory.companion.platform.ContainerLook.skin(new com.drtheory.companion.app.host.ContainerSkinDraw());
        DiagCommand.register();
        HudTable.bindReplaced(host.contributions().ui()::isReplaced);
        HudTable.register(host.contributions().hud());
        GuardNotice.install(host);
        NewerConfigNotice.install(host.health());
        SafetyControl.install(host, DiagWiring.crashStreak());
        Failures.onDiskFull(SessionControl::pauseForDiskFull);
        ModInfo.LOGGER.info(
                "{} {} initialised. Saving runs to disk is {}.",
                ModInfo.NAME,
                ModVersion.VERSION,
                Settings.SAVE_TO_DISK.get() ? "ON" : "OFF");
        if (Boolean.getBoolean("drt.selftest")) MixinSelfTest.run(ModInfo.LOGGER);
    }

    /** A game session is under way while a world is joined. */
    private static boolean inSession() {
        return Minecraft.getInstance().level != null;
    }
}
