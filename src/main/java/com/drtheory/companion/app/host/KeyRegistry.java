package com.drtheory.companion.app.host;

import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.core.io.Guard;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

/**
 * The key mappings of every module. Fabric takes a mapping only while the game starts, so each declaration is
 * registered at once ({@link Maker}) and stays in Controls whatever happens to its module; every tick {@link #tick}
 * drains the clicks of every mapping, and runs the action of those whose owner is active (under the failure guard).
 */
public final class KeyRegistry {

    /** What a declaration names; the translation key, default and category are what Controls shows. */
    public record Decl(Id owner, String id, String translationKey, int defaultKey) {}

    /** A registered mapping: how many presses it has pending. */
    public interface Source {
        /** Consumes one pending press. */
        boolean consumeClick();
    }

    /** Registers the Fabric mapping of a declaration. */
    public interface Maker {
        /** Creates and registers the mapping. */
        Source make(Decl decl);
    }

    private record Reg(Decl decl, Source key, Runnable press) {}

    private final Predicate<Id> active;
    private final Guard guard;
    private final Maker maker;
    private final List<Reg> regs = new ArrayList<>();
    private final Set<String> ids = new HashSet<>();

    /** {@code maker} registers a mapping with the game. */
    public KeyRegistry(Predicate<Id> active, Guard guard, Maker maker) {
        this.active = active;
        this.guard = guard;
        this.maker = maker;
    }

    /** The registry of the running game. */
    static KeyRegistry running(Predicate<Id> active) {
        return new KeyRegistry(active, Guard.shared(), FabricKeys::make);
    }

    /** The module-facing registrar of {@code owner}. */
    public ModuleContext.Keys forOwner(Id owner) {
        return (id, translationKey, defaultKey, onPress) -> {
            synchronized (this) {
                if (!ids.add(id)) throw new IllegalArgumentException("key id already registered: " + id);
                Decl d = new Decl(owner, id, translationKey, defaultKey);
                regs.add(new Reg(d, maker.make(d), onPress));
            }
        };
    }

    /** The declarations, in registration order. */
    public synchronized List<Decl> declared() {
        return regs.stream().map(Reg::decl).toList();
    }

    /** One tick: runs the action once per press of each mapping whose owner is active; other presses are dropped. */
    public void tick() {
        List<Reg> snapshot;
        synchronized (this) {
            snapshot = List.copyOf(regs);
        }
        for (Reg r : snapshot) {
            while (r.key().consumeClick()) {
                if (active.test(r.decl().owner()))
                    guard.run("hook:key:" + r.decl().id(), r.press());
            }
        }
    }
}
