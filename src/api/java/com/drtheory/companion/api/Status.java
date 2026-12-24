package com.drtheory.companion.api;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * The stability of an API package or type. Every package of the api source set carries one on its
 * {@code package-info}; a type may carry a different one (for example a {@link Level#DEPRECATED} type inside a stable
 * package). Compile-time only: it adds no runtime dependency.
 */
@Documented
@Retention(RetentionPolicy.CLASS)
@Target({ElementType.PACKAGE, ElementType.TYPE})
public @interface Status {
    /** The stability level. */
    Level value();

    /** The stability levels. */
    enum Level {
        /** May change or go in any release until the first stable API version. */
        EXPERIMENTAL,
        /** Changes only compatibly within an API major version. */
        STABLE,
        /** Still works; will be removed in a later API version. */
        DEPRECATED,
        /** Visible for the mod's own use; not for modules. */
        INTERNAL
    }
}
