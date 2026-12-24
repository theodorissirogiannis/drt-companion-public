package com.drtheory.companion.api.v0;

import com.drtheory.companion.core.id.Id;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * The static facts of a module.
 *
 * @param id the module id, {@code <namespace>:<module>}
 * @param nameKey the language key of the module's display name
 * @param stage how settled the module is
 * @param apiRange the API versions the module is written for (informational in v0)
 * @param requires modules that must be active for this one to be
 * @param uses modules this one uses when present (an unknown one is only a warning)
 * @param defaultEnabled whether the module is on until the player turns it off
 * @param activation when the module is active
 * @param parent the module (or switchable contribution, such as {@code drtcompanion:hud/chat_feed}) this one is
 *     shown under; it does not run or count as active while the parent is switched off or not running; null for a
 *     top-level module
 * @param order where the module sits in the Modules menu among its siblings (lower first; ties keep registration
 *     order); {@link #DEFAULT_ORDER} when a module does not say
 * @param required whether the module cannot be switched off: the Modules tab shows no switch for it and neither a stored
 *     {@code false}, safe mode nor a bisect step holds it off (the standard UI host is one); it can still be replaced
 */
public record ModuleDescriptor(
        Id id,
        String nameKey,
        Stage stage,
        String apiRange,
        List<Id> requires,
        List<Id> uses,
        boolean defaultEnabled,
        Activation activation,
        @Nullable Id parent,
        int order,
        boolean required) {

    /** How settled a module is. */
    public enum Stage {
        STABLE,
        EXPERIMENTAL,
        DEPRECATED
    }

    /** When a module is active: only in a session, or always (such as the map). */
    public enum Activation {
        SESSION,
        ALWAYS
    }

    /** The order of a module that does not set one: after the officially ordered ones. */
    public static final int DEFAULT_ORDER = 1000;

    /** A switchable module with this order. */
    public ModuleDescriptor(
            Id id,
            String nameKey,
            Stage stage,
            String apiRange,
            List<Id> requires,
            List<Id> uses,
            boolean defaultEnabled,
            Activation activation,
            @Nullable Id parent,
            int order) {
        this(id, nameKey, stage, apiRange, requires, uses, defaultEnabled, activation, parent, order, false);
    }

    /** A module with a parent (or none) and the default order. */
    public ModuleDescriptor(
            Id id,
            String nameKey,
            Stage stage,
            String apiRange,
            List<Id> requires,
            List<Id> uses,
            boolean defaultEnabled,
            Activation activation,
            @Nullable Id parent) {
        this(id, nameKey, stage, apiRange, requires, uses, defaultEnabled, activation, parent, DEFAULT_ORDER);
    }

    /** A top-level module (no parent). */
    public ModuleDescriptor(
            Id id,
            String nameKey,
            Stage stage,
            String apiRange,
            List<Id> requires,
            List<Id> uses,
            boolean defaultEnabled,
            Activation activation) {
        this(id, nameKey, stage, apiRange, requires, uses, defaultEnabled, activation, null, DEFAULT_ORDER);
    }

    /** This descriptor with another {@link #order}. */
    public ModuleDescriptor withOrder(int newOrder) {
        return new ModuleDescriptor(
                id, nameKey, stage, apiRange, requires, uses, defaultEnabled, activation, parent, newOrder, required);
    }

    /** This descriptor marked as a module that cannot be switched off. */
    public ModuleDescriptor withRequired() {
        return new ModuleDescriptor(
                id, nameKey, stage, apiRange, requires, uses, defaultEnabled, activation, parent, order, true);
    }

    public ModuleDescriptor {
        requires = List.copyOf(requires);
        uses = List.copyOf(uses);
    }
}
