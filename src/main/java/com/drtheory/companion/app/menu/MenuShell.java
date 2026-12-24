package com.drtheory.companion.app.menu;

import com.drtheory.companion.api.v0.MenuEntry;
import com.drtheory.companion.app.host.MenuRegistry;
import com.drtheory.companion.app.host.ModuleStates;
import com.drtheory.companion.ui.MainTabs;
import com.drtheory.companion.ui.MenuButtons;
import java.util.ArrayList;
import java.util.List;

/** Wires the menu's tab strip and top-right buttons to the screens they open (the tabs belong to different features). */
public final class MenuShell {

    public static void install() {
        MainTabs.opens("welcome", () -> new GuiWelcome(null));
        MainTabs.opens("changelog", () -> new GuiChangelog(null));
        MainTabs.opens("patchnotes", () -> new GuiPatchNotes(null));
        MainTabs.moduleTabs(MenuShell::moduleTabs);
        MenuButtons.opens(0, from -> new GuiWelcome(from));
        MenuButtons.opens(1, GuiHudSettings::new);
    }

    /** The tabs of the modules that run now (switched on, parent and requirements met) and whose own rule shows them, in order. */
    static List<MainTabs.ModuleTab> moduleTabs() {
        List<MainTabs.ModuleTab> out = new ArrayList<>();
        for (MenuRegistry.OwnedTab t : ModuleStates.menuTabs()) {
            if (!ModuleStates.isActive(t.owner()) || !t.tab().shown().getAsBoolean()) continue;
            MenuEntry e = t.tab().entry();
            out.add(new MainTabs.ModuleTab(
                    t.tab().id(), e.nameKey(), () -> e.opens().apply(null)));
        }
        return out;
    }

    /** Drops the Settings tabs built so far, so the next time the screen opens it reads the texts of the language now selected. */
    public static void refreshTexts() {
        SettingsTable.reset();
    }

    private MenuShell() {}
}
