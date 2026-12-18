package com.drtheory.companion.feature.map.view;

import com.drtheory.companion.feature.map.obs.NoteWrap;
import com.drtheory.companion.feature.map.obs.Poi;
import com.drtheory.companion.feature.map.obs.Pois;
import com.drtheory.companion.ui.TextField;
import com.drtheory.companion.ui.Theme;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * The small dialog over the map to add a point of interest (name and note) or edit / delete one (delete asks again first). Closing it
 * returns to the map. Fields are the mod's hand-driven {@link TextField}s, so this screen forwards their clicks and keys.
 */
final class PoiScreen extends Screen {

    private static final int W = 260, H = 186, NOTE_LINES = 7;

    private final Screen parent;
    private final String world;
    private final Poi existing; // null = a new point
    private final int bx, by, bz;
    private TextField name, note;
    private Button delete;
    private boolean confirm;
    private int x0, y0;

    /** A new point at the block (bx, by, bz). */
    PoiScreen(Screen parent, String world, int bx, int by, int bz) {
        this(parent, world, null, bx, by, bz);
    }

    /** Edit / delete {@code poi}. */
    PoiScreen(Screen parent, String world, Poi poi) {
        this(parent, world, poi, poi.x(), poi.y(), poi.z());
    }

    private PoiScreen(Screen parent, String world, Poi poi, int bx, int by, int bz) {
        super(Component.literal(poi == null ? "Add point of interest" : "Edit point of interest"));
        this.parent = parent;
        this.world = world;
        this.existing = poi;
        this.bx = bx;
        this.by = by;
        this.bz = bz;
    }

    @Override
    protected void init() {
        x0 = (width - W) / 2;
        y0 = (height - H) / 2;
        name = new TextField(font, 40, "Name", s -> {});
        note = new TextField(font, Poi.MAX_NOTE, "Note (optional)", s -> {});
        if (existing != null) {
            name.setValue(existing.name());
            note.setValue(existing.note());
        }
        name.place(x0 + 8, y0 + 32, W - 16, 14, true);
        note.place(x0 + 8, y0 + 62, W - 16, 14, true);
        int by2 = y0 + H - 24;
        addRenderableWidget(Button.builder(Component.literal("Save"), b -> save())
                .bounds(x0 + 8, by2, 70, 18)
                .build());
        addRenderableWidget(Button.builder(Component.literal("Cancel"), b -> onClose())
                .bounds(x0 + 84, by2, 70, 18)
                .build());
        if (existing != null) {
            delete = addRenderableWidget(Button.builder(Component.literal("Delete"), b -> deleteClicked())
                    .bounds(x0 + W - 78, by2, 70, 18)
                    .build());
        }
    }

    private void save() {
        if (existing == null)
            Pois.add(world, Poi.create(name.value(), note.value(), bx, by, bz, System.currentTimeMillis()));
        else Pois.replace(world, existing.withText(name.value(), note.value()));
        onClose();
    }

    private void deleteClicked() {
        if (!confirm) { // asks once more; any other click on the dialog cancels the question
            confirm = true;
            delete.setMessage(Component.literal("Really delete?"));
            return;
        }
        Pois.remove(world, existing);
        onClose();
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
        if (confirm
                && delete != null
                && !(e.x() >= delete.getX()
                        && e.x() < delete.getX() + delete.getWidth()
                        && e.y() >= delete.getY()
                        && e.y() < delete.getY() + delete.getHeight())) {
            confirm = false;
            delete.setMessage(Component.literal("Delete"));
        }
        boolean a = name.click(e), b = note.click(e);
        if (a || b) return true;
        return super.mouseClicked(e, doubleClick);
    }

    @Override
    public boolean keyPressed(KeyEvent e) {
        if (e.key() == InputConstants.KEY_RETURN || e.key() == InputConstants.KEY_NUMPADENTER) {
            save();
            return true;
        } // before the fields: they swallow every key
        if (name.key(e) || note.key(e)) return true;
        return super.keyPressed(e); // Escape closes
    }

    @Override
    public boolean charTyped(CharacterEvent e) {
        return name.chr(e) || note.chr(e) || super.charTyped(e);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float pt) {
        g.fill(0, 0, width, height, 0x80000000);
        g.fill(x0 - 1, y0 - 1, x0 + W + 1, y0 + H + 1, Theme.ACCENT);
        g.fill(x0, y0, x0 + W, y0 + H, 0xFF141923);
        g.text(font, getTitle().getString(), x0 + 8, y0 + 8, 0xFFFBBF24, false);
        g.text(font, "Name", x0 + 8, y0 + 22, Theme.MUTED, false);
        g.text(font, "Note", x0 + 8, y0 + 52, Theme.MUTED, false);
        g.text(
                font,
                bx + ", " + by + ", " + bz,
                x0 + W - 8 - font.width(bx + ", " + by + ", " + bz),
                y0 + 8,
                Theme.MUTED,
                false);
        name.render(g, mx, my);
        note.render(g, mx, my);
        // The whole note wrapped, live while typing (the field itself scrolls sideways).
        List<String> lines = NoteWrap.wrap(note.value(), W - 20, font::width);
        int ly = y0 + 82;
        for (int i = 0; i < Math.min(lines.size(), NOTE_LINES); i++) {
            String t = i == NOTE_LINES - 1 && lines.size() > NOTE_LINES ? lines.get(i) + "…" : lines.get(i);
            g.text(font, t, x0 + 10, ly + i * 10, Theme.TEXT, false);
        }
        if (!note.value().isEmpty())
            g.text(
                    font,
                    note.value().length() + "/" + Poi.MAX_NOTE,
                    x0 + W - 8 - font.width(note.value().length() + "/" + Poi.MAX_NOTE),
                    y0 + 52,
                    0xFF6B7280,
                    false);
        super.extractRenderState(g, mx, my, pt);
    }
}
