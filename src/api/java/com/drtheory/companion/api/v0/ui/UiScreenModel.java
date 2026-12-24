package com.drtheory.companion.api.v0.ui;

import java.util.List;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * What a SCREEN contribution's model builds: a module's own full screen, drawn by the host in the shared design (frame,
 * tabs, lists, scroll bars). The host rebuilds it at tick rate or after {@code markDirty}.
 *
 * @param title the screen's title (the window title; drawn as a heading when {@code menuTab} is null)
 * @param tabs the module's own tabs, drawn as a strip above the body (may be empty); a click on one reaches
 *     {@link UiInput#click} under its key
 * @param selectedTab the key of the tab shown as selected, or null
 * @param menuTab the key the module registered its menu tab under ({@code ctx.menus().tab}): the host marks it in the main
 *     tab strip, or null for a screen with no menu tab
 * @param body the content, filling the frame between the tabs and the footer; usually a {@link UiNode.Split} of a
 *     {@link UiNode.ListView} and a {@link UiNode.Scroll}
 * @param footer the bottom row of buttons, left to right; a click reaches {@link UiInput#click} under the button's key (except {@link #CLOSE})
 */
public record UiScreenModel(
        Component title,
        List<Tab> tabs,
        @Nullable String selectedTab,
        @Nullable String menuTab,
        UiNode body,
        List<UiNode.Button> footer) {

    /** The key of a footer button that closes the screen: the host closes it (returning to the parent) and sends no click. */
    public static final String CLOSE = "close";

    /** One tab of {@link #tabs}. */
    public record Tab(String key, Component label) {}

    public UiScreenModel {
        tabs = List.copyOf(tabs);
        footer = List.copyOf(footer);
    }
}
