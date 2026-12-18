package com.drtheory.companion.feature.hud;

import com.drtheory.companion.core.config.CompanionConfig;
import com.drtheory.companion.core.io.Lang;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;

/**
 * Movable HUD elements. Each element draws between push(id) / pop() — translated by the player's offset from config
 * "hud_offsets" ("id.x" / "id.y", GUI pixels) — and reports where it drew (before the offset) with bounds(). The
 * editor (GuiHudEditor, HUD settings → Move HUD) outlines those bounds and drags the offsets.
 */
public final class HudPos {

    public static final class El {
        public final String id;
        /** Last drawn bounds, without the offset; w == 0 until the element has been drawn once. */
        public int x, y, w, h;

        private Integer dx,
                dy,
                pct,
                chatOnly; // cached offset / scale % / chat-only; config read once, written on change

        El(String id) {
            this.id = id;
        }

        /** The element's name in the Move HUD editor (lang key {@code drtcompanion.hud.<id>}). */
        public String label() {
            return Lang.get("drtcompanion.hud." + id);
        }

        private boolean settlePending() {
            return CompanionConfig.cat(CAT).has(id + SETTLE);
        }

        public int dx() {
            if (dx == null) dx = CompanionConfig.getInt(CAT, id + ".x", 0);
            return dx;
        }

        public int dy() {
            if (dy == null) dy = CompanionConfig.getInt(CAT, id + ".y", 0);
            return dy;
        }
        /** Scale in percent (50–200). */
        public int pct() {
            if (pct == null) pct = CompanionConfig.getInt(CAT, id + ".scale", 100);
            return pct;
        }

        public float scale() {
            return pct() / 100F;
        }
        /** Always / Only chat (hidden until the chat is open: dps, damage, guild …) / Preview (sample data) — set in the Move HUD editor and in Settings. */
        public HudVisibility mode() {
            if (chatOnly == null) chatOnly = CompanionConfig.getInt(CAT, id + ".chatOnly", 0);
            return HudVisibility.of(chatOnly);
        }

        public boolean chatOnly() {
            return mode() == HudVisibility.CHAT;
        }
        /** Screen rect of the element after offset + scale (pivot = its top-left). */
        public int sx() {
            return x + dx() + liftX();
        }

        public int sy() {
            return y + dy() + lift();
        }
        /** Shift that keeps the element on screen: down from above the top edge, up only as far as its bottom needs (never above y=0); its top stays where the owner put it otherwise. 0 for an element on screen or not drawn yet. */
        public int lift() {
            return w > 0 ? PanelsLayout.fit(y + dy(), sh(), guiHeight()) : 0;
        }

        /** The same sideways: right from past the left edge, left only as far as the right edge needs (never past x=0). */
        public int liftX() {
            return w > 0 ? PanelsLayout.fitX(x + dx(), sw(), guiWidth()) : 0;
        }

        public int sw() {
            return Math.round(w * scale());
        }

        public int sh() {
            return Math.round(h * scale());
        }
        /** Screen point → the element's own (unmoved, unscaled) coordinates — chat hit-testing. */
        public double unX(double mx) {
            return (mx - dx() - liftX() - x) / scale() + x;
        }

        public double unY(double my) {
            return (my - dy() - lift() - y) / scale() + y;
        }
    }

    /** The GUI-scaled screen size the elements are kept inside; a test sets a fixed one with {@link #useScreen}. */
    private static int[] fixedScreen;

    static void useScreen(int w, int h) {
        fixedScreen = w <= 0 ? null : new int[] {w, h};
    }

    private static int guiHeight() {
        return fixedScreen != null
                ? fixedScreen[1]
                : Minecraft.getInstance().getWindow().getGuiScaledHeight();
    }

    private static int guiWidth() {
        return fixedScreen != null
                ? fixedScreen[0]
                : Minecraft.getInstance().getWindow().getGuiScaledWidth();
    }

    /** Suffix of the config key ({@code hud_offsets["<id>.settle"] = 1}) that marks a saved offset not yet checked against the screen. */
    public static final String SETTLE = ".settle";

    private static final String CAT = "hud_offsets";
    private static final Map<String, El> ELEMENTS = new LinkedHashMap<>();

    static {
        add("stats");
        add("player");
        add("buffs");
        add("elites");
        add("target");
        add("party");
        add("objectives");
        add("dps");
        add("crossbow");
        add("armor");
        add("slots67");
        add("slots89");
        add("trinkets");
        add("quests");
        add("potions");
        add("mount");
        add("durability");
        add("weapon");
        add("pouch");
        add("abilities");
        add("ready");
        add("food");
        add("chat");
        add("drtChat");
        add("expChat");
        add("dmgChat");
        add("guildChat");
        add("minimap");
    }

    private static void add(String id) {
        ELEMENTS.put(id, new El(id));
    }

    /** True while the drag editor is open: elements draw (with sample data when empty) even though a screen is open. */
    private static boolean editing = false;

