package com.drtheory.companion.platform.sound;

import com.drtheory.companion.core.sound.CustomSounds;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.UnsupportedAudioFileException;
import net.minecraft.client.sounds.JOrbisAudioStream;
import org.lwjgl.openal.AL10;

/**
 * Plays a player's own {@code .ogg} or {@code .wav} file through the game's OpenAL device. The file is decoded to 16-bit PCM once
 * (Ogg with the game's own Vorbis decoder {@link JOrbisAudioStream}, WAV with {@code javax.sound.sampled}, which also converts 8- and
 * 24-bit and A-law / mu-law files), put into an OpenAL buffer and played from a source of its own that follows the listener, so it is
 * heard in both ears like the bundled UI-style sound. The caller gives the volume (master times a category). Finished sources are
 * deleted at the next play and by a timer. Every failure is thrown to the caller, which falls back to the bundled sound.
 */
final class CustomSoundPlayer {

    /** Decoded sound: 16-bit little-endian PCM. */
    record Pcm(byte[] data, int channels, int rate) {
        long millis() {
            return data.length * 1000L / ((long) channels * 2 * rate);
        }

        /** Up to the last sample louder than about 1 % of full scale: the clip without its trailing silence. */
        long audibleMillis() {
            int frame = channels * 2;
            for (int i = data.length - 2; i >= 0; i -= 2) {
                int v = (short) ((data[i] & 0xFF) | (data[i + 1] << 8));
                if (Math.abs(v) >= 328) return (i / frame + 1) * 1000L / rate;
            }
            return 0;
        }
    }

    private record Key(Path file, long modified, long size) {}

    private record Voice(int source, int buffer, long endMs) {}

    private static final Map<Key, Pcm> CACHE = new HashMap<>();
    private static final List<Voice> VOICES = new ArrayList<>();

    private CustomSoundPlayer() {}

    /** The decoded file, from the cache when it did not change. Throws for a file the decoders cannot read. */
    static Pcm load(Path file) throws IOException, UnsupportedAudioFileException {
        Key key = new Key(file, Files.getLastModifiedTime(file).toMillis(), Files.size(file));
        synchronized (CACHE) {
            Pcm hit = CACHE.get(key);
            if (hit != null) return hit;
        }
        CustomSounds.Format format = CustomSounds.detect(file);
        if (format == null) throw new UnsupportedAudioFileException("not an Ogg Vorbis or WAV file");
        Pcm pcm = format == CustomSounds.Format.OGG ? decodeOgg(file) : decodeWav(file);
        synchronized (CACHE) {
            if (CACHE.size() > 16) CACHE.clear();
            CACHE.put(key, pcm);
        }
        return pcm;
    }

    private static Pcm decodeOgg(Path file) throws IOException, UnsupportedAudioFileException {
        try (InputStream in = Files.newInputStream(file)) {
            return decodeOgg(in);
        }
    }

    /** Decodes an Ogg Vorbis stream (16-bit, mono or stereo); the caller closes {@code in}. */
    static Pcm decodeOgg(InputStream in) throws IOException, UnsupportedAudioFileException {
        try (JOrbisAudioStream ogg = new JOrbisAudioStream(in)) {
            AudioFormat f = ogg.getFormat();
            if (f.getSampleSizeInBits() != 16 || f.isBigEndian() || f.getChannels() < 1 || f.getChannels() > 2)
                throw new UnsupportedAudioFileException("unsupported Vorbis layout " + f);
            ByteBuffer all = ogg.readAll();
            byte[] data = new byte[all.remaining()];
            all.get(data);
            return new Pcm(data, f.getChannels(), (int) f.getSampleRate());
        }
    }

    private static Pcm decodeWav(Path file) throws IOException, UnsupportedAudioFileException {
        try (AudioInputStream raw = AudioSystem.getAudioInputStream(file.toFile())) {
            AudioFormat src = raw.getFormat();
            if (src.getChannels() < 1 || src.getChannels() > 2)
                throw new UnsupportedAudioFileException("unsupported channel count " + src.getChannels());
            AudioFormat target = new AudioFormat(
                    AudioFormat.Encoding.PCM_SIGNED,
                    src.getSampleRate(),
                    16,
                    src.getChannels(),
                    src.getChannels() * 2,
                    src.getSampleRate(),
                    false);
            try (AudioInputStream pcm = AudioSystem.getAudioInputStream(target, raw)) {
                return new Pcm(pcm.readAllBytes(), target.getChannels(), (int) target.getSampleRate());
            }
        }
    }

    /**
     * Starts the sound at {@code volume} (0 to 1; nothing at 0). Call on the client thread, where the game's OpenAL context is current.
     * Throws when OpenAL refuses the buffer or the source.
     */
    static void play(Pcm pcm, float volume) {
        if (volume <= 0F) return;
        collect(System.currentTimeMillis());
        ByteBuffer direct = ByteBuffer.allocateDirect(pcm.data().length).order(ByteOrder.nativeOrder());
        direct.put(pcm.data()).flip();
        int buffer = AL10.alGenBuffers();
        int source = AL10.alGenSources();
        try {
            AL10.alBufferData(
                    buffer, pcm.channels() == 1 ? AL10.AL_FORMAT_MONO16 : AL10.AL_FORMAT_STEREO16, direct, pcm.rate());
            AL10.alSourcei(source, AL10.AL_BUFFER, buffer);
            AL10.alSourcef(source, AL10.AL_GAIN, Math.min(1F, volume));
            AL10.alSourcei(source, AL10.AL_SOURCE_RELATIVE, AL10.AL_TRUE);
            AL10.alSource3f(source, AL10.AL_POSITION, 0F, 0F, 0F);
            AL10.alSourcePlay(source);
            int err = AL10.alGetError();
            if (err != AL10.AL_NO_ERROR) throw new IllegalStateException("OpenAL error " + err);
        } catch (RuntimeException e) {
            AL10.alDeleteSources(source);
            AL10.alDeleteBuffers(buffer);
            throw e;
        }
        VOICES.add(new Voice(source, buffer, System.currentTimeMillis() + pcm.millis() + 250));
    }

    /** The time after which the oldest sound has ended, or -1 when none plays. */
    static long nextEnd() {
        long end = -1;
        for (Voice v : VOICES) end = end < 0 ? v.endMs : Math.min(end, v.endMs);
        return end;
    }

    /** Deletes the sources and buffers of the sounds that have ended. */
    static void collect(long nowMs) {
        for (Iterator<Voice> it = VOICES.iterator(); it.hasNext(); ) {
            Voice v = it.next();
            if (v.endMs > nowMs && AL10.alGetSourcei(v.source, AL10.AL_SOURCE_STATE) == AL10.AL_PLAYING) continue;
            AL10.alDeleteSources(v.source);
            AL10.alDeleteBuffers(v.buffer);
            it.remove();
        }
    }
}
