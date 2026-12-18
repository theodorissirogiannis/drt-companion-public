package com.drtheory.companion.app.menu;

import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.feature.augment.GuiAugments;
import com.drtheory.companion.feature.combat.GuiCombat;
import com.drtheory.companion.feature.dry.GuiDry;
import com.drtheory.companion.feature.map.view.GuiMap;
import com.drtheory.companion.feature.orbing.GuiOrbing;
import com.drtheory.companion.feature.run.GuiRunBrowser;
import com.drtheory.companion.feature.shopping.GuiShops;
import com.drtheory.companion.ui.MainTabs;
import com.drtheory.companion.ui.MenuButtons;

/** Wires the menu's tab strip and top-right buttons to the screens they open (the tabs belong to different features). */
public final class MenuShell {

    public static void install() {
        MainTabs.opens("welcome", () -> new GuiWelcome(null));
        MainTabs.opens("runs", GuiRunBrowser::new);
        MainTabs.opens("augments", GuiAugments::new);
        MainTabs.opens("orbing", GuiOrbing::new);
        MainTabs.opens("shops", GuiShops::new);
        MainTabs.opens("map", GuiMap::new);
        MainTabs.opens("combat", GuiCombat::new);
        MainTabs.opens("dry", GuiDry::new);
        MainTabs.shownWhen("dry", Settings.DRY_TRACKER::get);
        MainTabs.opens("changelog", () -> new GuiChangelog(null));
        MainTabs.opens("patchnotes", () -> new GuiPatchNotes(null));
        MenuButtons.opens(1, GuiWiki::new);
        MenuButtons.opens(2, GuiHudEditor::new);
        MenuButtons.opens(3, GuiHudSettings::new);
    }

    /** Drops the Settings tabs built so far, so the next time the screen opens it reads the texts of the language now selected. */
    public static void refreshTexts() {
        SettingsTable.reset();
    }

    private MenuShell() {}
}
