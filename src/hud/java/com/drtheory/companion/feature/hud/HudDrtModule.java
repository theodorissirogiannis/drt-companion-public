package com.drtheory.companion.feature.hud;

import com.drtheory.companion.api.v0.DrtModule;
import com.drtheory.companion.api.v0.InputFailure;
import com.drtheory.companion.api.v0.InputPhase;
import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.api.v0.ModuleDescriptor;
import com.drtheory.companion.api.v0.ServiceRef;
import com.drtheory.companion.api.v0.TickGate;
import com.drtheory.companion.api.v0.fact.AbilityUsed;
import com.drtheory.companion.api.v0.fact.BuffStarted;
import com.drtheory.companion.api.v0.fact.CombatLine;
import com.drtheory.companion.api.v0.fact.ConquestBarSeen;
import com.drtheory.companion.api.v0.fact.DurabilityLow;
import com.drtheory.companion.api.v0.fact.HearthCast;
import com.drtheory.companion.api.v0.fact.MobKilled;
import com.drtheory.companion.api.v0.fact.ProcFired;
import com.drtheory.companion.api.v0.ui.VanillaPart;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.feature.hud.channel.ChatChannels;
import com.drtheory.companion.feature.hud.event.EventSettings;
import com.drtheory.companion.feature.hud.event.EventWatch;
import com.drtheory.companion.feature.hud.guild.api.GuildTracker;
import com.drtheory.companion.feature.hud.nameplates.api.Nameplates;
import com.drtheory.companion.feature.hud.objectives.api.Quests;
import com.drtheory.companion.feature.hud.status.api.StatusHud;
import com.drtheory.companion.platform.GameHooks;
import com.drtheory.companion.platform.HudSeams;
import com.drtheory.companion.platform.hudtext.ObjectivesEntry;
import com.drtheory.companion.platform.hudtext.PlayerArea;
import com.drtheory.companion.platform.hudtext.RunHud;
import com.drtheory.companion.platform.input.ActionBarLine;
import com.drtheory.companion.platform.input.ChatLine;
import com.drtheory.companion.platform.input.ContainerClick;
import com.drtheory.companion.platform.input.LineKind;
import com.drtheory.companion.platform.input.TabHeader;
import com.drtheory.companion.platform.map.PlaceNames;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;

/**
 * The HUD module: the 18 elements the HUD module switch gates, the ticks and resets of the state they draw, and the
 * rows owned by {@code hud}. The panels' dungeon notes come from the run side through the {@code RunHud} service; the panels read the map.
 * The core reaches the module through {@link HudBridge} and the game hooks it installs. What stays with the core, because other parts read it or it draws with the module
 * off: the boss-bar tick and reset (they publish the location and the party panel), the effect log, the chat feed and
 * {@code hud/chat} (the vanilla chat), the vanilla replacements ({@code HudTable}).
 */
public final class HudDrtModule implements DrtModule {

    /** The module id, {@code drtcompanion:hud}; its switch is {@code Settings.MODULE_HUD}. */
    public static final Id ID = Id.of("hud");

    /** The official tick positions; {@code FeaturesTest} pins the sequence. */
    static final int HUD_LIVE_ORDER = 220;

    static final int BOSS_BARS_ORDER = 11;

    /** The event watch's tick sits between {@code hud-live} and {@code welcome}. */
    static final int EVENT_WATCH_ORDER = 225;

    static final int HEARTHSTONE_ORDER = 240;
    /** The refinery reader's tick, after {@code hearthstone}. */
    static final int REFINERY_ORDER = 250;

    static final int MINI_QUESTS_ORDER = 260;
    static final int DURABILITY_ORDER = 270;

    /** The switch of the Chats sections, {@code drtcompanion:hud/chat_feed}. */
    public static final Id CHATS = Id.of("hud", "chat_feed");

    /** Its place in the Modules menu: after the HUD and its children. */
    static final int CHATS_ORDER = 20;

    @Override
    public ModuleDescriptor descriptor() {
        return new ModuleDescriptor(
                        ID,
                        "module.hud",
                        ModuleDescriptor.Stage.STABLE,
                        "0",
                        List.of(),
                        List.of(Id.of("map"), Id.of("capture")),
                        true,
                        ModuleDescriptor.Activation.SESSION)
                .withOrder(10);
    }

