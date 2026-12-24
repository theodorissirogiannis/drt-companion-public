package com.drtheory.companion.app.menu;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.core.config.CompanionConfig;
import com.drtheory.companion.core.io.Lang;
import com.drtheory.companion.platform.ModVersion;
import com.drtheory.companion.platform.input.KeyBindings;
import com.drtheory.companion.ui.CoreTokens;
import com.drtheory.companion.ui.MainTabs;
import com.drtheory.companion.ui.MenuButtons;
import com.drtheory.companion.ui.ModText;
import com.drtheory.companion.ui.ScaledText;
import com.drtheory.companion.ui.ScrollBar;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * The Welcome tab: what DRT Companion is, where things are and what each module does ({@link WelcomeText}, scrollable). Shown a few
 * seconds after joining a world, once per game launch (the Changelog tab instead, once per new mod version), until "Don't show again" is ticked (config ui.hideWelcome). Reopen it from
 * the DRT window's Welcome tab.
 */
public class GuiWelcome extends Screen implements com.drtheory.companion.ui.MenuPage {

    private static final ColourToken BG = CoreTokens.POPUP;

    private static boolean shownThisLaunch = false;
    private static int joinTicks = 0;

    /** What opens ~3 s after joining: the changelog once per new mod version, else the welcome page. */
    enum Show {
        CHANGELOG,
        WELCOME,
        NONE
    }

    /**
     * The changelog opens once for each version the player has not seen yet (config ui.changelogSeen). A new install (the
     * config was created this launch) gets the welcome page instead, and its version counts as seen.
     */
    static Show decide(@Nullable String seenVersion, String version, boolean newInstall, boolean hideWelcome) {
        if (!version.equals(seenVersion) && !newInstall) return Show.CHANGELOG;
        return hideWelcome ? Show.NONE : Show.WELCOME;
    }

    /**
     * What the menu key opens: the changelog of a version whose changelog was not shown yet, the welcome page of a version whose
     * welcome page was not shown yet, else Runs ({@code NONE}).
     */
    static Show menuStart(@Nullable String changelogSeen, @Nullable String welcomeSeen, String version) {
        if (!version.equals(changelogSeen)) return Show.CHANGELOG;
        return version.equals(welcomeSeen) ? Show.NONE : Show.WELCOME;
    }

    /** Marks this version's changelog and welcome page as seen (config ui.changelogSeen, ui.welcomeSeen). */
    private static void markSeen() {
        String version = ModVersion.VERSION;
        if (!version.equals(CompanionConfig.peekString("ui", "changelogSeen")))
            CompanionConfig.setString("ui", "changelogSeen", version);
        if (!version.equals(CompanionConfig.peekString("ui", "welcomeSeen")))
            CompanionConfig.setString("ui", "welcomeSeen", version);
    }

    /** The mod menu key: Welcome or the new changelog until they were seen, then the Runs tab. */
    public static void openMenu(Minecraft mc) {
        Show show = menuStart(
                CompanionConfig.peekString("ui", "changelogSeen"),
                CompanionConfig.peekString("ui", "welcomeSeen"),
                ModVersion.VERSION);
        markSeen();
        net.minecraft.client.gui.screens.Screen s = switch (show) {
            case CHANGELOG -> new GuiChangelog(null);
            case WELCOME -> new GuiWelcome(null);
            case NONE -> MainTabs.screen("runs");
        };
        mc.gui.setScreen(s == null ? new GuiWelcome(null) : s);
    }

    /** Client tick: open once per launch, ~3 s after the player is in a world with no other screen open. */
    public static void tick(Minecraft mc) {
        if (shownThisLaunch || mc.player == null) {
            joinTicks = 0;
            return;
        }
        if (++joinTicks < 60 || mc.gui.screen() != null) return;
        shownThisLaunch = true;
        String version = ModVersion.VERSION;
        Show show = decide(
                CompanionConfig.peekString("ui", "changelogSeen"),
                version,
                CompanionConfig.createdThisLaunch(),
                CompanionConfig.getBool("ui", "hideWelcome", false));
        markSeen(); // a player who ticked Lang.get("drtcompanion.welcomeScreen.donTShowAgain") has seen it: the menu
        // key then goes to Runs
        if (show == Show.CHANGELOG) mc.gui.setScreen(new GuiChangelog(null));
        else if (show == Show.WELCOME) mc.gui.setScreen(new GuiWelcome(null));
    }

    private final Screen parent;
    private boolean dontShow;
    private int px, py, pw, ph, boxX, boxY;

    public GuiWelcome(Screen parent) {
        super(Component.literal(Lang.get("drtcompanion.welcomeScreen.welcomeToDrtCompanion")));
        this.parent = com.drtheory.companion.ui.MenuPage.resolve(parent);
        this.dontShow = CompanionConfig.getBool("ui", "hideWelcome", false);
    }

