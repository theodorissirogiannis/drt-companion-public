package com.drtheory.companion.feature.droprates;

import com.drtheory.companion.api.v0.ui.UiAnchor;
import com.drtheory.companion.api.v0.ui.UiContribution;
import com.drtheory.companion.api.v0.ui.UiInput;
import com.drtheory.companion.api.v0.ui.UiNode;
import com.drtheory.companion.api.v0.ui.UiSurface;
import com.drtheory.companion.core.id.Id;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * The panel beside the Beta Vendor page: the page, its level and tier, the Rarity setting, the counts of the run, the re-roll method
 * and the Start / Stop button. It exists only while the open page is the one the setting asks for.
 */
final class DropratesPanel {

    static final Id PANEL = Id.of("droprates", "panel");
    private static final String START = "start";

    private DropratesPanel() {}

    /** What the panel shows: plain values, so the model is built without the game. */
    record View(Page page, boolean running, Sampler.Stats stats, int cap, String status, String stopReason) {}

    static UiContribution contribution() {
        return UiContribution.of(
                        PANEL, UiSurface.SCREEN_SIDE, UiAnchor.at(UiAnchor.Edge.TOP_RIGHT), 1, DropratesPanel::model)
                .onScreens(s -> s instanceof AbstractContainerScreen<?>)
                .withInput(new UiInput() {
                    @Override
                    public boolean click(String key, double x, double y, int button) {
                        if (button != InputConstants.MOUSE_BUTTON_LEFT || !START.equals(key)) return false;
                        DropratesModule.toggle();
                        return true;
                    }
                });
    }

    private static @Nullable UiNode model() {
        View v = DropratesModule.view();
        return v == null ? null : panel(v);
    }

    static UiNode panel(View v) {
        Sampler.Stats s = v.stats();
        Page p = v.page();
        List<UiNode> c = new ArrayList<>();
        c.add(UiNode.Line.of("§7Page", "§f" + p.title()));
        c.add(UiNode.Line.of("§7Level", "§f" + p.level() + " §8(tier " + p.tier() + ")"));
        c.add(UiNode.Line.of("§7Rarity", (p.random() ? "§a" : "§c") + p.rarity()));
        c.add(UiNode.Line.of("§7Re-roll", "§f" + s.method() + " §8(" + DropratesSettings.METHOD.get() + ")"));
        for (Map.Entry<String, Integer> e : s.counts().entrySet())
            c.add(UiNode.Line.of(
                    "§7" + label(e.getKey()), "§f" + e.getValue() + " §8" + percent(e.getValue(), s.items())));
        c.add(UiNode.Line.of("§7Items", "§f" + s.items()));
        c.add(UiNode.Line.of("§7Redraws", "§f" + s.counted() + " §8counted, " + s.skipped() + " skipped"));
        if (!s.lastSkip().isEmpty()) c.add(UiNode.Line.of("§7Last skip", "§8" + s.lastSkip()));
        c.add(UiNode.Line.of("§7Legendaries", "§e" + s.legendaries() + " §8/ " + v.cap()));
        c.add(new UiNode.Button(START, Component.literal(v.running() ? "§cStop" : "Start")));
        if (!v.status().isEmpty()) c.add(UiNode.Line.of("§e" + v.status(), ""));
        else if (!v.running() && !v.stopReason().isEmpty()) c.add(UiNode.Line.of("§8stopped: " + v.stopReason(), ""));
        for (String n : s.notes()) c.add(UiNode.Line.of("§8" + n, ""));
        return new UiNode.Panel(Component.literal("§lDROP RATES §8(maintainer)"), c);
    }

    private static String label(String id) {
        String lower = id.toLowerCase(Locale.ROOT).replace('_', ' ');
        return Character.toUpperCase(lower.charAt(0)) + lower.substring(1);
    }

    static String percent(int n, int total) {
        return total == 0 ? "0%" : String.format(Locale.ROOT, "%.1f%%", 100.0 * n / total);
    }
}
