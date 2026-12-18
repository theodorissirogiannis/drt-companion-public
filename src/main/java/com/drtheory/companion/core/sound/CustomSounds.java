package com.drtheory.companion.core.sound;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Stream;

/**
 * The player's own effect sounds (pure): files of {@code config/drtcompanion/sounds/}, {@code .ogg} or {@code .wav}, named in the
 * Effects settings. An empty name is the sound the mod bundles; a name that is not a plain file name, a file that is missing or one
 * that is not really Ogg Vorbis or WAV falls back to the bundled sound ({@link #resolve}, {@link #detect}), and the failure is logged once
 * per file ({@link #firstFailure}).
 */
public final class CustomSounds {

    /** The folder under the config folder. */
    public static final String FOLDER = "drtcompanion/sounds";

    /** The two formats a custom sound can be in. */
    public enum Format {
        OGG,
        WAV
    }

    private static final Set<String> FAILED = new HashSet<>();

    /** The format a file's first bytes say ("OggS", or "RIFF" ... "WAVE"), or null when it is neither. */
    public static Format detect(byte[] head) {
        if (head == null) return null;
        if (head.length >= 4 && head[0] == 'O' && head[1] == 'g' && head[2] == 'g' && head[3] == 'S') return Format.OGG;
        if (head.length >= 12
                && head[0] == 'R'
                && head[1] == 'I'
                && head[2] == 'F'
                && head[3] == 'F'
                && head[8] == 'W'
                && head[9] == 'A'
                && head[10] == 'V'
                && head[11] == 'E') return Format.WAV;
        return null;
    }

    /** Whether {@code name} is a plain file name ending in {@code .ogg} or {@code .wav} (no folders, no {@code ..}). */
    public static boolean validName(String name) {
        if (name == null || name.isBlank() || name.contains("/") || name.contains("\\") || name.contains(".."))
            return false;
        String n = name.toLowerCase(Locale.ROOT);
        return n.endsWith(".ogg") || n.endsWith(".wav");
    }

    /** The sound files of the folder, by name; none when the folder is missing. */
    public static List<String> list(Path dir) {
        List<String> out = new ArrayList<>();
        if (dir == null || !Files.isDirectory(dir)) return out;
        try (Stream<Path> files = Files.list(dir)) {
            files.filter(Files::isRegularFile)
                    .map(f -> f.getFileName().toString())
                    .filter(CustomSounds::validName)
                    .sorted(String.CASE_INSENSITIVE_ORDER)
                    .forEach(out::add);
        } catch (IOException e) {
            // an unreadable folder has no files to offer
        }
        return out;
    }

    /** The file {@code name} names inside {@code dir}, or null (the bundled sound plays) for an empty, invalid or missing name. */
    public static Path resolve(Path dir, String name) {
        if (dir == null || name == null || name.isEmpty() || !validName(name)) return null;
        Path f = dir.resolve(name);
        return Files.isRegularFile(f) ? f : null;
    }

    /** The format of the file, read from its first bytes; null when it cannot be read or is neither Ogg nor WAV. */
    public static Format detect(Path file) {
        try (InputStream in = Files.newInputStream(file)) {
            return detect(in.readNBytes(12));
        } catch (IOException e) {
            return null;
        }
    }

    /**
     * The next choice when cycling the Effects setting: the bundled sound ({@code ""}) first, then the files. A name that is no longer in
     * the list (the file was removed) counts as the bundled sound.
     *
     * @param files the names {@link #list} found
     * @param right true to go back (right-click), as the other steppers do
     */
    public static String step(List<String> files, String current, boolean right) {
        List<String> all = new ArrayList<>();
        all.add("");
        all.addAll(files);
        int i = Math.max(0, all.indexOf(current == null ? "" : current));
        int n = all.size();
        return all.get(((right ? i - 1 : i + 1) % n + n) % n);
    }

    /** True the first time {@code key} fails, so that a broken file is logged once and not at every proc. */
    public static synchronized boolean firstFailure(String key) {
        return FAILED.add(key);
    }

    /** Forgets the failures (a file may have been fixed; tests). */
    public static synchronized void clearFailures() {
        FAILED.clear();
    }

    private CustomSounds() {}
}
