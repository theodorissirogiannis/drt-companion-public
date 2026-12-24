package com.drtheory.companion.api;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

/** Entry facts about the module API: its version. */
public final class DrtApi {
    private static final String RESOURCE = "api-version.txt";

    private DrtApi() {}

    /**
     * The module API version (0.x until the first stable API), as set by {@code drt_api_version} in
     * {@code gradle.properties} when the jar was built. The same value is written to {@code fabric.mod.json}.
     */
    public static String version() {
        return Holder.VERSION;
    }

    private static final class Holder {
        static final String VERSION = read();

        private static String read() {
            try (InputStream in = DrtApi.class.getResourceAsStream(RESOURCE)) {
                if (in == null) {
                    throw new IllegalStateException("Missing api resource " + RESOURCE);
                }
                return new String(in.readAllBytes(), StandardCharsets.UTF_8).strip();
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
    }
}
