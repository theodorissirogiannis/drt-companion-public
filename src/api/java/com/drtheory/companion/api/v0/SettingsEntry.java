package com.drtheory.companion.api.v0;

import com.drtheory.companion.core.id.Id;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * One row of a {@link SettingsPage}. The texts come from the lang file: a row {@code key} of the page {@code p} reads
 * {@code drtcompanion.settings.<p>.<key>.name} and {@code ....desc} (a {@link Header} or {@link Note} reads {@code .name}).
 * A row of a page whose module does not run is shown greyed "module off". Experimental (API v0): the entry kinds a real
 * module needs are added one by one; today a toggle, a number stepper, a choice, an action button, a text, a colour and a
 * module-drawn row.
 */
public sealed interface SettingsEntry {

    /** The row's key, unique inside its page. */
    String key();

    /**
     * Shown only while the module {@code requires} runs (null: always); a row of a child module's group does not show
     * while that module is off or absent.
     */
    @Nullable
    Id requires();

    /** A group heading; the rows after it, up to the next heading, fold with it. */
    record Header(String key, @Nullable Id requires) implements SettingsEntry {
        public Header(String key) {
            this(key, null);
        }
    }

    /** A line of text under no switch. */
    record Note(String key) implements SettingsEntry {
        @Override
        public @Nullable Id requires() {
            return null;
        }
    }

    /** An on/off row over a stored boolean. */
    record Toggle(String key, SettingRef setting, @Nullable Id requires) implements SettingsEntry {
        public Toggle(String key, SettingRef setting) {
            this(key, setting, null);
        }
    }

    /** A number row over a stored int, stepped by {@code step} between {@code min} and {@code max} (shown with {@code unit}). */
    record Stepper(
            String key,
            SettingRef setting,
            int min,
            int max,
            int step,
            String unit,
            @Nullable Id requires) implements SettingsEntry {
        public Stepper(String key, SettingRef setting, int min, int max, int step, String unit) {
            this(key, setting, min, max, step, unit, null);
        }
    }

    /**
     * A row that cycles a stored string through {@code options}; an option's text is the lang key {@code
     * drtcompanion.settings.<page>.<key>.opt.<option>} (the option itself when the key is missing).
     */
    record Choice(
            String key,
            SettingRef setting,
            List<String> options,
            @Nullable Id requires) implements SettingsEntry {
        public Choice {
            options = List.copyOf(options);
        }

        public Choice(String key, SettingRef setting, List<String> options) {
            this(key, setting, options, null);
        }
    }

    /** A button: a click runs {@code action} (on the game thread). */
    record Action(String key, Runnable action, @Nullable Id requires) implements SettingsEntry {
        public Action(String key, Runnable action) {
            this(key, action, null);
        }
    }

    /** A text field over a stored string (edited in the row: type, Enter or a click elsewhere keeps it, Escape drops it). */
    record Text(
            String key,
            SettingRef setting,
            int maxLength,
            @Nullable Id requires) implements SettingsEntry {
        public Text(String key, SettingRef setting, int maxLength) {
            this(key, setting, maxLength, null);
        }
    }

    /** A colour field over a stored string {@code #RRGGBB}, with a swatch (edited like a {@link Text}). */
    record Colour(String key, SettingRef setting, @Nullable Id requires) implements SettingsEntry {
        public Colour(String key, SettingRef setting) {
            this(key, setting, null);
        }
    }

    /** A row the module draws the value of: {@link Custom.Cell#value()} at the right, a click calls {@link Custom.Cell#click}. */
    record Custom(String key, Cell cell, @Nullable Id requires) implements SettingsEntry {
        public Custom(String key, Cell cell) {
            this(key, cell, null);
        }

        /** The module's side of a custom row. */
        public interface Cell {
            /** The text at the right of the row. */
            String value();

            /** The row's name when the module draws it instead of the lang file (null: {@code ....<key>.name}). */
            default @Nullable String label() {
                return null;
            }

            /** The row's description when the module draws it instead of the lang file (null: {@code ....<key>.desc}). */
            default @Nullable String desc() {
                return null;
            }

            /** A click on the row; {@code up} is the right half (or the right button), {@code shift} the Shift key. */
            void click(boolean up, boolean shift);
        }
    }
}
