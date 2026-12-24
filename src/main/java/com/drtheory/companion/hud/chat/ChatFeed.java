package com.drtheory.companion.hud.chat;

import com.drtheory.companion.core.chat.ChatLimits;
import com.drtheory.companion.core.chat.ChatStamp;
import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.hud.HostLayout;
import com.drtheory.companion.platform.session.DropNotices;
import com.drtheory.companion.ui.CoreTokens;
import com.drtheory.companion.ui.ScaledText;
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
        DRT("DRT", CoreTokens.ACCENT.argb()),
        DMG("DMG", CoreTokens.RED.argb()),
        EXP("EXP", CoreTokens.EXP_GOLD.argb()),
        GUILD("GUILD", CoreTokens.CHAT_GUILD.argb()),
        PARTY("PARTY", CoreTokens.CHAT_PARTY.argb()),
        MESSAGES("MESSAGES", CoreTokens.CHAT_MESSAGES.argb());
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
            return switch (this) {
                case DRT -> "drtChat";
                case DMG -> "dmgChat";
                case EXP -> "expChat";
                case GUILD -> "guildChat";
                case PARTY -> "partyChat";
                case MESSAGES -> "messagesChat";
            };
        }

        /** The sections stacked above the classic chat: guild, then party, then messages. */
        boolean stacked() {
            return this == GUILD || this == PARTY || this == MESSAGES;
        }

        /** The most lines the section keeps. */
        int limit() {
            boolean chats = Settings.MODULE_CHATS.get();
            return this == GUILD ? ChatLimits.guild(chats) : stacked() ? ChatLimits.other(chats) : ChatLimits.SECTION;
        }
    }

    /** Appended to a drop line once its item was picked up. */
    private static final String PICKED_UP = " \u00a7a\u2714";

    private static final class Line {
        final String text;
        final long t;
        /** Item shown on hover (chat open), or null. */
        final ItemStack item;
        /** The drop announcement of this line, so the later pickup can tick it instead of adding a line; null for other lines. */
        final DropNotices.Notice notice;

        /** When the line happened (epoch ms) for its timestamp; negative = no timestamp (a divider). */
        final long stamp;

        private String prefix;
        private boolean prefixSeconds;

        Line(String text, long t, ItemStack item, DropNotices.Notice notice, long stamp) {
            this.text = text;
            this.t = t;
            this.item = item;
            this.notice = notice;
            this.stamp = stamp;
        }

        /** The text as drawn: the grey time in front when the timestamps are on. */
        String shown(boolean stamps, boolean seconds) {
            String body = notice != null && notice.claimed() ? text + PICKED_UP : text;
            if (!stamps || stamp < 0) return body;
            if (prefix == null || prefixSeconds != seconds) {
                prefix = ChatStamp.prefix(stamp, seconds, ZONE);
                prefixSeconds = seconds;
            }
            return prefix + body;
        }
    }

    private static final ZoneId ZONE = ZoneId.systemDefault();

    /** Rows drawn this frame that carry an item: {x, y, w, h} → stack (hover hit test from the chat screen). */
    private static final List<Object[]> HOVER_ROWS = new ArrayList<>();

    private static final int SHOW_IDLE = 6, SHOW_OPEN = 14, FADE_MS = 10000;

    /** The party and messages windows are shorter than the guild one, so the three fit above the chat. */
    private static final int STACK_IDLE = 4, STACK_OPEN = 7;

    private static final float TXT = 0.8F;
    private static final int LINE_H = 8, PANEL_W = 170;

    /** Chat screen after-extract: item tooltip for the DRT / EXP row under the mouse. */
    public static void tooltip(GuiGraphicsExtractor g, Font font, int mx, int my) {
        for (Object[] r : HOVER_ROWS) {
            int[] b = (int[]) r[0];
            // Rows are stored in the section's own coordinates; undo its Move HUD offset / scale for the mouse.
            double lx = ChatPlace.unX((String) r[2], mx), ly = ChatPlace.unY((String) r[2], my);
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
        DropNotices.reset();
    }

    public static boolean enabled(Channel c) {
        return switch (c) {
            case DRT -> Settings.CHAT_SECTION_DRT.get();
            case DMG -> Settings.CHAT_SECTION_DMG.get();
            case EXP -> Settings.CHAT_SECTION_EXP.get();
            case GUILD -> Settings.CHAT_SECTION_GUILD.get();
            case PARTY -> Settings.CHAT_SECTION_PARTY.get();
            case MESSAGES -> Settings.CHAT_SECTION_MESSAGES.get();
        };
    }

    /** The lines of a section as drawn without timestamps, oldest first (tests). */
    static List<String> texts(Channel c) {
        List<String> out = new ArrayList<>();
        for (Line l : c.lines) out.add(l.shown(false, false));
        return out;
    }

    public static void add(Channel c, String legacy) {
        add(c, legacy, null, null);
    }

    public static void add(Channel c, String legacy, ItemStack item, String dropKey) {
        long now = System.currentTimeMillis();
        DropNotices.Notice notice = c == Channel.DRT && dropKey != null ? DropNotices.announce(dropKey, now) : null;
        c.lines.addLast(new Line(legacy.trim(), now, item, notice, now));
        while (c.lines.size() > c.limit()) c.lines.removeFirst();
        if (c.scroll > 0) c.scroll++; // keep the view still while reading history
    }

    /**
     * A line restored from the chat history: into the section now, as an ordinary line (nothing else sees it), with the time it
     * happened ({@code stamp}, epoch ms) as its timestamp; a negative {@code stamp} means none.
     */
    public static void addEarlier(Channel c, String legacy, ItemStack item, long stamp) {
        c.lines.addLast(new Line(legacy.trim(), System.currentTimeMillis(), item, null, stamp));
        while (c.lines.size() > c.limit()) c.lines.removeFirst();
    }

    private static boolean chatOpen(Minecraft mc) {
        return mc.gui.screen() instanceof ChatScreen;
    }

    /** ScreenMouseEvents.allowMouseScroll on the chat screen: true = let vanilla chat scroll. */
    public static boolean onScroll(double mx, double my, double dy) {
        for (Channel c : Channel.values()) {
            if (!enabled(c) || c.w == 0) continue;
            double lx = ChatPlace.unX(c.posId(), mx), ly = ChatPlace.unY(c.posId(), my);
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
        int stackBottom = -1;
        for (Channel c : Channel.values()) {
            if (c.stacked()) {
                // Guild, party and messages: own windows right above the classic chat, as wide as it, one above the
                // other, each in a slot of its full height (an empty window keeps its place).
                if (!enabled(c)) {
                    c.w = 0;
                    continue;
                }
                double scale = mc.options.chatScale().get();
                int chatW = (int) Math.ceil(
                                ChatComponent.getWidth(mc.options.chatWidth().get()) * scale)
                        + 4;
                // Laid out for the open chat in every state, so the windows sit where Move HUD and the T screen show
                // them.
                int chatH = (int) Math.ceil(
                        ChatComponent.getHeight(mc.options.chatHeightFocused().get()) * scale);
                if (stackBottom < 0) stackBottom = g.guiHeight() - 40 - chatH - 6;
                boolean guild = c == Channel.GUILD;
                stackBottom = drawPanel(
                        g,
                        mc.font,
                        c,
                        2,
                        stackBottom,
                        Math.max(120, chatW),
                        open,
                        guild ? SHOW_IDLE : STACK_IDLE,
                        guild ? SHOW_OPEN : STACK_OPEN,
                        true);
                continue;
            }
            // EXP is noise while playing: only shown with the chat open (user).
            if (!enabled(c) || (c == Channel.EXP && !open && !HostLayout.get().editing())) {
                c.w = 0;
                continue;
            }
            int w = PANEL_W;
            drawPanel(g, mc.font, c, right - w, bottom, w, open, SHOW_IDLE, SHOW_OPEN, false);
            right -= w + 6;
        }
    }

    /** Draws a section window with its bottom edge at {@code bottom}; returns where the next window above it ends (the top of its slot: {@code bottom} less its full height, drawn or not; a {@code slotted} window's full height is its open one). */
    private static int drawPanel(
            GuiGraphicsExtractor g,
            Font font,
            Channel c,
            int x,
            int bottom,
            int w,
            boolean open,
            int idleRows,
            int openRows,
            boolean slotted) {
        long now = System.currentTimeMillis();
        int max = open ? openRows : idleRows;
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
            List<String> wrapped = ScaledText.wrap(font, l.shown(stamps, seconds), wrapW);
            for (int i = wrapped.size() - 1; i >= 0 && rows.size() < max; i--) {
                rows.add(wrapped.get(i));
                alpha.add(a);
                items.add(l.item);
            }
        }
        // The Move HUD editor shows both sections at full size so they can be placed.
        boolean editing = HostLayout.get().editing();
        int full = (slotted ? openRows : max) * LINE_H + 12;
        int h = open || editing ? full : rows.size() * LINE_H + 12;
        int top = bottom - h;
        c.x = x;
        c.y = top;
        c.w = w;
        c.h = h;
        int slotTop = bottom - full;
        // A stacked window reports its whole slot, so the point it is scaled around and its Move HUD box stay put while
        // the number of rows it shows changes.
        if (slotted) ChatPlace.bounds(c.posId(), x, slotTop, w, full);
        else ChatPlace.bounds(c.posId(), x, top, w, h);
        // Each stacked window keeps a slot as tall as the open chat and Move HUD show it, whatever it holds now: its
        // place
        // is then the same with the chat open or closed and whether the windows below it are full or empty, and moving
        // one never moves another.
        if (rows.isEmpty() && !open && !editing) return slotTop - 2;
        ChatPlace.push(g, c.posId());
        int bgA = open ? 0x90 : 0x60;
        g.fill(x, top, x + w, bottom, bgA << 24);
        g.fill(x, top, x + 2, bottom, c.accent);
        ScaledText.rawText(
                g, font, "§l" + c.title + (c.scroll > 0 ? " §8↑" + c.scroll : ""), x + 5, top + 2, c.accent, false);
        for (int i = 0; i < rows.size(); i++) {
            int y = bottom - 2 - (i + 1) * LINE_H;
            int a = Math.max(8, alpha.get(i));
            ScaledText.rawText(g, font, rows.get(i), x + 5, y, (a << 24) | 0xFFFFFF, true);
            if (open && items.get(i) != null && !items.get(i).isEmpty())
                HOVER_ROWS.add(new Object[] {new int[] {x, y - 1, w, LINE_H}, items.get(i), c.posId()});
        }
        ChatPlace.pop(g);
        return slotTop - 2;
    }

    private ChatFeed() {}
}
