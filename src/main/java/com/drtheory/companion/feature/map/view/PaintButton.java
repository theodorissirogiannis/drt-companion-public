package com.drtheory.companion.feature.map.view;

import com.drtheory.companion.feature.map.model.MapFrame;
import java.util.function.Function;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

/**
 * The Paint regions button (a normal button), at the map's top right directly above the Waypoints panel; shown only while
 * the tool is enabled in the settings.
 */
final class PaintButton {

    private final MapRegionPaint paint;
    private Button button;

    PaintButton(MapRegionPaint paint) {
        this.paint = paint;
    }

    /** Where the waypoints panel starts below the map's top edge before the Paint button pushes it down (it clears the zoom readout). */
    static int waypointsTop() {
        return MapTools.showSources() ? 30 : 18;
    }

    private String label() {
        return paint.on() ? "§aPaint regions" : "Paint regions";
    }

    private static PaintButtonLayout.Place place(MapFrame f) {
        return PaintButtonLayout.place(f.vx(), f.vy(), f.vw(), waypointsTop(), MapWaypointsPanel.WIDTH);
    }

    /** Builds the button and adds it through {@code add}; {@code onToggle} runs after the tool toggled. */
    void create(MapFrame f, Function<Button, Button> add, Runnable onToggle) {
        PaintButtonLayout.Place pb = place(f);
        button = add.apply(Button.builder(Component.literal(label()), b -> {
                    paint.toggle();
                    onToggle.run();
                })
                .bounds(pb.x(), pb.y(), pb.w(), PaintButtonLayout.H)
                .build());
    }

    boolean clicked(double x, double y) {
        return button != null && button.visible && button.isMouseOver(x, y);
    }

    /** Follows the layout and the settings each frame. */
    void sync(MapFrame f) {
        if (button == null) return;
        PaintButtonLayout.Place pb = place(f);
        button.visible = MapRegionPaint.enabled();
        button.setX(pb.x());
        button.setY(pb.y());
        button.setMessage(Component.literal(label()));
    }
}
