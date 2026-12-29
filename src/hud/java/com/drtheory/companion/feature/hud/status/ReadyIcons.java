package com.drtheory.companion.feature.hud.status;

import com.drtheory.companion.api.v0.HudPhase;
import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.api.v0.ui.UiAnchor;
import com.drtheory.companion.api.v0.ui.UiContribution;
import com.drtheory.companion.api.v0.ui.UiNode;
import com.drtheory.companion.api.v0.ui.UiSurface;
import com.drtheory.companion.api.v0.ui.VanillaPart;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.feature.hud.BossBars;
import com.drtheory.companion.feature.hud.DrSlots;
import com.drtheory.companion.feature.hud.EnergyHud;
import com.drtheory.companion.feature.hud.EnergyRing;
import com.drtheory.companion.feature.hud.HudKeys;
import com.drtheory.companion.feature.hud.HudSettings;
import com.drtheory.companion.feature.hud.HudView;
import com.drtheory.companion.feature.hud.ManaTint;
import com.drtheory.companion.ui.CoreTokens;
import com.drtheory.companion.ui.ScaledText;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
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

    private static final Id JUMP_SPRITE = new Id("minecraft", "mob_effect/jump_boost");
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

    /** The element's layout key and contribution id. */
    public static final Id ID = Id.of("hud", "ready");

    /**
     * The icons as a contribution: centred under the crosshair, under the crescents; the canvas reserves the room above its
     * icons for the low-food bar and the cooldown bars when those are shown there.
     */
    public static UiContribution contribution() {
        return UiContribution.of(
                        ID,
                        UiSurface.OVERLAY,
                        UiAnchor.to(
                                VanillaPart.CROSSHAIR, UiAnchor.Edge.CENTER, UiAnchor.Edge.TOP, 0, EnergyRing.R + 8),
                        51,
                        ReadyIcons::model)
                .visibleWhen(HudSettings.READY_HUD)
                .inPhase(HudPhase.PANELS);
    }

    private static UiNode model() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.player.isSpectator()) return null;
        boolean editing = HudView.editing();
        if (!shown(DrSlots.active(), BossBars.statusHidden(), editing)) return null;
        DrSlots.Cd ab = DrSlots.get("ability"), dash = DrSlots.get("dash");
        List<Icon> icons = editing
                ? icons(
                        true,
                        false,
                        true,
                        false,
                        null,
                        null,
                        HudKeys.label(mc.options.keySwapOffhand),
                        HudKeys.label(mc.options.keyDrop))
                : icons(
                        ab.present,
                        ab.cooling,
                        dash.present,
                        dash.cooling,
                        DrSlots.drAbilityKey(),
                        DrSlots.drJumpKey(),
                        HudKeys.label(mc.options.keySwapOffhand),
                        HudKeys.label(mc.options.keyDrop));
        Font font = mc.font;
        int[] cells = new int[icons.size()];
        for (int k = 0; k < cells.length; k++)
            cells[k] = cellWidth(font.width(icons.get(k).label()));
        int total = totalWidth(cells);
        int pad = pad(
                EnergyHud.centreFoodHeight(mc.player), HudSettings.ABILITY_BARS.get() ? AbilityTimers.liveHeight() : 0);
        return new UiNode.Canvas(
                "ready", total, pad + totalHeight(font.lineHeight), (g, w, h, pt) -> draw(g, font, icons, cells, pad));
    }

    /** The icons from the canvas's left, {@code top} px down. */
    private static void draw(Painter g, Font font, List<Icon> icons, int[] cells, int top) {
        int x = 0;
        for (int k = 0; k < cells.length; k++) {
            Icon i = icons.get(k);
            int mid = x + cells[k] / 2;
            int iconX = mid - SIZE / 2;
            draw(g, i.kind(), iconX, top);
            ManaTint.shortcut(g, iconX, top, SIZE, i.kind() == Kind.JUMP);
            float s = LABEL_SCALE;
            int tw = (int) Math.ceil(font.width(i.label()) * s);
            g.pushPose();
            g.translate(mid - tw / 2F, top + SIZE + 1);
            g.scale(s, s);
            g.text(Component.literal(i.label()), 0, 0, CoreTokens.TEXT, true);
            g.popPose();
            x += cells[k] + GAP - 2;
        }
    }

    /**
     * The room above the icons (pure): the low-food bar's height, and the cooldown bars' real height plus 3 ({@code barsHeight},
     * 0 when they are off). Sample bars of the Move HUD never enter, so the editor and the game agree.
     */
    static int pad(int foodHeight, int barsHeight) {
        return barsHeight > 0 ? foodHeight + barsHeight + 3 : foodHeight;
    }

    private static void draw(Painter g, Kind kind, int x, int y) {
        if (kind == Kind.JUMP) {
            g.sprite(JUMP_SPRITE, x, y, SIZE, SIZE);
            return;
        }
        if (star == null) star = new ItemStack(Items.NETHER_STAR);
        ScaledText.icon(g, star, x, y, SIZE / 16F);
    }

    private ReadyIcons() {}
}
