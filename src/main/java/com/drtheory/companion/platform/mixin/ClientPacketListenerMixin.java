package com.drtheory.companion.platform.mixin;

import com.drtheory.companion.core.io.Failures;
import com.drtheory.companion.platform.input.ActionBarLine;
import com.drtheory.companion.platform.input.EntityAnimated;
import com.drtheory.companion.platform.input.Inputs;
import com.drtheory.companion.platform.input.ItemPickup;
import com.drtheory.companion.platform.input.ParticleSeen;
import com.drtheory.companion.platform.input.ProjectileSeen;
import com.drtheory.companion.platform.input.SoundHeard;
import com.drtheory.companion.platform.input.TitleLine;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundAnimatePacket;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ClientboundSetActionBarTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSoundEntityPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.protocol.game.ClientboundTakeItemEntityPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Packet taps. Every handler first hops to the main thread via
 * PacketUtils.ensureRunningOnSameThread — injecting right AFTER that call runs once, on the main thread:
 *  - take-item: read the ground ItemEntity before vanilla removes it (pickup source + ground NBT)
 *  - action bar: parsed + ability / combat timers (see drt$actionBar)
 *  - title / subtitle: zone banners, area names ("Cyrene"), "Dungeon Complete!"
 *  - particles: dispenser chest type (happy_villager / end_rod / dragon_breath); witch bursts of 100 mark a hot-zone elite promotion (HotPromotions)
 *  - sounds: debug rows only (id, position, volume, pitch), next to the particles, to learn effects such as a hot-zone elite promotion
 *  - projectiles added and removed, and entity animations (other players' swings, crit sparks): debug rows, to learn which
 *    entity a bolt landed on (combat rework C0)
 */
@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin {

    private static final String ENSURE = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread("
            + "Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/network/PacketProcessor;)V";

    @Inject(method = "handleTakeItemEntity", at = @At(value = "INVOKE", target = ENSURE, shift = At.Shift.AFTER))
    private void drt$takeItem(ClientboundTakeItemEntityPacket p, CallbackInfo ci) {
        try {
            Inputs.dispatch(new ItemPickup(p.getItemId(), p.getPlayerId(), p.getAmount()));
        } catch (Throwable t) {
            Failures.boundary("ClientPacketListenerMixin.drt$takeItem", t);
        }
    }

    /**
     * The action bar has its own packet that goes straight to Hud.setOverlayMessage (not through the chat events):
     * parsed as GAME_INFO (gem / tax / XP lines, debug log), and "Dash [6s]" / "PvM Combat: [1s]" become bars —
     * the text is dropped when it holds nothing else.
     */
    @Inject(
            method = "setActionBarText",
            at = @At(value = "INVOKE", target = ENSURE, shift = At.Shift.AFTER),
            cancellable = true)
    private void drt$actionBar(ClientboundSetActionBarTextPacket p, CallbackInfo ci) {
        try {
            if (Inputs.dispatch(new ActionBarLine(p.text()))) ci.cancel(); // DRT replaced or dropped the text
        } catch (Throwable t) {
            Failures.boundary("ClientPacketListenerMixin.drt$actionBar", t);
        }
    }

    @Inject(method = "setTitleText", at = @At(value = "INVOKE", target = ENSURE, shift = At.Shift.AFTER))
    private void drt$title(ClientboundSetTitleTextPacket p, CallbackInfo ci) {
        Inputs.dispatch(new TitleLine(TitleLine.Kind.TITLE, p.text()));
    }

    @Inject(method = "setSubtitleText", at = @At(value = "INVOKE", target = ENSURE, shift = At.Shift.AFTER))
    private void drt$subtitle(ClientboundSetSubtitleTextPacket p, CallbackInfo ci) {
        Inputs.dispatch(new TitleLine(TitleLine.Kind.SUBTITLE, p.text()));
    }

    @Inject(method = "handleParticleEvent", at = @At(value = "INVOKE", target = ENSURE, shift = At.Shift.AFTER))
    private void drt$particles(ClientboundLevelParticlesPacket p, CallbackInfo ci) {
        try {
            ParticleSeen seen = ParticleSeen.of(p);
            if (seen != null) Inputs.dispatch(seen);
        } catch (Throwable t) {
            Failures.boundary("ClientPacketListenerMixin.drt$particles", t);
        }
    }

    @Inject(method = "handleSoundEvent", at = @At(value = "INVOKE", target = ENSURE, shift = At.Shift.AFTER))
    private void drt$sound(ClientboundSoundPacket p, CallbackInfo ci) {
        try {
            Inputs.dispatch(new SoundHeard(
                    p.getSound().value().location().toString(),
                    p.getX(),
                    p.getY(),
                    p.getZ(),
                    p.getVolume(),
                    p.getPitch(),
                    -1));
        } catch (Throwable t) {
            Failures.boundary("ClientPacketListenerMixin.drt$sound", t);
        }
    }

    @Inject(method = "handleSoundEntityEvent", at = @At(value = "INVOKE", target = ENSURE, shift = At.Shift.AFTER))
    private void drt$entitySound(ClientboundSoundEntityPacket p, CallbackInfo ci) {
        try {
            Minecraft mc = Minecraft.getInstance();
            Entity e = mc.level == null ? null : mc.level.getEntity(p.getId());
            if (e == null) return;
            Inputs.dispatch(new SoundHeard(
                    p.getSound().value().location().toString(),
                    e.getX(),
                    e.getY(),
                    e.getZ(),
                    p.getVolume(),
                    p.getPitch(),
                    p.getId()));
        } catch (Throwable t) {
            Failures.boundary("ClientPacketListenerMixin.drt$entitySound", t);
        }
    }

    /** A projectile was added (at the end, so the entity is in the world): its owner is the spawn packet's data. */
    @Inject(method = "handleAddEntity", at = @At("TAIL"))
    private void drt$addEntity(ClientboundAddEntityPacket p, CallbackInfo ci) {
        try {
            Minecraft mc = Minecraft.getInstance();
            Entity e = mc.level == null ? null : mc.level.getEntity(p.getId());
            if (e instanceof Projectile)
                Inputs.dispatch(new ProjectileSeen(e, p.getData() > 0 ? p.getData() : -1, false));
        } catch (Throwable t) {
            Failures.boundary("ClientPacketListenerMixin.drt$addEntity", t);
        }
    }

    /** Projectiles about to be removed (still in the world here, so where they ended can be read). */
    @Inject(method = "handleRemoveEntities", at = @At(value = "INVOKE", target = ENSURE, shift = At.Shift.AFTER))
    private void drt$removeEntities(ClientboundRemoveEntitiesPacket p, CallbackInfo ci) {
        try {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null) return;
            for (int id : p.entityIds()) {
                if (mc.level.getEntity(id) instanceof Projectile pr) {
                    Entity owner = pr.getOwner();
                    Inputs.dispatch(new ProjectileSeen(pr, owner == null ? -1 : owner.getId(), true));
                }
            }
        } catch (Throwable t) {
            Failures.boundary("ClientPacketListenerMixin.drt$removeEntities", t);
        }
    }

    @Inject(method = "handleAnimate", at = @At(value = "INVOKE", target = ENSURE, shift = At.Shift.AFTER))
    private void drt$animate(ClientboundAnimatePacket p, CallbackInfo ci) {
        try {
            Inputs.dispatch(new EntityAnimated(p.getId(), p.getAction()));
        } catch (Throwable t) {
            Failures.boundary("ClientPacketListenerMixin.drt$animate", t);
        }
    }
}
