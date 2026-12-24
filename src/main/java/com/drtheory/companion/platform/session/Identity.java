package com.drtheory.companion.platform.session;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;

/** Who the player is, as far as saved files are concerned. */
public final class Identity {

    private Identity() {}

    /**
     * A short one-way digest of an account id: enough to tell two accounts apart, not the id itself (the config gets sent around in bug
     * reports). It keys the saved per-character files, so its output never changes.
     */
    public static String accountHash(UUID id) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest(id.toString().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(d, 0, 8);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e); // every JVM has SHA-256
        }
    }
}
