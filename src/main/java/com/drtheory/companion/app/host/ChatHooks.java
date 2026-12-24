package com.drtheory.companion.app.host;

import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.core.io.Guard;
import com.drtheory.companion.platform.GameHooks;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * The chat hooks of the modules: system-line listeners (called from the live-HUD chat row, each under the failure
 * guard while its owner is active) and the chat input's tag (owned by the module, empty while it is off).
 */
public final class ChatHooks {

    private record Reg(Id owner, String id, Consumer<String> listener) {}

    private final Predicate<Id> active;
    private final Guard guard;
    private final List<Reg> lines = new ArrayList<>();
    private final List<Reg> all = new ArrayList<>();

    /** {@code active} says whether an owner may contribute now. */
    public ChatHooks(Predicate<Id> active, Guard guard) {
        this.active = active;
        this.guard = guard;
    }

    /** The hooks of the running game. */
    static ChatHooks running(Predicate<Id> active) {
        return new ChatHooks(active, Guard.shared());
    }

    /** The module-facing registrar of {@code owner}. */
    public ModuleContext.Chat forOwner(Id owner) {
        return new ModuleContext.Chat() {
            @Override
            public void onSystemLine(String id, Consumer<String> listener) {
                synchronized (ChatHooks.this) {
                    lines.add(new Reg(owner, id, listener));
                }
            }

            @Override
            public void onLine(String id, Consumer<String> listener) {
                synchronized (ChatHooks.this) {
                    all.add(new Reg(owner, id, listener));
                }
            }

            @Override
            public void inputTag(java.util.function.UnaryOperator<String> tag) {
                GameHooks.chatInputTag(owner, tag::apply);
            }
        };
    }

    /** Drops what {@code owner} registered. */
    synchronized void removeOwner(Id owner) {
        lines.removeIf(r -> r.owner().equals(owner));
        all.removeIf(r -> r.owner().equals(owner));
    }

    /** Calls the listeners of the active modules with a clean system line. */
    public void systemLine(String clean) {
        run(lines, clean);
    }

    /** Calls the listeners of the active modules with the clean text of a chat or system line (not the action bar). */
    public void line(String clean) {
        run(all, clean);
    }

    private void run(List<Reg> from, String clean) {
        List<Reg> snapshot;
        synchronized (this) {
            snapshot = List.copyOf(from);
        }
        for (Reg r : snapshot) {
            if (active.test(r.owner()))
                guard.run("hook:chat:" + r.id(), () -> r.listener().accept(clean));
        }
    }
}
