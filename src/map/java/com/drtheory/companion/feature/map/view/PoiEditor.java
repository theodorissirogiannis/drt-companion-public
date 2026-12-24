package com.drtheory.companion.feature.map.view;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.api.v0.ui.UiContribution;
import com.drtheory.companion.api.v0.ui.UiInput;
import com.drtheory.companion.api.v0.ui.UiNode;
import com.drtheory.companion.api.v0.ui.UiScreenModel;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.feature.map.MapTokens;
import com.drtheory.companion.feature.map.obs.NoteWrap;
import com.drtheory.companion.feature.map.obs.Poi;
import com.drtheory.companion.feature.map.obs.Pois;
import com.drtheory.companion.ui.CoreTokens;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * The small dialog over the map to add a point of interest (name and note) or edit / delete one (delete asks again first), as a
 * SCREEN contribution drawn by the UI host. The map calls {@link #open}, which fills the editor and shows the screen; closing it
 * returns to the map. Enter in a field saves.
 */
public final class PoiEditor implements UiInput {

    static final Id ID = Id.of("map", "poi");

    private static final int NAME_MAX = 40,
            NOTE_LINES = 7,
            KEY_ENTER = InputConstants.KEY_RETURN,
            KEY_KP_ENTER = InputConstants.KEY_NUMPADENTER;
    private static final String NAME_KEY = "poi_name", NOTE_KEY = "poi_note";

    private static ModuleContext.@Nullable Ui ui;
    private static final PoiEditor INSTANCE = new PoiEditor();

    private String world = "";
    private @Nullable Poi existing; // null = a new point
    private int bx, by, bz;
    private String name = "", note = "";
    private boolean confirm;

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

    /** Opens the dialog for a new point at the block (x, y, z), returning to {@code parent} when it closes. */
    static void open(Screen parent, String world, int x, int y, int z) {
        INSTANCE.begin(world, null, x, y, z);
        show(parent);
    }

    /** Opens the dialog to edit or delete {@code poi}. */
    static void open(Screen parent, String world, Poi poi) {
        INSTANCE.begin(world, poi, poi.x(), poi.y(), poi.z());
        show(parent);
    }

    private static void show(Screen parent) {
        Screen s = ui == null ? null : ui.screen(ID, parent);
        if (s != null) Minecraft.getInstance().gui.setScreen(s);
    }

    void begin(String world, @Nullable Poi poi, int x, int y, int z) {
        this.world = world;
        this.existing = poi;
        this.bx = x;
        this.by = y;
        this.bz = z;
        this.name = poi == null ? "" : poi.name();
        this.note = poi == null ? "" : poi.note();
        this.confirm = false;
    }

    // ------------------------------------------------------------------ model

    UiScreenModel model() {
        Component title = Component.literal(existing == null ? "Add point of interest" : "Edit point of interest");
        List<UiNode> body = new ArrayList<>();
        body.add(line("Name", CoreTokens.MUTED));
        body.add(new UiNode.Field(NAME_KEY, state(NAME_MAX, () -> name, s -> name = s)));
        body.add(line("Note (optional)", CoreTokens.MUTED));
        body.add(new UiNode.Field(NOTE_KEY, state(Poi.MAX_NOTE, () -> note, s -> note = s)));
        body.add(new UiNode.Canvas("note", UiNode.Canvas.FILL, NOTE_LINES * 10 + 4, (p, w, h, pt) -> noteLines(p, w)));
        body.add(line(bx + ", " + by + ", " + bz, CoreTokens.FAINT));
        List<UiNode.Button> footer = new ArrayList<>();
        footer.add(new UiNode.Button("save", Component.literal("Save")));
        footer.add(new UiNode.Button(UiScreenModel.CLOSE, Component.literal("Cancel")));
        if (existing != null)
            footer.add(new UiNode.Button("delete", Component.literal(confirm ? "Really delete?" : "Delete")));
        return new UiScreenModel(title, List.of(), null, null, new UiNode.Panel(null, body), footer);
    }

    /** The whole note wrapped, live while typing (the field itself scrolls sideways), with its length at the right. */
    private void noteLines(Painter p, int w) {
        List<String> lines = NoteWrap.wrap(note, w - 20, s -> p.width(Component.literal(s)));
        for (int i = 0; i < Math.min(lines.size(), NOTE_LINES); i++) {
            String t = i == NOTE_LINES - 1 && lines.size() > NOTE_LINES ? lines.get(i) + "…" : lines.get(i);
            p.text(Component.literal(t), 2, 2 + i * 10, CoreTokens.TEXT);
        }
        if (!note.isEmpty()) {
            String count = note.length() + "/" + Poi.MAX_NOTE;
            p.text(Component.literal(count), w - 2 - p.width(Component.literal(count)), 2, MapTokens.MUTED_GREY);
        }
    }

    private static UiNode.FieldState state(
            int max, java.util.function.Supplier<String> get, java.util.function.Consumer<String> set) {
        return new UiNode.FieldState() {
            @Override
            public String text() {
                return get.get();
            }

            @Override
            public void set(String text) {
                set.accept(text.length() > max ? text.substring(0, max) : text);
            }
        };
    }

    private static UiNode line(String text, ColourToken token) {
        Component c = Component.literal(text);
        return new UiNode.Line(() -> c, Component::empty, token, null);
    }

    // ------------------------------------------------------------------ input

    String name() {
        return name;
    }

    void setName(String s) {
        name = s;
    }

    void setNote(String s) {
        note = s;
    }

    boolean confirming() {
        return confirm;
    }

    /** Stores the point (a new one, or the edited one) and closes. */
    void save() {
        Poi old = existing;
        if (old == null) Pois.add(world, Poi.create(name, note, bx, by, bz, System.currentTimeMillis()));
        else Pois.replace(world, old.withText(name, note));
        closer.run();
    }

    /** The first click asks again; the second removes the point and closes. */
    void delete() {
        Poi old = existing;
        if (old == null) return;
        if (!confirm) {
            confirm = true;
            return;
        }
        Pois.remove(world, old);
        closer.run();
    }

    @Override
    public boolean click(String key, double x, double y, int button) {
        if (!"delete".equals(key)) confirm = false; // any other click on the dialog cancels the question
        switch (key) {
            case "save" -> save();
            case "delete" -> delete();
            default -> {
                return false;
            }
        }
        return true;
    }

    @Override
    public boolean key(String key, int keyCode, int modifiers) {
        if ((NAME_KEY.equals(key) || NOTE_KEY.equals(key)) && (keyCode == KEY_ENTER || keyCode == KEY_KP_ENTER)) {
            save();
            return true;
        }
        return false;
    }
}
