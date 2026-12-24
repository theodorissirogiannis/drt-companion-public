package com.drtheory.companion.app.menu;

import com.drtheory.companion.core.diag.BugReport;
import com.drtheory.companion.core.io.Lang;
import com.drtheory.companion.ui.CoreTokens;
import com.drtheory.companion.ui.ModText;
import com.drtheory.companion.ui.ScaledText;
import com.drtheory.companion.ui.ScrollBar;
import com.mojang.blaze3d.platform.InputConstants;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * The bug-report preview: a scrollable view of exactly what the zip will hold (already scrubbed), an "include chat" toggle (off),
 * Save (writes the zip and shows its path) and Copy summary. Nothing is uploaded.
 */
public class GuiBugReport extends Screen implements com.drtheory.companion.ui.MenuPage {

    private final Screen parent;
    private final Screen origin;
    private boolean includeChat;
    private BugReport.@Nullable Bundle bundle;
    private @Nullable String status;
    private List<String> wrapped = List.of();
    private int wrappedFor = -1, scroll;
    private Button chatButton;
    private final ScrollBar bar = new ScrollBar();
    private int px, py, pw, ph;

    public GuiBugReport(Screen parent) {
        super(Component.literal(Lang.get("drtcompanion.diag.title")));
        this.parent = parent;
        this.origin = com.drtheory.companion.ui.MenuPage.resolve(parent);
        this.bundle = BugReports.build(false);
    }

    private void rebuild() {
        bundle = BugReports.build(includeChat);
        wrappedFor = -1;
        scroll = 0;
        chatButton.setMessage(Component.literal(chatLabel()));
    }

    private String chatLabel() {
        return Lang.get("drtcompanion.diag.includeChat") + ": "
                + Lang.get(includeChat ? "drtcompanion.diag.on" : "drtcompanion.diag.off.short");
    }

    private List<String> wrapped(int wrapW) {
        if (wrappedFor != wrapW) {
            List<String> out = new ArrayList<>();
            String text = bundle == null ? Lang.get("drtcompanion.diag.off") : bundle.preview();
            for (String raw : text.split("\n", -1)) {
                if (raw.isEmpty()) {
                    out.add("");
                    continue;
                }
                out.addAll(ScaledText.wrap(font, raw, wrapW));
            }
            wrapped = out;
            wrappedFor = wrapW;
        }
        return wrapped;
    }

    @Override
    protected void init() {
        pw = Math.min(width - 20, 600);
        ph = Math.min(height - 20, 340);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        int y = py + ph - 26;
        chatButton = addRenderableWidget(Button.builder(Component.literal(chatLabel()), b -> {
                    includeChat = !includeChat;
                    rebuild();
                })
                .bounds(px + 8, y, 130, 18)
                .build());
        Button save = addRenderableWidget(Button.builder(Component.literal(Lang.get("drtcompanion.diag.save")), b -> {
                    if (bundle == null) return;
                    Path p = BugReports.save(bundle);
                    status = p == null
                            ? Lang.get("drtcompanion.diag.saveFailed")
                            : Lang.get("drtcompanion.diag.saved", p.toString());
                })
                .bounds(px + 144, y, 70, 18)
                .build());
        Button copy = addRenderableWidget(
                Button.builder(Component.literal(Lang.get("drtcompanion.diag.copy")), b -> BugReports.copySummary())
                        .bounds(px + 220, y, 100, 18)
                        .build());
        save.active = bundle != null;
        copy.active = bundle != null;
        addRenderableWidget(Button.builder(
                        Component.literal(Lang.get("drtcompanion.diag.back")), b -> minecraft.gui.setScreen(parent))
                .bounds(px + pw - 88, y, 80, 18)
                .build());
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public Screen origin() {
        return origin;
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(origin);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        int v = bar.drag(e.y());
        if (v >= 0) {
            scroll = v;
            return true;
        }
        return super.mouseDragged(e, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent e) {
        bar.release();
        return super.mouseReleased(e);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        scroll = Math.max(0, scroll + (sy > 0 ? -18 : 18));
        return true;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
        if (e.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            int v = bar.press(e.x(), e.y());
            if (v >= 0) {
                scroll = v;
                return true;
            }
        }
        return super.mouseClicked(e, doubleClick);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float pt) {
        bar.hide();
        g.fill(px, py, px + pw, py + ph, CoreTokens.POPUP.argb());
        g.fill(px, py, px + 2, py + ph, CoreTokens.ACCENT.argb());
        ModText.text(
                g, font, "§l" + Lang.get("drtcompanion.diag.title"), px + 12, py + 8, CoreTokens.VALUE.argb(), false);
        ScaledText.text(g, font, Lang.get("drtcompanion.diag.hint"), px + 12, py + 20, CoreTokens.FAINT.argb(), false);
        int top = py + 32, bottom = py + ph - 46, wrapW = (int) ((pw - 32) / ScaledText.TEXT), lineH = 9, gapH = 4;
        g.fill(px + 6, top, px + pw - 6, bottom, CoreTokens.PANE.argb());
        List<String> rows = wrapped(wrapW);
        int total = 0;
        for (String l : rows) total += l.isEmpty() ? gapH : lineH;
        int viewH = bottom - top - 2;
        scroll = Math.max(0, Math.min(scroll, Math.max(0, total + 6 - viewH)));
        g.enableScissor(px + 6, top, px + pw - 6, bottom);
        int y = top + 3 - scroll;
        for (String l : rows) {
            if (l.isEmpty()) {
                y += gapH;
                continue;
            }
            if (y + lineH >= top && y <= bottom)
                ScaledText.text(g, font, l, px + 12, y, CoreTokens.VALUE.argb(), false);
            y += lineH;
        }
        g.disableScissor();
        bar.update(px + pw - 6 - ScrollBar.W - 1, top + 1, viewH, total + 6, viewH, scroll);
        bar.draw(g, mx, my);
        if (status != null) ScaledText.text(g, font, status, px + 12, py + ph - 40, CoreTokens.VALUE.argb(), false);
        super.extractRenderState(g, mx, my, pt);
    }
}