    private List<String> body() {
        return WelcomeText.lines(new WelcomeText.Keys(
                key(KeyBindings.runHistory()),
                key(KeyBindings.run()),
                key(KeyBindings.toggleHud()),
                key(KeyBindings.dump()),
                key(KeyBindings.openMap())));
    }

    /** The body wrapped to the pane, rebuilt when the pane width changes. */
    private List<String> wrapped;

    private int wrappedFor = -1, scroll;
    private final ScrollBar bar = new ScrollBar();

    private List<String> wrapped(int wrapW) {
        if (wrapped == null || wrappedFor != wrapW) {
            wrapped = new ArrayList<>();
            for (String raw : body()) {
                if (raw.isEmpty()) {
                    wrapped.add("");
                    continue;
                }
                wrapped.addAll(ScaledText.wrap(font, raw, wrapW));
            }
            wrappedFor = wrapW;
        }
        return wrapped;
    }

    private static String key(KeyMapping m) {
        return m == null ? "?" : m.getTranslatedKeyMessage().getString();
    }

    @Override
    protected void init() {
        pw = Math.min(width - 20, 600);
        ph = Math.min(height - 20, 340);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        boxX = px + 10;
        boxY = py + ph - 22;
        MenuButtons.add(this, px, py, pw, this::addRenderableWidget);
        addRenderableWidget(
                Button.builder(Component.literal(Lang.get("drtcompanion.welcomeScreen.letSGo")), b -> onClose())
                        .bounds(px + pw - 88, py + ph - 26, 80, 18)
                        .build());
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public Screen origin() {
        return parent;
    }

    @Override
    public void onClose() {
        CompanionConfig.setBool("ui", "hideWelcome", dontShow);
        minecraft.gui.setScreen(parent);
    }

    @Override
    public boolean keyPressed(KeyEvent e) {
        if (KeyBindings.runHistory() != null && KeyBindings.runHistory().matches(e)) {
            onClose();
            return true;
        }
        return super.keyPressed(e);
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
        if (super.mouseClicked(e, doubleClick)) return true;
        if (MainTabs.click(minecraft, font, px, py, pw, e.x(), e.y(), "welcome")) return true;
        if (e.x() >= boxX && e.x() <= boxX + 120 && e.y() >= boxY - 1 && e.y() <= boxY + 10) {
            dontShow = !dontShow;
            return true;
        }
        return false;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float pt) {
        bar.hide();
        g.fill(px, py, px + pw, py + ph, BG.argb());
        g.fill(px, py, px + 2, py + ph, CoreTokens.ACCENT.argb());
        MainTabs.draw(g, font, px, py, pw, "welcome", mx, my);
        String ver = "§8v" + ModVersion.VERSION;
        ModText.text(g, font, ver, px + pw - 96 - font.width(ver), py + ph - 21, CoreTokens.FAINT.argb(), false);
        g.fill(px + 6, py + 22, px + pw - 6, py + ph - 32, CoreTokens.PANE.argb()); // scrolls with the wheel
        int top = py + 25, bottom = py + ph - 34, wrapW = (int) ((pw - 32) / ScaledText.TEXT), lineH = 9, gapH = 4;
        List<String> lines = wrapped(wrapW);
        int total = 0;
        for (String l : lines) total += l.isEmpty() ? gapH : lineH;
        int viewH = bottom - top - 2;
        scroll = Math.max(0, Math.min(scroll, Math.max(0, total - viewH)));
        g.enableScissor(px + 6, top, px + pw - 6, bottom);
        int y = top + 3 - scroll;
        for (String l : lines) {
            if (l.isEmpty()) {
                y += gapH;
                continue;
            }
            if (y + lineH >= top && y <= bottom)
                ScaledText.text(g, font, l, px + 12, y, CoreTokens.VALUE.argb(), false);
            y += lineH;
        }
        g.disableScissor();
        bar.update(px + pw - 6 - ScrollBar.W - 1, top + 1, viewH, total, viewH, scroll);
        bar.draw(g, mx, my);
        if (bar.shown())
            ScaledText.text(
                    g,
                    font,
                    Lang.get("drtcompanion.welcomeScreen.scrollForMore"),
                    px + 130,
                    py + ph - 21,
                    CoreTokens.FAINT.argb(),
                    false);
        boolean hover = mx >= boxX && mx <= boxX + 120 && my >= boxY - 1 && my <= boxY + 10;
        g.fill(boxX, boxY, boxX + 9, boxY + 9, hover ? CoreTokens.CHECK_HOVER.argb() : CoreTokens.MUTED.argb());
        g.fill(boxX + 1, boxY + 1, boxX + 8, boxY + 8, CoreTokens.FIELD.argb());
        if (dontShow) g.fill(boxX + 2, boxY + 2, boxX + 7, boxY + 7, CoreTokens.ON.argb());
        ModText.text(
                g,
                font,
                Lang.get("drtcompanion.welcomeScreen.donTShowAgain"),
                boxX + 14,
                boxY + 1,
                CoreTokens.VALUE.argb(),
                false);
        super.extractRenderState(g, mx, my, pt);
    }
}
