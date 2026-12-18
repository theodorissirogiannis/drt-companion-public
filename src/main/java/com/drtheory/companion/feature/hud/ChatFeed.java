package com.drtheory.companion.feature.hud;

import com.drtheory.companion.core.chat.ChatLimits;
import com.drtheory.companion.core.chat.ChatStamp;
import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.ui.Theme;
import java.time.ZoneId;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.world.item.ItemStack;

/**
 * Dedicated chat sections in the bottom-right corner: "DRT" (the mod's own lines) and "EXP" (DR's EXP gain / EXP
 * penalty lines, hidden from the main chat but still parsed). DRT lines show for 10 s and fade like vanilla chat; EXP
 * only appears with the chat open. With the chat open both show their history and scroll with the wheel while hovered.
 */
public final class ChatFeed {

    public enum Channel {
        DRT("DRT", Theme.ACCENT),
        DMG("DMG", 0xFFEF4444),
        EXP("EXP", 0xFFFFAA00),
        GUILD("GUILD", 0xFF22D3EE);
        final String title;
        final int accent;
        final ArrayDeque<Line> lines = new ArrayDeque<>();
        int scroll = 0;
        int x, y, w, h; // last drawn bounds (scroll hit test)

        Channel(String title, int accent) {
            this.title = title;
            this.accent = accent;
        }

        String posId() {
            return this == DRT ? "drtChat" : this == DMG ? "dmgChat" : this == EXP ? "expChat" : "guildChat";
        }
    }

    private static final class Line {
        String text;
        final long t;
        /** Item shown on hover (chat open), or null. */
        final ItemStack item;
        /** Clean item name of a drop announcement, so the later pickup can tick it instead of adding a line. */
        final String dropKey;

        boolean pickedUp;
        /** When the line happened (epoch ms) for its timestamp; negative = no timestamp (a divider). */
        final long stamp;

        private String prefix;
        private boolean prefixSeconds;

        Line(String text, long t, ItemStack item, String dropKey, long stamp) {
            this.text = text;
            this.t = t;
            this.item = item;
            this.dropKey = dropKey;
            this.stamp = stamp;
        }

        /** The text as drawn: the grey time in front when the timestamps are on. */
        String shown(boolean stamps, boolean seconds) {
            if (!stamps || stamp < 0) return text;
            if (prefix == null || prefixSeconds != seconds) {
                prefix = ChatStamp.prefix(stamp, seconds, ZONE);
                prefixSeconds = seconds;
            }
            return prefix + text;
        }
    }

    private static final ZoneId ZONE = ZoneId.systemDefault();

    /** Rows drawn this frame that carry an item: {x, y, w, h} → stack (hover hit test from the chat screen). */
    private static final List<Object[]> HOVER_ROWS = new ArrayList<>();

    private static final int SHOW_IDLE = 6, SHOW_OPEN = 14, FADE_MS = 10000;
    private static final float TXT = 0.8F;
    private static final int LINE_H = 8, PANEL_W = 170;

    /**
     * A picked-up item that was announced as a drop in the last 2 minutes: tick that DRT line ("✔") instead of adding
     * a pickup line. Returns false when there was no such announcement.
     */
    public static boolean markPickedUp(String cleanName) {
        long now = System.currentTimeMillis();
        Iterator<Line> it = Channel.DRT.lines.descendingIterator();
        while (it.hasNext()) {
            Line l = it.next();
            if (now - l.t > 120000L) break;
            if (!l.pickedUp && l.dropKey != null && l.dropKey.equals(cleanName)) {
                l.pickedUp = true;
                l.text = l.text + " \u00a7a\u2714";
                return true;
            }
        }
        return false;
    }

    /** Chat screen after-extract: item tooltip for the DRT / EXP row under the mouse. */
    public static void tooltip(GuiGraphicsExtractor g, Font font, int mx, int my) {
        for (Object[] r : HOVER_ROWS) {
            int[] b = (int[]) r[0];
            // Rows are stored in the section's own coordinates; undo its Move HUD offset / scale for the mouse.
            HudPos.El el = HudPos.get((String) r[2]);
            double lx = el == null ? mx : el.unX(mx), ly = el == null ? my : el.unY(my);
            if (lx >= b[0] && lx < b[0] + b[2] && ly >= b[1] && ly < b[1] + b[3]) {
                g.setTooltipForNextFrame(font, (ItemStack) r[1], mx, my);
                return;
            }
        }
    }

    /** On disconnect: the sections' lines, scroll positions and hover rows of the world that was left are dropped. */
    public static void reset() {
        for (Channel c : Channel.values()) {
            c.lines.clear();
            c.scroll = 0;
        }
        HOVER_ROWS.clear();
    }

    public static boolean enabled(Channel c) {
        return c == Channel.DRT
                ? Settings.CHAT_SECTION_DRT.get()
                : c == Channel.DMG
                        ? Settings.CHAT_SECTION_DMG.get()
                        : c == Channel.EXP ? Settings.CHAT_SECTION_EXP.get() : Settings.CHAT_SECTION_GUILD.get();
    }

    public static void add(Channel c, String legacy) {
        add(c, legacy, null, null);
    }

    public static void add(Channel c, String legacy, ItemStack item, String dropKey) {
        long now = System.currentTimeMillis();
        c.lines.addLast(new Line(legacy.trim(), now, item, dropKey, now));
        int max = c == Channel.GUILD ? ChatLimits.guild(Settings.MODULE_CHATS.get()) : ChatLimits.SECTION;
        while (c.lines.size() > max) c.lines.removeFirst();
        if (c.scroll > 0) c.scroll++; // keep the view still while reading history
    }

