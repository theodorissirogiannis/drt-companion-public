package com.drtheory.companion.feature.hud;

import com.drtheory.companion.api.v0.HudPhase;
import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.api.v0.ui.UiAnchor;
import com.drtheory.companion.api.v0.ui.UiContribution;
import com.drtheory.companion.api.v0.ui.UiNode;
import com.drtheory.companion.api.v0.ui.UiSurface;
import com.drtheory.companion.api.v0.ui.VanillaPart;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.platform.session.PlayerState;
import com.drtheory.companion.ui.CoreTokens;
import com.drtheory.companion.ui.ScaledText;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Trinket HUDs — amulet, ring, gloves, lure, relic — in a column right of the armour column (between it and the
 * HP / EXP frame), each shown only while something is equipped (trinket box; PlayerState keeps what is worn from the
 * "None -> Amulet of Health" chat lines) with its buff from the tooltip ("HP: 4%"). A relic's buff is a sentence
 * ("27% increased chance to spawn a Mystic Realmbinder"), so its row is taller and the text wraps to two lines.
 * Each one is its own Move HUD element.
 */
public final class TrinketHud {

    /** Column width; the armour column sits left of it (GearHud). */
    static final int W = 104;

    private static final int ROW_H = 14, RELIC_H = 20;
    private static final String[] LABELS = {"Amulet", "Ring", "Gloves", "Lure", "Relic"};
    /** DR's own icons: every trinket is an amethyst shard drawn with the resource pack model dungeonrealms:<kind>; built on first use. */
    private static final class Fallback {
        private static final ItemStack[] ICONS = new ItemStack[5];

        static {
            String[] models = {"amulet", "ring", "glove", "lure", "relic"};
            for (int k = 0; k < models.length; k++) {
                ICONS[k] = new ItemStack(Items.AMETHYST_SHARD);
                ICONS[k].set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath("dungeonrealms", models[k]));
            }
        }
    }

    /** Free room left of the rows. */
    static final int PAD = 6;

    /** The element's layout key and contribution id. */
    static final Id ID = Id.of("hud", "trinkets");

    /**
     * The column as a contribution: its bottom edge sits on the slot row (the hotbar's top edge plus the slot size, less the
     * one pixel the last row's gap takes), its right edge 8 px left of the HP / EXP frame's left edge. The canvas keeps
     * {@value #PAD} px free on its left, the gap the armour column leaves ({@code after} it, so the armour closes up when
     * this column has nothing to show).
     */
    static UiContribution contribution() {
        return UiContribution.of(
                        ID,
                        UiSurface.OVERLAY,
                        UiAnchor.to(
                                VanillaPart.HOTBAR,
                                UiAnchor.Edge.TOP,
                                UiAnchor.Edge.BOTTOM_RIGHT,
                                -(EnergyHud.FRAME_OFFSET + EnergyHud.FRAME_W + 8),
                                ActionBar.SLOT - 1),
                        50,
                        TrinketHud::model)
                .visibleWhen(HudSettings.TRINKET_HUD)
                .inPhase(HudPhase.PANELS);
    }

    /** One panel (user): only what is worn, stacked with no gaps; its size is its content's. Null: nothing to show. */
    private static UiNode model() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return null;
        int total = 0;
        for (int i = 0; i < 5; i++)
            if (PlayerState.equipped(PlayerState.TRINKET_KINDS.get(i)) != null || HudView.editing())
                total += i == 4 ? RELIC_H : ROW_H;
        if (total == 0) return null;
        return new UiNode.Canvas("trinkets", W + PAD, total - 1, (g, w, h, pt) -> drawRows(g, mc));
    }

    /** The rows from the painter's origin down. */
    static void drawRows(Painter g, Minecraft mc) {
        int y = 0;
        for (int i = 0; i < 5; i++) {
            boolean relic = i == 4;
            int h = relic ? RELIC_H : ROW_H;
            String kind = PlayerState.TRINKET_KINDS.get(i);
            String name = PlayerState.equipped(kind);
            if (name == null && !HudView.editing()) continue;
            draw(g, mc, kind, i, name, PAD, y, h, relic);
            y += h;
        }
    }

    private static void draw(
            Painter g, Minecraft mc, String kind, int i, String name, int x, int y, int h, boolean relic) {
        ItemStack icon = name != null ? PlayerState.iconOf(name, Fallback.ICONS[i]) : Fallback.ICONS[i];
        String buff = name != null
                ? PlayerState.buffOf(name)
                : relic ? "27% increased chance to spawn a Mystic Realmbinder" : null;
        g.fill(x, y, W, h - 1, HudTokens.PANEL_LIGHT);
        ScaledText.icon(g, icon, x + 1, y + 1, 0.75F);
        int tx = x + 14, textW = W - 16;
        GearHud.text(
                g,
                "§7" + (name != null ? mc.font.plainSubstrByWidth(name, (int) (textW / 0.6F)) : LABELS[i]),
                tx,
                y + 1,
                CoreTokens.WHITE);
        if (relic) {
            // Sentence buff: two lines at a smaller size.
            List<String> lines = ScaledText.wrap(mc.font, "§a" + (buff != null ? buff : ""), (int) (textW / 0.5F));
            for (int l = 0; l < Math.min(2, lines.size()); l++)
                EnergyHud.label(g, lines.get(l), tx, y + 7 + l * 6, 0.5F, false);
        } else {
            String b = buff != null ? buff : name != null ? "" : "empty";
            GearHud.text(g, "§a" + mc.font.plainSubstrByWidth(b, (int) (textW / 0.6F)), tx, y + 7, CoreTokens.WHITE);
        }
    }

    private TrinketHud() {}
}
