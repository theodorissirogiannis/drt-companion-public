package com.drtheory.companion.ui;

/** At most one hand-driven text field (IntField / TextField) has the focus: claiming it blurs the previous owner (pure bookkeeping). */
public final class FieldFocus {

    private static Object owner;
    private static Runnable blur;

    /** {@code who} takes the focus; the previous owner's blur runs. {@code blurWho} is how to take it from {@code who} later. */
    public static synchronized void claim(Object who, Runnable blurWho) {
        Runnable prev = owner != null && owner != who ? blur : null;
        owner = who;
        blur = blurWho;
        if (prev != null) prev.run();
    }

    /** {@code who} lost the focus on its own. */
    public static synchronized void release(Object who) {
        if (owner == who) {
            owner = null;
            blur = null;
        }
    }

    public static synchronized Object owner() {
        return owner;
    }

    private FieldFocus() {}
}