    /**
     * A line restored from the chat history: into the section now, as an ordinary line (nothing else sees it), with the time it
     * happened ({@code stamp}, epoch ms) as its timestamp; a negative {@code stamp} means none.
     */
    public static void addEarlier(String legacy, ItemStack item, long stamp) {
        Channel c = Channel.GUILD;
        c.lines.addLast(new Line(legacy.trim(), System.currentTimeMillis(), item, null, stamp));
        while (c.lines.size() > ChatLimits.guild(Settings.MODULE_CHATS.get())) c.lines.removeFirst();
    }

    private static boolean chatOpen(Minecraft mc) {
        return mc.gui.screen() instanceof ChatScreen;
    }

    /** ScreenMouseEvents.allowMouseScroll on the chat screen: true = let vanilla chat scroll. */
    public static boolean onScroll(double mx, double my, double dy) {
        for (Channel c : Channel.values()) {
            if (!enabled(c) || c.w == 0) continue;
            HudPos.El el = HudPos.get(c.posId());
            double lx = el == null ? mx : el.unX(mx), ly = el == null ? my : el.unY(my);
            if (lx >= c.x && lx < c.x + c.w && ly >= c.y && ly < c.y + c.h) {
                c.scroll = Math.max(0, Math.min(Math.max(0, c.lines.size() - SHOW_OPEN), c.scroll + (dy > 0 ? 3 : -3)));
                return false;
            }
        }
        return true;
    }

    public static void render(GuiGraphicsExtractor g, DeltaTracker dt) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        boolean open = chatOpen(mc);
        HOVER_ROWS.clear();
        if (!open) for (Channel c : Channel.values()) c.scroll = 0;
        // Bottom-right corner, right → left: DRT, DMG (damage dealt / taken, fades like DRT), then EXP (the bottom
        // centre
        // holds the DRT frames / action bar).
        int bottom = g.guiHeight() - 4, right = g.guiWidth() - 4;
        for (Channel c : Channel.values()) {
            if (c == Channel.GUILD) {
                // Guild chat: its own window right above the classic chat, as wide as it.
                if (!enabled(c)) {
                    c.w = 0;
                    continue;
                }
                double scale = mc.options.chatScale().get();
                int chatW = (int) Math.ceil(
                                ChatComponent.getWidth(mc.options.chatWidth().get()) * scale)
                        + 4;
                int chatH = (int) Math.ceil(ChatComponent.getHeight(
                                (open ? mc.options.chatHeightFocused() : mc.options.chatHeightUnfocused()).get())
                        * scale);
                drawPanel(g, mc.font, c, 2, g.guiHeight() - 40 - chatH - 6, Math.max(120, chatW), open);
                continue;
            }
            // EXP is noise while playing: only shown with the chat open (user).
            if (!enabled(c) || (c == Channel.EXP && !open && !HudPos.editing())) {
                c.w = 0;
                continue;
            }
            int w = PANEL_W;
            drawPanel(g, mc.font, c, right - w, bottom, w, open);
            right -= w + 6;
        }
    }

    private static void drawPanel(
            GuiGraphicsExtractor g, Font font, Channel c, int x, int bottom, int w, boolean open) {
        long now = System.currentTimeMillis();
        int max = open ? SHOW_OPEN : SHOW_IDLE;
        int wrapW = (int) ((w - 8) / TXT);
        boolean stamps = Settings.CHAT_TIMESTAMPS.get(), seconds = Settings.CHAT_TIMESTAMP_SECONDS.get();
        // Newest first, skipping `scroll` lines; wrapped lines are kept in order within one message.
        List<String> rows = new ArrayList<>();
        List<Integer> alpha = new ArrayList<>();
        List<ItemStack> items = new ArrayList<>();
        Iterator<Line> it = c.lines.descendingIterator();
        int skip = open ? c.scroll : 0;
        while (it.hasNext() && rows.size() < max) {
            Line l = it.next();
            if (skip-- > 0) continue;
            int a = 255;
            if (!open) {
                long age = now - l.t;
                if (age > FADE_MS) break;
                a = age > FADE_MS - 1000 ? (int) (255 * (FADE_MS - age) / 1000F) : 255;
            }
            List<String> wrapped = StatPanel.wrap(font, l.shown(stamps, seconds), wrapW);
            for (int i = wrapped.size() - 1; i >= 0 && rows.size() < max; i--) {
                rows.add(wrapped.get(i));
                alpha.add(a);
                items.add(l.item);
            }
        }
        // The Move HUD editor shows both sections at full size so they can be placed.
        int h = (open || HudPos.editing() ? max : rows.size()) * LINE_H + 12;
        int top = bottom - h;
        c.x = x;
        c.y = top;
        c.w = w;
        c.h = h;
        HudPos.bounds(c.posId(), x, top, w, h);
        if (rows.isEmpty() && !open && !HudPos.editing()) return;
        HudPos.push(g, c.posId());
        int bgA = open ? 0x90 : 0x60;
        g.fill(x, top, x + w, bottom, bgA << 24);
        g.fill(x, top, x + 2, bottom, c.accent);
        StatPanel.text(
                g, font, "§l" + c.title + (c.scroll > 0 ? " §8↑" + c.scroll : ""), x + 5, top + 2, c.accent, false);
        for (int i = 0; i < rows.size(); i++) {
            int y = bottom - 2 - (i + 1) * LINE_H;
            int a = Math.max(8, alpha.get(i));
            StatPanel.text(g, font, rows.get(i), x + 5, y, (a << 24) | 0xFFFFFF, true);
            if (open && items.get(i) != null && !items.get(i).isEmpty())
                HOVER_ROWS.add(new Object[] {new int[] {x, y - 1, w, LINE_H}, items.get(i), c.posId()});
        }
        HudPos.pop(g);
    }

    private ChatFeed() {}
}
