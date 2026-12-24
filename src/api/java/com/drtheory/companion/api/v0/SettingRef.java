package com.drtheory.companion.api.v0;

/**
 * A reference to one stored setting, as a settings page names it: the host's {@code Setting} implements it, so a module
 * hands its own setting to {@link SettingsEntry.Toggle} and the host reads, shows and writes it.
 */
public interface SettingRef {

    /** The config section of the key (the setting's first argument). */
    String category();

    /** The key inside the section. */
    String key();
}
