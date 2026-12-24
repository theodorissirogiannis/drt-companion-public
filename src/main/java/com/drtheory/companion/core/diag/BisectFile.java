package com.drtheory.companion.core.diag;

import com.drtheory.companion.core.io.AtomicFiles;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.jspecify.annotations.Nullable;

/** The state of a running bisect ({@code core/diag/bisect.json}), so a search survives the restarts between its steps. */
public final class BisectFile {

    public static final String FILE = "bisect.json";

    private final Path file;

    public BisectFile(Path dir) {
        this.file = dir.resolve(FILE);
    }

    /** The saved search, or null when none runs or the file is not readable. */
    public @Nullable Bisect read() {
        try {
            return Bisect.fromJson(JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)));
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    /** Saves the search; false when it could not be written. */
    public boolean write(Bisect b) {
        try {
            Files.createDirectories(file.getParent());
            AtomicFiles.write(file, b.toJson().toString().getBytes(StandardCharsets.UTF_8));
            return true;
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    /** Ends the search: the file goes, nothing is held off. */
    public void delete() {
        try {
            Files.deleteIfExists(file);
        } catch (IOException | RuntimeException e) {
            // a stale file only resumes a finished search
        }
    }
}
