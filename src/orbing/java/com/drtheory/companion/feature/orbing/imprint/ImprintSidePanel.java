package com.drtheory.companion.feature.orbing.imprint;

import com.drtheory.companion.api.v0.ui.UiAnchor;
import com.drtheory.companion.api.v0.ui.UiContribution;
import com.drtheory.companion.api.v0.ui.UiInput;
import com.drtheory.companion.api.v0.ui.UiNode;
import com.drtheory.companion.api.v0.ui.UiSurface;
import com.drtheory.companion.core.domain.StatNames;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.feature.orbing.OrbRunner;
import com.drtheory.companion.feature.orbing.OrbingModule;
import com.drtheory.companion.feature.orbing.PlanItemReader;
import com.drtheory.companion.platform.dialog.DialogState;
import com.drtheory.companion.ui.IntField;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/** The auto-imprint panel beside the Enchanter's imprint dialog (the same place as the Augment panel beside the smith). */
final class ImprintSidePanel {

    static final Id PANEL = Id.of("orbing", "imprint");

    private ImprintSidePanel() {}

    static List<UiContribution> contributions() {
        return List.of(UiContribution.of(
                        PANEL,
                        UiSurface.SCREEN_SIDE,
                        UiAnchor.at(UiAnchor.Edge.TOP_RIGHT),
                        0,
                        () -> panel(Minecraft.getInstance().gui.screen()))
                .onScreens(s -> AutoImprint.dialog(s) != null)
                .withInput(new UiInput() {
                    @Override
                    public boolean click(String key, double x, double y, int button) {
                        return OrbingModule.enabled()
                                && AutoImprint.press(
                                        key, Minecraft.getInstance().gui.screen());
                    }
                }));
    }

    private static UiNode.FieldState capState() {
        return new UiNode.FieldState() {
            @Override
            public String text() {
                return AutoImprint.cap() == 0 ? "" : String.valueOf(AutoImprint.cap());
            }

            @Override
            public void set(String text) {
                AutoImprint.setCap(IntField.parse(IntField.digits(text), AutoImprint.MAX_CAP));
            }
        };
    }

    static @Nullable UiNode panel(@Nullable Screen s) {
        DialogState.Shown d = AutoImprint.dialog(s);
        if (d == null) return null;
        PlanItemReader.Gear g = PlanItemReader.read(d.item());
        if (g == null) return null;
        return panel(
                AutoImprint.RUN,
                g,
                AutoImprint.target(),
                d.item().getHoverName().getString(),
                capState());
    }

    /** The panel for the item {@code g}: its lines to choose from, the cap, Start / Stop and the run's numbers. */
    static UiNode panel(ImprintRun run, PlanItemReader.Gear g, String target, String name, UiNode.FieldState cap) {
        List<UiNode> c = new ArrayList<>();
        boolean on = run.running();
        c.add(UiNode.Line.of("§7status", on ? "§aRUNNING" : run.status().isEmpty() ? "§7idle" : "§e" + run.status()));
        c.add(UiNode.Line.of("§f" + name, ""));
        c.add(UiNode.Line.of("§7Imprinted", g.imprinted() == null ? "§8none" : "§b" + StatNames.label(g.imprinted())));
        c.add(UiNode.Line.of("§7Keep this line", ""));
        if (g.lines().isEmpty()) c.add(UiNode.Line.of("§8no bonus lines", ""));
        for (String k : g.lines()) {
            boolean t = k.equals(target);
            c.add(new UiNode.Button("t:" + k, Component.literal((t ? "§a● " : "§7○ ") + StatNames.label(k))));
        }
        c.add(UiNode.Line.of("§7Gem cap (empty = none)", ""));
        c.add(new UiNode.Field("cap", cap).withHint(Component.literal("No cap")));
        c.add(UiNode.Line.of("§7Clicks", "§f" + run.clicks()));
        c.add(UiNode.Line.of("§7Spent", "§a" + String.format(Locale.ROOT, "%,d", run.spent()) + "g"));
        c.add(new UiNode.Button("run", Component.literal(on ? "§cStop" : "§aStart")));
        c.add(new UiNode.Button(
                "reset",
                Component.literal(
                        on ? "§8Reset" : OrbRunner.RESET.armedFor("imprint") ? "§cClick again to reset" : "Reset")));
        return new UiNode.Panel(Component.literal("§lAUTO-IMPRINT"), c);
    }
}
