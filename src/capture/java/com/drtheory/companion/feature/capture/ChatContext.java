package com.drtheory.companion.feature.capture;

import com.drtheory.companion.core.diag.ChannelRow;
import com.drtheory.companion.core.diag.Channels;
import com.drtheory.companion.core.domain.TextHover;
import com.drtheory.companion.core.io.Failures;
import com.drtheory.companion.core.io.Json;
import com.drtheory.companion.core.text.Strip;
import com.drtheory.companion.feature.capture.parse.Text;
import com.drtheory.companion.platform.input.ChatLine;
import com.drtheory.companion.platform.input.Inputs;
import com.drtheory.companion.platform.input.LineClassifier;
import com.drtheory.companion.platform.item.ItemRecord;
import com.drtheory.companion.platform.session.Session;
import com.drtheory.companion.platform.text.Legacy;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;
import net.minecraft.world.item.ItemStack;

/**
 * Receives every chat / action-bar line: keeps the last minute for acquisition context, logs
 * SYSTEM/CHAT lines (with hover payloads) to chat.jsonl, and hands each line to {@link ChatEvents}.
 * 26.3: lines arrive as styled Components (Fabric ClientReceiveMessageEvents); {@link Legacy} rebuilds the §-coded
 * "raw" form the parsers use (bold names, colours).
 */
public final class ChatContext {

    private static final class Line {
        final long t;
        final String type, raw, clean;

        Line(long t, String type, String raw, String clean) {
            this.t = t;
            this.type = type;
            this.raw = raw;
            this.clean = clean;
        }
    }

    private static final ArrayDeque<Line> LINES = new ArrayDeque<>();
    /** Action-bar wordings already logged this launch (digits replaced by #). */
    private static final Set<String> ACTION_SHAPES = new HashSet<>();

    public static void onMessage(Component msg, String type) {
        onMessage(msg, type, -1);
    }

    /**
     * @param kinds the line's {@link LineClassifier} mask when the caller has classified the message already (the
     *     display decision in {@code Hooks} did), or -1 to classify it here
     */
    public static void onMessage(Component msg, String type, int kinds) {
        if (msg == null) return;
        long now = System.currentTimeMillis();
        String raw = Legacy.of(msg);
        String clean = Strip.strip(msg.getString());
        if (clean == null) clean = "";
        LINES.addLast(new Line(now, type, raw, clean));
        while (!LINES.isEmpty() && now - LINES.peekFirst().t > 60000L) LINES.removeFirst();
        while (LINES.size() > 200) LINES.removeFirst();

        if ("GAME_INFO".equals(type)) { // action bar: kept by debug logging; gem / tax / XP lines still parsed
            Channels.ACTION_BAR.write(new ChannelRow.ActionBar(clean, raw));
            // Discovery without debug mode: each new action-bar wording (digits ignored) goes to chat.jsonl once per
            // launch — that is how DR's timers (PvP Combat, fish buffs, …) get their exact text.
            String shape = Text.shape(clean.trim());
            if (RunSettings.LOG_CHAT.get()
                    && Session.capturing()
                    && !shape.isEmpty()
                    && ACTION_SHAPES.size() < 500
                    && ACTION_SHAPES.add(shape))
                Session.chatWriter()
                        .write(Session.withPos(Session.baseRow("chat"))
                                .put("type", type)
                                .put("text", clean)
                                .put("raw", raw)
                                .toString());
            try {
                dispatch(new ChatLine(type, clean, raw, null, List.of(), List.of(), kindsOr(kinds, type, clean, raw)));
            } catch (Throwable t) {
                Failures.boundary("ChatContext.onMessage", t);
            }
            return;
        }
        try {
            List<Json> hovers = new ArrayList<>();
            List<ItemRecord> items = new ArrayList<>();
            List<TextHover> textHovers = new ArrayList<>();
            ItemRecord hoverItem = hovers(msg, hovers, items, textHovers);
            if (RunSettings.LOG_CHAT.get() && Session.capturing()) {
                Json row = Session.withPos(Session.baseRow("chat"))
                        .put("type", type)
                        .put("text", clean)
                        .put("raw", raw);
                if (!hovers.isEmpty()) {
                    StringBuilder a = new StringBuilder("[");
                    for (int i = 0; i < hovers.size(); i++)
                        a.append(i > 0 ? "," : "").append(hovers.get(i));
                    row.raw("hover", a.append(']').toString());
                }
                Session.chatWriter().write(row.toString());
            }
            dispatch(new ChatLine(type, clean, raw, hoverItem, textHovers, items, kindsOr(kinds, type, clean, raw)));
        } catch (Throwable t) {
            Failures.boundary("ChatContext.onMessage#2", t);
            // A malformed message must never break chat.
        }
    }

