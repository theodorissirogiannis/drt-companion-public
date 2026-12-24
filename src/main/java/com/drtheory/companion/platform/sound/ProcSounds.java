package com.drtheory.companion.platform.sound;

import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.core.domain.ProcKind;
import com.drtheory.companion.core.io.LogTag;
import com.drtheory.companion.core.sound.CustomSounds;
import java.io.IOException;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import javax.sound.sampled.UnsupportedAudioFileException;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Plays the mod's own sound events ({@code drtcompanion:proc.item_find} ...). They are defined in
 * {@code assets/drtcompanion/sounds.json} with the bundled files {@code sounds/effects/*.ogg}, so a resource pack that supplies its own
 * {@code sounds.json} entry for the event replaces them. Played as a UI sound (master volume, no position). A player's own file
 * ({@link CustomSoundPlayer}) replaces the bundled sound when the kind's setting names one.
 */
public final class ProcSounds {

    private static final Logger LOGGER = LoggerFactory.getLogger("DRT Companion sound");
    private static final Map<ProcKind, SoundEvent> EVENTS = new EnumMap<>(ProcKind.class);

    private ProcSounds() {}

    /** The sound event of a kind with a sound; null for a kind without one. */
    public static SoundEvent event(ProcKind kind) {
        if (!kind.hasSound()) return null;
        return EVENTS.computeIfAbsent(
                kind,
                k -> SoundEvent.createVariableRangeEvent(
                        Identifier.fromNamespaceAndPath(ProcKind.NAMESPACE, k.eventPath())));
    }

    /**
     * Plays the sound of a kind now: the player's own file when the kind's setting names one ({@code config/drtcompanion/sounds/}), at the
     * game's master volume times its Players volume; the bundled sound otherwise, and when the file is missing or broken (logged once).
     * Nothing without a client (tests, the replay harness) or for a kind without a sound.
     */
    public static void play(ProcKind kind) {
        SoundEvent e = event(kind);
        Minecraft mc = Minecraft.getInstance();
        if (e == null || mc == null) return;
        mc.execute(() -> {
            if (!playCustom(mc, kind)) mc.getSoundManager().play(SimpleSoundInstance.forUI(e, 1.0F, 1.0F));
        });
    }

    /** The folder the player's sounds are in. */
    public static Path folder() {
        return FabricLoader.getInstance().getConfigDir().resolve(CustomSounds.FOLDER);
    }

    private static boolean playCustom(Minecraft mc, ProcKind kind) {
        String name = Settings.procSoundFile(kind).get();
        Path file = CustomSounds.resolve(folder(), name);
        if (file == null) {
            if (name != null && !name.isEmpty())
                failed(name, "is not a .ogg or .wav file in " + CustomSounds.FOLDER, null);
            return false;
        }
        try {
            CustomSoundPlayer.Pcm pcm = CustomSoundPlayer.load(file);
            CustomSoundPlayer.play(pcm, mc.options.getFinalSoundSourceVolume(SoundSource.PLAYERS));
            scheduleCleanup(mc);
            return true;
        } catch (IOException | UnsupportedAudioFileException | RuntimeException | LinkageError ex) {
            failed(name, "could not be played", ex);
            return false;
        }
    }

    private static void failed(String name, String why, Throwable ex) {
        if (!CustomSounds.firstFailure(name)) return;
        LOGGER.warn(LogTag.SOUND + "Custom sound '{}' {}; the bundled sound plays instead", name, why, ex);
    }

    /** One timer thread: when the oldest sound ends, the client thread deletes its OpenAL source. */
    private static final ScheduledExecutorService TIMER = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "DRT sound cleanup");
        t.setDaemon(true);
        return t;
    });

    private static final Map<String, CustomSoundPlayer.Pcm> BUNDLED = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * Plays an Ogg Vorbis file a module ships in the jar ({@code resource}, e.g. {@code assets/drtcompanion/sounds/x.ogg}) at
     * the game's master volume. Returns false (logged once) when it is missing or cannot be decoded, so the caller can fall
     * back to a game sound. Call on the client thread.
     */
    public static boolean playBundled(String resource) {
        return playBundledMillis(resource) >= 0;
    }

    /**
     * Like {@link #playBundled}; returns how long the clip is heard (ms, its trailing silence left out), or -1 when it
     * could not be played.
     */
    public static long playBundledMillis(String resource) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) return -1;
        try {
            CustomSoundPlayer.Pcm pcm = BUNDLED.get(resource);
            if (pcm == null) {
                try (java.io.InputStream in = ProcSounds.class.getClassLoader().getResourceAsStream(resource)) {
                    if (in == null) {
                        failed(resource, "is not in the jar", null);
                        return -1;
                    }
                    pcm = CustomSoundPlayer.decodeOgg(in);
                }
                BUNDLED.put(resource, pcm);
            }
            CustomSoundPlayer.play(pcm, mc.options.getFinalSoundSourceVolume(SoundSource.MASTER));
            scheduleCleanup(mc);
            return pcm.audibleMillis();
        } catch (IOException | UnsupportedAudioFileException | RuntimeException | LinkageError ex) {
            failed(resource, "could not be played", ex);
            return -1;
        }
    }

    private static void scheduleCleanup(Minecraft mc) {
        long end = CustomSoundPlayer.nextEnd();
        if (end < 0) return;
        TIMER.schedule(
                () -> mc.execute(() -> CustomSoundPlayer.collect(System.currentTimeMillis())),
                Math.max(50, end - System.currentTimeMillis() + 50),
                TimeUnit.MILLISECONDS);
    }
}