    @Override
    public void register(ModuleContext ctx) {
        ServiceRef<RunHud> runHud = ctx.services().ref(RunHud.class);
        PanelsHud.bind(
                ctx.services().ref(ObjectivesEntry.class),
                runHud,
                ctx.services().ref(PlaceNames.class));
        HudView.bind(ctx.ui().layout());
        bindCore(ctx);
        HudSettings.register(ctx);
        // The Chats sections switch is a contribution of this module, not a module: the Modules menu lists it, and the
        // channel module is its child.
        ctx.settings().switchable(CHATS, "chats", CHATS_ORDER, true);
        GuildTracker.register(ctx);
        EventSettings.register(ctx);
        ModuleContext.Lifecycle l = ctx.lifecycle();
        l.onReset("mob-health-hud", MobHealthHud::reset);
        l.onReset("hud-live", HudLive::reset);
        l.onReset("party-place", Nameplates::resetPlaces);
        l.onReset("proc-title", ProcTitle::reset);
        l.onReset("gear-hud", GearHud::reset);
        l.onReset("mini-quests", Quests::reset);
        l.onReset("potion-hud", PotionHud::reset);
        l.onReset("hearthstone", Hearthstone::reset);
        l.onReset("ability-timers", StatusHud::resetAbilityTimers);
        l.onReset("energy-hud", EnergyHud::reset);
        l.onReset("crossbow-hud", CrossbowHud::reset);
        l.onReset("passives", StatusHud::resetPassives);
        ctx.facts().subscribe(MobKilled.class, "passives-kill", f -> {
            if (f.mine()) StatusHud.killPassives();
        });
        ctx.facts().subscribe(CombatLine.class, "passives-combat", f -> StatusHud.combatLine(f.clean()));

        ModuleContext.Ticks t = ctx.ticks();
        t.every("hud-live", HUD_LIVE_ORDER, TickGate.NONE, () -> HudLive.tick(Minecraft.getInstance()));
        t.every("hearthstone", HEARTHSTONE_ORDER, TickGate.NONE, Hearthstone::tick);
        t.every("mini-quests", MINI_QUESTS_ORDER, TickGate.NONE, () -> Quests.tick(Minecraft.getInstance()));
        t.every("durability-pop", DURABILITY_ORDER, TickGate.NONE, () -> DurabilityPop.tick(Minecraft.getInstance()));

        // Elements on the UI contract (C3b): the host lays them out and stores their offsets under the element's old
        // key.
        ctx.ui().contribute(ActionBar.contribution());
        ctx.ui().contribute(ManaTint.vanillaHotbar());
        ctx.ui().contribute(ManaTint.inventory());
        ctx.ui().contribute(StatusHud.weapon());
        ctx.ui().contribute(MountHud.contribution());
        // The hotbar and energy elements, each anchored to a vanilla part or to the one before it (C3c).
        ctx.ui().contribute(GearHud.armorContribution());
        ctx.ui().contribute(GearHud.pouchContribution());
        ctx.ui().contribute(TrinketHud.contribution());
        SlotPairs.contributions().forEach(ctx.ui()::contribute);
        ctx.ui().contribute(PotionHud.contribution());
        ctx.ui().contribute(CrossbowHud.contribution());
        ctx.ui().contribute(StatusHud.abilityBars());
        ctx.ui().contribute(StatusHud.readyIcons());
        ctx.ui().contribute(DurabilityPop.contribution());
        EnergyHud.contributions().forEach(ctx.ui()::contribute);
        // The world layer and the panels likewise.
        PanelContributions.all().forEach(ctx.ui()::contribute);
        // The parts folded in from the former Channels, Refinery and Events modules (R5), in that order.
        ctx.chat().onSystemLine("channel", ChatChannels::onChat);
        ctx.chat().inputTag(ChatChannels::inputTag);
        registerRefinery(ctx);
        registerEvents(ctx);
    }

    /** The Village Refinery reader: its tick, the click on its screen, the guild chat lines and the end of the objectives stack. */
    private static void registerRefinery(ModuleContext ctx) {
        ctx.ticks().every("refinery", REFINERY_ORDER, TickGate.NONE, () -> GuildTracker.tick(Minecraft.getInstance()));
        // The same click on the Village Refinery's screen: the ore count may change by hand, not by smelting.
        ctx.inputs().row(ContainerClick.class, InputPhase.MONITOR, "refinery", "refinery", InputFailure.PASS, c -> {
            GuildTracker.onClick();
            return false;
        });
        ctx.chat().onSystemLine("refinery", GuildTracker::onChat); // the guild village refinery
        ctx.services().provide(ObjectivesEntry.class, GuildTracker::entry);
    }

    /** The hot zone and conquest watch: its tick, reset, tab-header row, chat row and the {@code ConquestBarSeen} subscriber. */
    private static void registerEvents(ModuleContext ctx) {
        ctx.lifecycle().onReset("event-watch", EventWatch::reset);
        ctx.ticks()
                .every("event-watch", EVENT_WATCH_ORDER, TickGate.NONE, () -> EventWatch.tick(Minecraft.getInstance()));
        // The hot zone and conquest watch keeps the newest tab header and reads it once a second.
        ctx.inputs().row(TabHeader.class, InputPhase.MONITOR, "event-watch", "event-watch", InputFailure.PASS, t -> {
            EventWatch.onTabHeader(t);
            return false;
        });
        // Conquest lines: tracked whether or not runs are saved to disk.
        ctx.inputs().row(ChatLine.class, InputPhase.MODIFY, "event-conquest", "chat:event", InputFailure.PASS, line -> {
            if (!line.actionBar()) EventWatch.onChat(line.clean(), new ArrayList<>(line.hovers()));
            return false;
        });
        ctx.facts().subscribe(ConquestBarSeen.class, "event-conquest-bar", f -> EventWatch.onBossBar(f.raw()));
        ServiceRef<PlayerArea> area = ctx.services().ref(PlayerArea.class);
        EventWatch.playerArea(() -> {
            PlayerArea a = area.find();
            return a == null ? "" : a.current();
        });
    }