    /** Whether the drag editor is open. */
    public static boolean editing() {
        return editing;
    }

    public static void setEditing(boolean on) {
        editing = on;
    }

    public static Collection<El> all() {
        return ELEMENTS.values();
    }

    /**
     * Offset, then scale around the element's top-left (last drawn bounds). A chat-only element is drawn at zero size
     * (nothing visible) unless the chat or the editor is open.
     */
    public static void push(GuiGraphicsExtractor g, String id) {
        El e = ELEMENTS.get(id);
        g.pose().pushMatrix();
        if (e == null) return;
        if (!e.mode().shown(chatOpen(), editing)) {
            g.pose().scale(0F, 0F);
            return;
        }
        settle(e);
        g.pose().translate(e.dx() + e.liftX(), e.dy() + e.lift());
        if (e.pct() != 100) {
            g.pose().translate(e.x, e.y);
            g.pose().scale(e.scale(), e.scale());
            g.pose().translate(-e.x, -e.y);
        }
    }

    /**
     * The first time an element with a marked offset is drawn (the screen size is known then): the shift that keeps it on screen is
     * added to the saved offset, so an offset the screen no longer holds is stored inside, and the marker is cleared.
     */
    static void settle(El e) {
        if (!e.settlePending() || e.w <= 0) return;
        e.dx = e.dx() + e.liftX();
        e.dy = e.dy() + e.lift();
        CompanionConfig.cat(CAT).addProperty(e.id + ".x", e.dx);
        CompanionConfig.cat(CAT).addProperty(e.id + ".y", e.dy);
        CompanionConfig.cat(CAT).remove(e.id + SETTLE);
        CompanionConfig.save();
    }

    public static El get(String id) {
        return ELEMENTS.get(id);
    }

    public static void pop(GuiGraphicsExtractor g) {
        g.pose().popMatrix();
    }

    /** Where the element drew this frame (its own coordinates, before the offset). */
    public static void bounds(String id, int x, int y, int w, int h) {
        El e = ELEMENTS.get(id);
        if (e == null) return;
        e.x = x;
        e.y = y;
        e.w = w;
        e.h = h;
    }

    /** Resize in 10 % steps (50–200 %), saved immediately. */
    public static void resize(El e, int pct) {
        e.pct = Math.max(50, Math.min(200, pct));
        CompanionConfig.setInt(CAT, e.id + ".scale", e.pct);
    }

    /** Live move while dragging (memory only); persist = also write the config. */
    public static void move(El e, int dx, int dy, boolean persist) {
        e.dx = dx;
        e.dy = dy;
        if (persist) CompanionConfig.setInts(CAT, e.id + ".x", dx, e.id + ".y", dy);
    }

    /** Config key (in {@code hud_offsets}) that is 1 while a config of version 1 or older has its minimap offset still to be converted. */
    public static final String LEGACY_ANCHOR = "minimap.legacyAnchor";

    /** Whether the minimap's saved offset is still relative to the old default spot (see {@link #settleLegacyAnchor}). */
    public static boolean legacyAnchorPending() {
        return CompanionConfig.cat(CAT).has(LEGACY_ANCHOR) && CompanionConfig.getInt(CAT, LEGACY_ANCHOR, 0) == 1;
    }

    /** Adds {@code shiftY} GUI pixels to the minimap's offset and clears the marker, in one write. */
    public static void settleLegacyAnchor(El minimap, int shiftY) {
        minimap.dy = minimap.dy() + shiftY;
        CompanionConfig.cat(CAT).addProperty(minimap.id + ".y", minimap.dy);
        CompanionConfig.cat(CAT).addProperty(LEGACY_ANCHOR, 0);
        CompanionConfig.save();
    }

    public static void setMode(El e, HudVisibility mode) {
        e.chatOnly = mode.stored();
        CompanionConfig.setInt(CAT, e.id + ".chatOnly", e.chatOnly);
    }

    /** The visibility mode of an element (Always for an unknown id). */
    public static HudVisibility mode(String id) {
        El e = ELEMENTS.get(id);
        return e == null ? HudVisibility.ALWAYS : e.mode();
    }

    /** Whether the element is in Preview mode: it draws {@link HudPreview} data instead of the real one. */
    public static boolean preview(String id) {
        return mode(id).sample();
    }

    /** Whether the element is hidden right now (Only chat, chat closed, not in the editor). */
    public static boolean hiddenNow(String id) {
        return !mode(id).shown(chatOpen(), editing);
    }

    public static boolean chatOpen() {
        return Minecraft.getInstance().gui.screen() instanceof ChatScreen;
    }

    /** HUD renderers skip drawing under screens — except under the editor and the chat (where chat-only ones show). */
    public static boolean hiddenByScreen(Minecraft mc) {
        return mc.gui.screen() != null && !editing && !chatOpen();
    }

    private HudPos() {}
}