    /** Hands a line to the chat listeners, as {@link ChatLine#entering} decides (an action-bar line only when of interest). */
    public static void dispatch(ChatLine line) {
        ChatLine in = line.entering(Session.capturing());
        if (in != null) Inputs.dispatch(in);
    }

    private static int kindsOr(int kinds, String type, String clean, String raw) {
        return kinds >= 0 ? kinds : LineClassifier.classify(type, clean, raw);
    }

    /** Title / subtitle popups: logged as TITLE / SUBTITLE lines and checked for zone names + chat patterns. */
    public static void onTitle(String type, Component msg) {
        try {
            String raw = Legacy.of(msg);
            String clean = Strip.strip(msg.getString());
            if (clean == null || clean.trim().isEmpty()) return;
            if (RunSettings.LOG_CHAT.get() && Session.capturing()) {
                Session.chatWriter()
                        .write(Session.withPos(Session.baseRow("chat"))
                                .put("type", type)
                                .put("text", clean)
                                .put("raw", raw)
                                .toString());
            }
            // Area popups are plain white TITLEs ("Cyrene§r", "Harrison's Field§r"); shard-loading, dungeon and
            // "Dungeon Complete!" titles carry colour codes, so "no § besides the trailing reset" = an area name.
            if ("TITLE".equals(type) && Text.isPlain(raw) && Session.capturing()) {
                RunTracker.onArea(clean.trim());
                Session.eventsWriter()
                        .write(Session.baseRow("chat_event")
                                .put("kind", "area")
                                .put("area", clean.trim())
                                .toString());
            }
            if (ChatEvents.handleZoneText(clean, type.toLowerCase(Locale.ROOT)) == null)
                Inputs.dispatch(ChatLine.plain(type, clean, raw));
        } catch (Throwable t) {
            Failures.boundary("ChatContext.onTitle", t);
        }
    }

    /** Collect hover payloads on the line; returns the first show_item item, as a record. */
    /** The item shown by a SHOW hover in this line, or null (guild chat window). */
    public static ItemStack hoverStack(Component msg) {
        try {
            ItemRecord r = hovers(msg, new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
            return r != null ? r.icon : null;
        } catch (Throwable t) {
            return null;
        }
    }

    /** Collects the line's hover payloads into {@code out} (log), {@code items} (SHOW items) and {@code textHovers}; returns the first show_item item. */
    private static ItemRecord hovers(
            Component msg, List<Json> out, List<ItemRecord> items, List<TextHover> textHovers) {
        final Map<HoverEvent, Boolean> seen = new IdentityHashMap<>();
        final ItemRecord[] item = {null};
        msg.visit(
                (Style style, String text) -> {
                    HoverEvent h = style.getHoverEvent();
                    if (h == null || seen.put(h, Boolean.TRUE) != null) return Optional.empty();
                    Json j = Json.obj().put("action", h.action().toString()).put("on", text);
                    if (h instanceof HoverEvent.ShowItem si) {
                        try {
                            ItemStack s = si.item().create();
                            if (!s.isEmpty()) {
                                ItemRecord r = new ItemRecord(s);
                                j.put("parsed", true).put("value", r.toJson().toString());
                                if (item[0] == null) item[0] = r;
                                items.add(r);
                            }
                        } catch (Exception e) {
                            j.put("parsed", false);
                        }
                    } else if (h instanceof HoverEvent.ShowText st) {
                        String v = Legacy.of(st.value());
                        j.put("value", v.length() > 8000 ? v.substring(0, 8000) : v);
                        textHovers.add(new TextHover(text, v));
                    } else {
                        j.put("value", h.toString());
                    }
                    out.add(j);
                    return Optional.empty();
                },
                Style.EMPTY);
        return item[0];
    }

    /** JSON array of the most recent lines within the configured window, oldest first. */
    public static String recentJson() {
        long cutoff = System.currentTimeMillis() - RunSettings.CHAT_CONTEXT_SECONDS.get() * 1000L;
        List<Line> picked = new ArrayList<>();
        Iterator<Line> it = LINES.descendingIterator();
        while (it.hasNext() && picked.size() < RunSettings.CHAT_CONTEXT_MAX_LINES.get()) {
            Line l = it.next();
            if (l.t < cutoff) break;
            if ("GAME_INFO".equals(l.type)) continue;
            picked.add(0, l);
        }
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < picked.size(); i++) {
            Line l = picked.get(i);
            if (i > 0) sb.append(',');
            sb.append(Json.obj()
                    .put("t", l.t)
                    .put("type", l.type)
                    .put("text", l.clean)
                    .put("raw", l.raw));
        }
        return sb.append(']').toString();
    }
}
