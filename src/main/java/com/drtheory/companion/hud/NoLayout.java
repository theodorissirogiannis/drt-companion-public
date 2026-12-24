package com.drtheory.companion.hud;

import com.drtheory.companion.api.v0.ui.UiLayout;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** The layout while no UI host is bound: defaults, nothing stored (the chat elements are hidden then; see ChatPlace). */
final class NoLayout implements UiLayout {
    @Override
    public int dx(String id) {
        return 0;
    }

    @Override
    public int dy(String id) {
        return 0;
    }

    @Override
    public int pct(String id) {
        return 100;
    }

    @Override
    public int mode(String id) {
        return ALWAYS;
    }

    @Override
    public void move(String id, int dx, int dy, boolean persist) {}

    @Override
    public void resize(String id, int pct) {}

    @Override
    public void setMode(String id, int mode) {}

    @Override
    public void reportBounds(String id, int x, int y, int w, int h) {}

    @Override
    public int @Nullable [] bounds(String id) {
        return null;
    }

    @Override
    public List<String> ids() {
        return List.of();
    }

    @Override
    public int @Nullable [] screenRect(String id, int guiWidth, int guiHeight) {
        return null;
    }

    @Override
    public boolean editing() {
        return false;
    }

    @Override
    public void setEditing(boolean on) {}

    @Override
    public void settle(String id, int guiWidth, int guiHeight) {}
}
