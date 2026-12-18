package com.drtheory.companion.feature.hud;

import com.drtheory.companion.core.config.Settings;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * "Ready" icons under the crosshair crescents: the class ability (a nether star) and the double jump (the vanilla Jump
 * Boost effect sprite), each with its key in brackets, drawn only while DR's slot for it is present and not cooling.
 * Shown only while DRT hides DR's own status row (DR's own slots are not on screen then) and DR's new HUD is read.
 * The key comes from DR's label ({@link DrSlots}); without one the vanilla bind stands in (swap-offhand for the
 * ability, drop for the jump). The state and the label are pure; {@link #render} only draws them.
 */
public final class ReadyIcons {

    public enum Kind {
        ABILITY,
        JUMP
    }

    /** One icon to draw and the label under it, e.g. "(F)". */
    public record Icon(Kind kind, String label) {}

    private static final Identifier JUMP_SPRITE = Identifier.withDefaultNamespace("mob_effect/jump_boost");
    /** Icon edge, gap between cells, cell width and label scale: twice the first design (12, 8, 22, 0.75), so the icons read at a glance. */
    static final int SIZE = 24, GAP = 16, CELL = 44;

    static final float LABEL_SCALE = 1.5F;
    private static ItemStack star;

    /** A slot is ready when DR shows it and it is not cooling (an ability that is running counts as cooling). */
    static boolean ready(boolean present, boolean cooling) {
        return present && !cooling;
    }

    /** "(F)": DR's label, or the vanilla bind's name when DR printed none. */
    static String label(String drKey, String vanillaKey) {
        String k = drKey == null ? "" : drKey.trim();
        return "(" + (k.isEmpty() ? vanillaKey : k) + ")";
    }

    /** The icons to draw, ability first. */
    static List<Icon> icons(
            boolean abilityPresent,
            boolean abilityCooling,
            boolean jumpPresent,
            boolean jumpCooling,
            String drAbilityKey,
            String drJumpKey,
            String vanillaAbilityKey,
            String vanillaJumpKey) {
        List<Icon> out = new ArrayList<>(2);
        if (ready(abilityPresent, abilityCooling))
            out.add(new Icon(Kind.ABILITY, label(drAbilityKey, vanillaAbilityKey)));
        if (ready(jumpPresent, jumpCooling)) out.add(new Icon(Kind.JUMP, label(drJumpKey, vanillaJumpKey)));
        return out;
    }

    /** A cell's width: at least {@link #CELL}, wider when its label is (a long key name must not run into the next cell). */
    static int cellWidth(int labelWidth) {
        return Math.max(CELL, (int) Math.ceil(labelWidth * LABEL_SCALE) + 2);
    }

    /** The width of the cells side by side; no cell still reserves one, so the Move HUD box has a size. */
    static int totalWidth(int... cells) {
        if (cells.length == 0) return CELL;
        int w = (cells.length - 1) * (GAP - 2);
        for (int c : cells) w += c;
        return w;
    }

    /** The height of an icon with its label under it, for a font {@code lineHeight} tall. */
    static int totalHeight(int lineHeight) {
        return SIZE + 1 + (int) Math.ceil(lineHeight * LABEL_SCALE);
    }

    /**
     * Whether the element draws: with DR's new HUD read ({@code slotsRead}) and DRT hiding DR's own status row
     * ({@code drRowHidden}); always in the Move HUD editor, so it can be placed.
     */
    static boolean shown(boolean slotsRead, boolean drRowHidden, boolean editing) {
        return editing || (slotsRead && drRowHidden);
    }

    public static void render(GuiGraphicsExtractor g, DeltaTracker dt) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.player.isSpectator() || HudPos.hiddenByScreen(mc)) return;
        boolean editing = HudPos.editing();
        if (!Settings.READY_HUD.get() || !shown(DrSlots.active(), BossBars.statusHidden(), editing)) return;
        DrSlots.Cd ab = DrSlots.get("ability"), dash = DrSlots.get("dash");
        List<Icon> icons = editing
                ? icons(true, false, true, false, DrSlots.abilityKey(), DrSlots.jumpKey(), "F", "Q")
                : icons(
                        ab.present,
                        ab.cooling,
                        dash.present,
                        dash.cooling,
                        DrSlots.drAbilityKey(),
                        DrSlots.drJumpKey(),
                        mc.options.keySwapOffhand.getTranslatedKeyMessage().getString(),
                        mc.options.keyDrop.getTranslatedKeyMessage().getString());
        Font font = mc.font;
        int cx = g.guiWidth() / 2;
        int top = below(g, mc);
        int[] cells = new int[icons.size()];
        for (int k = 0; k < cells.length; k++)
            cells[k] = cellWidth(font.width(icons.get(k).label()));
        int total = totalWidth(cells);
        int x = cx - total / 2;
        HudPos.push(g, "ready");
        for (int k = 0; k < cells.length; k++) {
            Icon i = icons.get(k);
            int mid = x + cells[k] / 2;
            draw(g, i.kind(), mid - SIZE / 2, top);
            float s = LABEL_SCALE;
            int tw = (int) Math.ceil(font.width(i.label()) * s);
            g.pose().pushMatrix();
            g.pose().translate(mid - tw / 2F, top + SIZE + 1);
            g.pose().scale(s, s);
            g.text(font, i.label(), 0, 0, 0xFFE5E7EB, true);
            g.pose().popMatrix();
            x += cells[k] + GAP - 2;
        }
        HudPos.pop(g);
        HudPos.bounds("ready", cx - total / 2, top, total, totalHeight(font.lineHeight));
    }

    /** The top of the icons: under the crescents and under the cooldown bars when those are on. */
    private static int below(GuiGraphicsExtractor g, Minecraft mc) {
        int guiH = g.guiHeight(), food = EnergyHud.centreFoodHeight(mc.player);
        return top(guiH, food, Settings.ABILITY_BARS.get() ? AbilityTimers.liveHeight() : 0);
    }

    /**
     * The top of the icons (pure): under the crescents and the low-food bar, and under the cooldown bars' real height
     * ({@code barsHeight}, 0 when they are off). Sample bars of the Move HUD never enter, so the editor and the game agree.
     */
    static int top(int guiHeight, int foodHeight, int barsHeight) {
        int y0 = guiHeight / 2 + EnergyHud.R + 8 + foodHeight;
        return barsHeight > 0 ? y0 + barsHeight + 3 : y0;
    }

    private static void draw(GuiGraphicsExtractor g, Kind kind, int x, int y) {
        if (kind == Kind.JUMP) {
            g.blitSprite(RenderPipelines.GUI_TEXTURED, JUMP_SPRITE, x, y, SIZE, SIZE);
            return;
        }
        if (star == null) star = new ItemStack(Items.NETHER_STAR);
        StatPanel.icon(g, star, x, y, SIZE / 16F);
    }

    private ReadyIcons() {}
}