    /**
     * What the core reaches the module through: the vanilla-HUD rules and the action-bar text ({@link HudBridge}), the
     * game hooks (slot overlay, off-hand crossbow, boss-bar filter, nameplate layout), the live chat tallies and the
     * fact subscribers of the module's rows.
     */
    private static void bindCore(ModuleContext ctx) {
        HudSeams.bind(new HudSeams.Bottom() {
            @Override
            public int vanillaLift(int guiHeight) {
                return ActionBar.vanillaLift(guiHeight);
            }

            @Override
            public int[] hotbar(int guiWidth, int guiHeight) {
                return ActionBar.hotbar(guiWidth, guiHeight);
            }

            @Override
            public boolean riding(Minecraft mc) {
                return MountHud.riding(mc);
            }
        });
        HudSeams.bindActionBar(StatusHud::onActionBar);
        HudSeams.bindHiddenKinds(kinds -> HudSettings.ABILITY_BARS.get()
                && (kinds & (LineKind.FISH_BUFF.bit() | LineKind.TELEPORT_COUNTDOWN.bit())) != 0);
        // What the module replaces of vanilla: the same switches the old core flags answered, and only while the module
        // runs.
        ModuleContext.Ui ui = ctx.ui();
        ui.replaces(VanillaPart.HOTBAR, HudSettings.RESTYLE_HOTBAR::get);
        ui.replaces(VanillaPart.MOUNT_HEALTH, HudSettings.MOUNT_HUD::get);
        for (Id part : List.of(
                VanillaPart.HEALTH_BAR,
                VanillaPart.FOOD_BAR,
                VanillaPart.EXPERIENCE_LEVEL,
                VanillaPart.ARMOR_BAR,
                VanillaPart.INFO_BAR)) ui.replaces(part, HudSettings.HIDE_VANILLA_STATUS::get);
        ctx.lifecycle().onReset("boss-bars", BossBars::reset);
        ctx.lifecycle().onReset("effect-log", EffectLog::reset);
        // The core reads the bars (order 10); the slot timers and the effect log follow right after.
        ctx.ticks().every("bossbars-hud", BOSS_BARS_ORDER, TickGate.NONE, BossBars::tick);
        GameHooks.offhand(
                off -> OffhandRule.hide(HudSettings.HIDE_OFFHAND_CROSSBOW.get(), CrossbowHud.isCrossbowItem(off)));
        GameHooks.barFilter(BossBarFilter::visible);
        // The container look is the HUD module's: with the module off (or failed) every container is vanilla.
        com.drtheory.companion.platform.ContainerLook.enabled(
                () -> HudSettings.RESTYLE_CONTAINERS.get() && GameHooks.ownerRuns(ID));
        GameHooks.nameplate(Nameplates::laidOut);
        ctx.inputs()
                .row(
                        ActionBarLine.class,
                        InputPhase.DEFAULT,
                        "ability-timers",
                        "ability-timers",
                        InputFailure.PASS,
                        StatusHud::onActionBar);
        ctx.inputs().row(ChatLine.class, InputPhase.MODIFY, "hud-live", "hud-live", InputFailure.PASS, line -> {
            if (!line.actionBar()) HudLive.onChat(line.clean());
            return false;
        });
        ModuleContext.Facts f = ctx.facts();
        f.subscribe(AbilityUsed.class, "ability-timers", a -> StatusHud.onChat(a.clean(), a.player()));
        f.subscribe(DurabilityLow.class, "durability-pop", d -> DurabilityPop.warn(d.item(), d.pct()));
        f.subscribe(BuffStarted.class, "buff-bar", b -> StatusHud.startBuff(b.kind(), b.name(), b.seconds()));
        f.subscribe(HearthCast.class, "hearthstone", HudDrtModule::hearth);
        f.subscribe(ProcFired.class, "proc-title", HudDrtModule::procTitle);
    }

    private static void hearth(HearthCast f) {
        switch (f.phase()) {
            case START -> Hearthstone.castStart(f.what());
            case TICK -> Hearthstone.castTick(f.seconds());
            case CANCEL -> Hearthstone.castCancel();
        }
    }

    /** An Item Find proc: its title is due on the proc line and takes the drop's colour when the announcement arrives. */
    private static void procTitle(ProcFired f) {
        if (f.step() == ProcFired.Step.EXPECT) ProcTitle.expect(f.t());
        else ProcTitle.drop(f.t(), f.colour());
    }
}
