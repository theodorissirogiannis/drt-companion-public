package com.drtheory.companion.api.v0;

import com.drtheory.companion.core.id.Id;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * A module's page of the Settings screen. Without {@code joins} it is a tab of its own, titled {@code
 * drtcompanion.settings.<page>.title}; its first row is the owner's master switch ({@code master}, null: none) and a page
 * of a module that is absent is not there at all; it sits before the host tab {@code beforeGroup} (null: before the Modules
 * tab), pages with the same anchor in ascending {@code order}. With {@code joins} (the id of a tab of the host) its rows are a group of
 * that tab instead, placed before the group {@code beforeGroup} (null: at the end); the tab shows the group only while the
 * owner runs. {@code <page>} is the path of {@code id} (the lang prefix of the rows).
 *
 * @param id unique across all modules; its path is the lang prefix and the tab id
 * @param owner the module the page belongs to; its rows are greyed "module off" while it does not run
 * @param master the owner's switch, shown as the page's first row (null: none)
 * @param joins the host tab this page adds a group to (null: a tab of its own)
 * @param beforeGroup with {@code joins}: the key of the group the new one goes before (null: last); without: the id of the host tab
 *     the new tab goes before (null: before the Modules tab)
 * @param order the place among pages with the same anchor, ascending (ties in registration order)
 * @param entries the rows, in order
 */
public record SettingsPage(
        Id id,
        Id owner,
        @Nullable SettingRef master,
        @Nullable String joins,
        @Nullable String beforeGroup,
        int order,
        List<SettingsEntry> entries) {

    public SettingsPage {
        entries = List.copyOf(entries);
    }

    /** A page that is a tab of its own, with the owner's {@code master} switch, before the host tab {@code beforeTab}. */
    public static SettingsPage tab(
            Id id, Id owner, SettingRef master, @Nullable String beforeTab, int order, List<SettingsEntry> entries) {
        return new SettingsPage(id, owner, master, null, beforeTab, order, entries);
    }

    /** A page that adds a group to the host tab {@code joins}, before the group {@code beforeGroup}. */
    public static SettingsPage group(
            Id id, Id owner, String joins, @Nullable String beforeGroup, List<SettingsEntry> entries) {
        return new SettingsPage(id, owner, null, joins, beforeGroup, 0, entries);
    }
}
