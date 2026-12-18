package com.drtheory.companion.feature.map.view;

import com.drtheory.companion.feature.map.PackMeta;
import com.drtheory.companion.ui.TextField;
import com.drtheory.companion.ui.Theme;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * The small dialog an export of the map pack opens first: it asks for the pack's version (written into {@code pack.json}, named by the
 * notice of whoever imports the pack). Export takes the text when it is a valid version ({@link PackMeta#cleanVersion}); Cancel or Escape
 * exports nothing. The field is the mod's hand-driven {@link TextField}, so this screen forwards its clicks and keys.
 */
final class PackVersionScreen extends Screen {

    private static final int W = 260, H = 96;

    private final Screen parent;
    private final String suggestion;
    private final Consumer<String> onExport;
    private TextField version;
    private Button export;
    private int x0, y0;

    /** {@code suggestion} pre-fills the field (the version of the pack in use); {@code onExport} gets the cleaned version. */
    PackVersionScreen(Screen parent, String suggestion, Consumer<String> onExport) {
        super(Component.literal("Export map pack"));
        this.parent = parent;
        this.suggestion = suggestion == null ? "" : suggestion;
        this.onExport = onExport;
    }

    @Override
    protected void init() {
        x0 = (width - W) / 2;
        y0 = (height - H) / 2;
        version = new TextField(font, PackMeta.MAX_VERSION, "Version, e.g. 1.2", s -> {});
        version.setValue(suggestion);
        version.place(x0 + 8, y0 + 34, W - 16, 14, true);
        int by = y0 + H - 24;
        export = addRenderableWidget(Button.builder(Component.literal("Export"), b -> export())
                .bounds(x0 + 8, by, 70, 18)
                .build());
        addRenderableWidget(Button.builder(Component.literal("Cancel"), b -> onClose())
                .bounds(x0 + 84, by, 70, 18)
                .build());
    }

    private void export() {
        String v = PackMeta.cleanVersion(version.value());
        if (v == null) return;
        minecraft.gui.setScreen(parent);
        onExport.accept(v);
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
        if (version.click(e)) return true;
        return super.mouseClicked(e, doubleClick);
    }

    @Override
    public boolean keyPressed(KeyEvent e) {
        if (e.key() == InputConstants.KEY_RETURN || e.key() == InputConstants.KEY_NUMPADENTER) {
            export();
            return true;
        } // before the field: it swallows every key
        if (version.key(e)) return true;
        return super.keyPressed(e); // Escape closes
    }

    @Override
    public boolean charTyped(CharacterEvent e) {
        return version.chr(e) || super.charTyped(e);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float pt) {
        boolean valid = PackMeta.cleanVersion(version.value()) != null;
        export.active = valid;
        g.fill(0, 0, width, height, 0x80000000);
        g.fill(x0 - 1, y0 - 1, x0 + W + 1, y0 + H + 1, Theme.ACCENT);
        g.fill(x0, y0, x0 + W, y0 + H, 0xFF141923);
        g.text(font, getTitle().getString(), x0 + 8, y0 + 8, 0xFFFBBF24, false);
        g.text(font, "Pack version (written into the pack)", x0 + 8, y0 + 22, Theme.MUTED, false);
        version.render(g, mx, my);
        g.text(
                font,
                valid ? "Letters, digits and . _ + - , up to " + PackMeta.MAX_VERSION + "." : "Not a valid version.",
                x0 + 8,
                y0 + 52,
                valid ? 0xFF6B7280 : 0xFFF87171,
                false);
        super.extractRenderState(g, mx, my, pt);
    }
}
