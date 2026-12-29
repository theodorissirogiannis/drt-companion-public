package com.drtheory.companion.feature.maptools.view;

import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.api.v0.ui.UiContribution;
import com.drtheory.companion.api.v0.ui.UiInput;
import com.drtheory.companion.api.v0.ui.UiNode;
import com.drtheory.companion.api.v0.ui.UiScreenModel;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.feature.map.MapTokens;
import com.drtheory.companion.feature.map.packs.PackMeta;
import com.drtheory.companion.ui.CoreTokens;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * The small dialog an export of the map pack opens first, as a SCREEN contribution drawn by the UI host: it asks for the pack's version
 * (written into {@code pack.json}, named by the notice of whoever imports the pack). Export takes the text when it is a valid version
 * ({@link PackMeta#cleanVersion}); Cancel or Escape exports nothing. Enter in the field exports.
 */
public final class PackVersionScreen implements UiInput {

    static final Id ID = Id.of("maptools", "pack_version");

    private static final String FIELD = "version";
    private static final int KEY_ENTER = InputConstants.KEY_RETURN, KEY_KP_ENTER = InputConstants.KEY_NUMPADENTER;

    private static ModuleContext.@Nullable Ui ui;
    private static final PackVersionScreen INSTANCE = new PackVersionScreen();

    private String version = "";
    private Consumer<String> onExport = v -> {};

    /** Closes the open screen; replaced in tests. */
    Runnable closer = () -> {
        Minecraft mc = Minecraft.getInstance();
        if (mc.gui.screen() != null) mc.gui.screen().onClose();
    };

    /** Registers the screen's contribution. */
    public static void register(ModuleContext ctx) {
        ui = ctx.ui();
        ctx.ui().contribute(UiContribution.screen(ID, 0, INSTANCE::model, INSTANCE));
    }

    /**
     * Opens the dialog over {@code parent}; {@code suggestion} pre-fills the field (the version of the pack in use) and
     * {@code onExport} gets the cleaned version.
     */
    static void open(Screen parent, String suggestion, Consumer<String> onExport) {
        INSTANCE.begin(suggestion, onExport);
        Screen s = ui == null ? null : ui.screen(ID, parent);
        if (s != null) Minecraft.getInstance().gui.setScreen(s);
    }

    void begin(@Nullable String suggestion, Consumer<String> onExport) {
        this.version = suggestion == null ? "" : suggestion;
        this.onExport = onExport;
    }

    // ------------------------------------------------------------------ model

    UiScreenModel model() {
        boolean valid = PackMeta.cleanVersion(version) != null;
        List<UiNode> body = new ArrayList<>();
        body.add(line("Pack version (written into the pack)", CoreTokens.MUTED));
        body.add(new UiNode.Field(FIELD, new UiNode.FieldState() {
            @Override
            public String text() {
                return version;
            }

            @Override
            public void set(String text) {
                version = text.length() > PackMeta.MAX_VERSION ? text.substring(0, PackMeta.MAX_VERSION) : text;
            }
        }));
        body.add(
                valid
                        ? line(
                                "Letters, digits and . _ + - , up to " + PackMeta.MAX_VERSION + ".",
                                MapTokens.MUTED_GREY)
                        : line("Not a valid version.", CoreTokens.RED_SOFT));
        List<UiNode.Button> footer = List.of(
                new UiNode.Button("export", Component.literal("Export")),
                new UiNode.Button(UiScreenModel.CLOSE, Component.literal("Cancel")));
        return new UiScreenModel(
                Component.literal("Export map pack"), List.of(), null, null, new UiNode.Panel(null, body), footer);
    }

    private static UiNode line(String text, com.drtheory.companion.api.v0.ColourToken token) {
        Component c = Component.literal(text);
        return new UiNode.Line(() -> c, Component::empty, token, null);
    }

    // ------------------------------------------------------------------ input

    String version() {
        return version;
    }

    void setVersion(String v) {
        version = v;
    }

    /** Closes the dialog and hands the cleaned version to the export; nothing happens while the text is not a valid version. */
    void export() {
        String v = PackMeta.cleanVersion(version);
        if (v == null) return;
        Consumer<String> go = onExport;
        closer.run();
        go.accept(v);
    }

    @Override
    public boolean click(String key, double x, double y, int button) {
        if (!"export".equals(key)) return false;
        export();
        return true;
    }

    @Override
    public boolean key(String key, int keyCode, int modifiers) {
        if (FIELD.equals(key) && (keyCode == KEY_ENTER || keyCode == KEY_KP_ENTER)) {
            export();
            return true;
        }
        return false;
    }
}
