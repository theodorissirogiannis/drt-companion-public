package com.drtheory.companion.core.id;

import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * An identifier {@code <namespace>:<module>[/<segment>...]}. The namespace is {@code drtcompanion} for the mod's own ids
 * and the mod id for a third party's. The path is one or more segments joined by {@code /}; the first segment is the
 * module. Namespace and segments use {@code [a-z0-9_]+} (no {@code .} or {@code -}, unlike Minecraft's identifiers, so an id
 * is also a safe file-name part and a safe config-key part).
 *
 * @param namespace the owner of the id
 * @param path the module and its segments, joined by {@code /}
 */
public record Id(String namespace, String path) {

    /** The namespace of the mod's own ids. */
    public static final String OFFICIAL = "drtcompanion";

    private static final Pattern PART = Pattern.compile("[a-z0-9_]+");

    public Id {
        if (!PART.matcher(namespace).matches()) {
            throw new IllegalArgumentException("bad id namespace: '" + namespace + "'");
        }
        for (String segment : path.split("/", -1)) {
            if (!PART.matcher(segment).matches()) {
                throw new IllegalArgumentException("bad id path: '" + path + "'");
            }
        }
    }

    /** Parses {@code namespace:path}; throws {@link IllegalArgumentException} when the text breaks the grammar. */
    public static Id parse(String text) {
        int colon = text.indexOf(':');
        if (colon < 0 || text.indexOf(':', colon + 1) >= 0) {
            throw new IllegalArgumentException("an id is <namespace>:<path>: '" + text + "'");
        }
        return new Id(text.substring(0, colon), text.substring(colon + 1));
    }

    /** True when {@code text} is a valid id. */
    public static boolean isValid(String text) {
        try {
            parse(text);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    /** An official id: {@code drtcompanion:<module>[/<segment>...]}. */
    public static Id of(String module, String... segments) {
        return new Id(OFFICIAL, segments.length == 0 ? module : module + "/" + String.join("/", segments));
    }

    /** The first path segment: the module the id belongs to. */
    public String module() {
        int slash = path.indexOf('/');
        return slash < 0 ? path : path.substring(0, slash);
    }

    /** True for an id in the mod's own namespace. */
    public boolean official() {
        return OFFICIAL.equals(namespace);
    }

    /** Throws {@link IllegalStateException} naming the first id that occurs twice; for registries that must not clash. */
    public static void requireUnique(Collection<Id> ids) {
        Set<Id> seen = new HashSet<>();
        for (Id id : ids) {
            if (!seen.add(id)) {
                throw new IllegalStateException("duplicate id: " + id);
            }
        }
    }

    @Override
    public String toString() {
        return namespace + ":" + path;
    }
}
