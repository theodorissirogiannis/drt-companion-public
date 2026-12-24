package com.drtheory.companion.app;

import com.drtheory.companion.core.io.Guard;
import com.drtheory.companion.core.theme.TextTheme;
import java.lang.reflect.Field;
import java.util.Deque;
import java.util.function.UnaryOperator;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import org.joml.Matrix3x2fStack;

/**
 * Keeps one failing HUD element from taking the game down. Each row runs inside a guard: when it throws, the pose
 * (matrix stack) and scissor depth are put back to what they were before the row, the failure is logged
 * ({@code hud:<id>}) and counted in {@link Guard}, and after three failures within a minute the row is off until
 * the next disconnect. A replaced vanilla element whose wrapper fails (or is off) draws vanilla's own element instead.
 *
 * <p>Neither depth has a public getter in 26.3: the pose is JOML's {@code Matrix3x2fStack} (private {@code curr}) and
 * the scissor stack is a private deque of {@code GuiGraphicsExtractor}. {@link Depths#of} reads both by reflection once
 * per frame; if a field is missing, that depth is unknown ({@code -1}) and is left alone, the failure is still
 * contained.
 */
public final class HudGuard {

    /** The two stack depths a row may leave unbalanced, and how to pop them. */
    interface Depths {
        /** The pose stack depth, or -1 when unknown. */
        int pose();

        /** The scissor stack depth, or -1 when unknown. */
        int scissor();

        void popPose();

        void popScissor();

        /** Pops everything pushed since {@code pose} / {@code scissor} were read. */
        default void restore(int pose, int scissor) {
            if (pose >= 0) for (int d = pose(); d > pose; d = pose()) popPose();
            if (scissor >= 0) for (int d = scissor(); d > scissor; d = scissor()) popScissor();
        }

        static Depths of(GuiGraphicsExtractor g) {
            return new Depths() {
                @Override
                public int pose() {
                    return Reflect.pose(g);
                }

                @Override
                public int scissor() {
                    return Reflect.scissor(g);
                }

                @Override
                public void popPose() {
                    g.pose().popMatrix();
                }

                @Override
                public void popScissor() {
                    g.disableScissor();
                }
            };
        }
    }

    private HudGuard() {}

    /** Wraps an added element: it runs guarded, and not at all while it is off. */
    public static HudElement element(String id, HudElement e) {
        return element(id, e, Guard.shared());
    }

    static HudElement element(String id, HudElement e, Guard state) {
        return (g, dt) -> {
            if (state.allowed(id)) run(id, state, Depths.of(g), () -> e.extractRenderState(g, dt));
        };
    }

    /**
     * Wraps a replaced element's wrapper function: the built replacement is guarded and falls back to vanilla's
     * element. The result is remembered per vanilla element, so a frame that passes the same one builds nothing.
     */
    static UnaryOperator<HudElement> replacement(String id, UnaryOperator<HudElement> wrap) {
        return replacement(id, wrap, Guard.shared());
    }

    static UnaryOperator<HudElement> replacement(String id, UnaryOperator<HudElement> wrap, Guard state) {
        HudElement[] last = new HudElement[2];
        return vanilla -> {
            if (last[0] == vanilla && last[1] != null) return last[1];
            HudElement built = wrap.apply(vanilla);
            HudElement guarded = (g, dt) -> {
                if (!state.allowed(id) || !run(id, state, Depths.of(g), () -> built.extractRenderState(g, dt))) {
                    vanilla.extractRenderState(g, dt);
                }
            };
            last[0] = vanilla;
            last[1] = guarded;
            return guarded;
        };
    }

    /** Runs {@code body}; on a throw restores the depths, logs and counts. Returns false when it threw (or is off). */
    static boolean run(String id, Guard state, Depths depths, Runnable body) {
        int pose = depths.pose();
        int scissor = depths.scissor();
        return state.call(
                id,
                id,
                Guard.Kind.HUD,
                Guard.FailMode.PASS,
                () -> {
                    boolean was = TextTheme.world(true);
                    try {
                        body.run();
                    } finally {
                        TextTheme.world(was);
                    }
                    return Boolean.TRUE;
                },
                () -> {
                    depths.restore(pose, scissor);
                    return Boolean.FALSE;
                });
    }

    /** Reads the private stack depths. */
    private static final class Reflect {
        private static final Field CURR = field(Matrix3x2fStack.class, "curr");
        private static final Field SCISSOR = field(GuiGraphicsExtractor.class, "scissorStack");
        private static Field scissorDeque;

        static int pose(GuiGraphicsExtractor g) {
            try {
                return CURR == null ? -1 : CURR.getInt(g.pose());
            } catch (ReflectiveOperationException | RuntimeException e) {
                return -1;
            }
        }

        static int scissor(GuiGraphicsExtractor g) {
            try {
                if (SCISSOR == null) return -1;
                Object stack = SCISSOR.get(g);
                if (scissorDeque == null) scissorDeque = field(stack.getClass(), "stack");
                if (scissorDeque == null) return -1;
                @SuppressWarnings("unchecked")
                Deque<ScreenRectangle> d = (Deque<ScreenRectangle>) scissorDeque.get(stack);
                return d.size();
            } catch (ReflectiveOperationException | RuntimeException e) {
                return -1;
            }
        }

        private static Field field(Class<?> c, String name) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (ReflectiveOperationException | RuntimeException e) {
                return null;
            }
        }
    }
}
