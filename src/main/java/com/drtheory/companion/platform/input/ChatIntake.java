package com.drtheory.companion.platform.input;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * Where an incoming chat message, action-bar line or title goes to be turned into {@link ChatLine} records and chat facts.
 * The run module installs the reader (the chat context: pairing, dedupe, the line log, the rule chain) while it registers; it
 * stays installed whether the module is switched on or off, as the chat pipeline always ran. With no reader (a build without
 * the run module) a message reaches nobody, its hover item is null and no drop line is hidden.
 */
public final class ChatIntake {

    /** What the run module provides. */
    public interface Reader {
        /** A game message of {@code type} ({@code SYSTEM}, {@code GAME_INFO}, {@code CHAT}); {@code kinds} is its {@link LineClassifier} mask, or -1 to classify here. */
        void message(Component message, String type, int kinds);

        /** The item a SHOW hover in {@code message} holds, or null. */
        @Nullable
        ItemStack hoverStack(Component message);

        /** Whether DR's drop announcements leave the main chat now (the DRT section is on and capture runs). */
        boolean hidesDropLines();

        /** The live-HUD lines that work with capture off: combat, ability, alignment, buffs, hearthstone, equipment. */
        void liveHud(String clean);
    }

    private static final Reader NONE = new Reader() {
        @Override
        public void message(Component message, String type, int kinds) {}

        @Override
        public @Nullable ItemStack hoverStack(Component message) {
            return null;
        }

        @Override
        public boolean hidesDropLines() {
            return false;
        }

        @Override
        public void liveHud(String clean) {}
    };

    private static volatile Reader reader = NONE;

    private ChatIntake() {}

    /** Installs the reader (the run module's registration). */
    public static void install(Reader r) {
        reader = r;
    }

    /** Forgets the reader (tests). */
    public static void clear() {
        reader = NONE;
    }

    /** See {@link Reader#message}. */
    public static void message(Component message, String type) {
        reader.message(message, type, -1);
    }

    /** See {@link Reader#message}. */
    public static void message(Component message, String type, int kinds) {
        reader.message(message, type, kinds);
    }

    /** See {@link Reader#hoverStack}. */
    public static @Nullable ItemStack hoverStack(Component message) {
        return reader.hoverStack(message);
    }

    /** See {@link Reader#hidesDropLines}. */
    public static boolean hidesDropLines() {
        return reader.hidesDropLines();
    }

    /** See {@link Reader#liveHud}. */
    public static void liveHud(String clean) {
        reader.liveHud(clean);
    }
}
