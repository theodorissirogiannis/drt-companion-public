package com.drtheory.companion.core.diag;

/**
 * The exception of an event, reduced to what a report needs.
 *
 * @param type the class name
 * @param msg the message (scrubbed when written), or empty
 * @param fp the {@link Fingerprints#of fingerprint}
 * @param stack the in-mod frames, compacted
 */
public record Exc(String type, String msg, String fp, String stack) {}
