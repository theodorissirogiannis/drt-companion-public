package com.drtheory.companion.app.host;

import com.drtheory.companion.api.v0.HudPhase;
import com.drtheory.companion.app.HudGuard;
import com.drtheory.companion.core.diag.Perf;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.core.theme.TextTheme;
import java.util.function.BooleanSupplier;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.jspecify.annotations.Nullable;

/**
 * The core's draw per HUD phase: after each phase it runs the UI host's overlay draw (the one tail) and, in the last
 * phase, the vanilla chat the core owns. Modules draw only through the UI host; the chat is not drawn while no
 * host is bound (the tail still runs: it reports the missing host). A frame allocates nothing here.
 */
public final class HudPhases {

    /** What the core runs after each phase: the UI host's overlay draw. */
    @FunctionalInterface
    public interface PhaseTail {
        void after(Id phase, GuiGraphicsExtractor g, DeltaTracker dt);
    }

    private static final int CHAT_TOP = HudPhase.ORDER.indexOf(HudPhase.CHAT_TOP);

    private final Perf.Key chatKey = Perf.contribution("hud", "host", "chat");
    private volatile @Nullable PhaseTail tail;
    private volatile @Nullable HudElement chat;
    private volatile BooleanSupplier hosted = () -> true;

    /** The elements draw only while {@code bound} holds (a UI host is bound): with no host nothing is drawn. */
    void onlyWhen(BooleanSupplier bound) {
        hosted = bound;
    }

    /** Runs {@code t} after every phase (the core's UI surfaces; one tail). */
    void afterPhase(PhaseTail t) {
        tail = t;
    }

    /** The vanilla chat and the chat sections, drawn in the last phase under the failure guard. */
    public void chat(HudElement element) {
        chat = HudGuard.element("hud:chat", element);
    }

    /** Draws one phase (an index into {@link HudPhase#ORDER}). */
    public void draw(int phase, GuiGraphicsExtractor g, DeltaTracker dt) {
        boolean was = TextTheme.world(true);
        try {
            HudElement c = chat;
            if (phase == CHAT_TOP && c != null && hosted.getAsBoolean()) {
                long t = Perf.start();
                try {
                    c.extractRenderState(g, dt);
                } finally {
                    Perf.end(chatKey, t);
                }
            }
            PhaseTail t = tail;
            if (t != null) t.after(HudPhase.ORDER.get(phase), g, dt);
        } finally {
            TextTheme.world(was);
        }
    }
}
