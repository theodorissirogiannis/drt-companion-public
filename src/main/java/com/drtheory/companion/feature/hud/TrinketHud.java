package com.drtheory.companion.feature.hud;

import com.drtheory.companion.core.config.Settings;
import java.util.List;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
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

    /** Left edge of the trinket column: right of the armour column, 8 px left of the HP / EXP frame. */
    static int columnX(GuiGraphicsExtractor g) {
        return g.guiWidth() / 2 - EnergyHud.FRAME_OFFSET - EnergyHud.FRAME_W - 8 - W;
    }

    public static void render(GuiGraphicsExtractor g, DeltaTracker dt) {
        Minecraft mc = Minecraft.getInstance();
        if (!Settings.TRINKET_HUD.get() || mc.player == null || HudPos.hiddenByScreen(mc)) return;
        int x = columnX(g);
        // One panel (user): only what is worn, stacked with no gaps, bottom aligned with the slot row like the armour
        // column.
        int total = 0;
        for (int i = 0; i < 5; i++)
            if (PlayerState.equipped(PlayerState.TRINKET_KINDS.get(i)) != null || HudPos.editing())
                total += i == 4 ? RELIC_H : ROW_H;
        if (total == 0) return;
        int bottom = ActionBar.top(g) + ActionBar.SLOT, y = bottom - total;
        HudPos.push(g, "trinkets");
        for (int i = 0; i < 5; i++) {
            boolean relic = i == 4;
            int h = relic ? RELIC_H : ROW_H;
            String kind = PlayerState.TRINKET_KINDS.get(i);
            String name = PlayerState.equipped(kind);
            if (name == null && !HudPos.editing()) continue;
            draw(g, mc, kind, i, name, x, y, h, relic);
            y += h;
        }
        HudPos.pop(g);
        HudPos.bounds("trinkets", x, bottom - total, W, total - 1);
    }

    private static void draw(
            GuiGraphicsExtractor g, Minecraft mc, String kind, int i, String name, int x, int y, int h, boolean relic) {
        ItemStack icon = name != null ? PlayerState.ICONS.getOrDefault(name, Fallback.ICONS[i]) : Fallback.ICONS[i];
        String buff = name != null
                ? PlayerState.buffOf(name)
                : relic ? "27% increased chance to spawn a Mystic Realmbinder" : null;
        g.fill(x, y, x + W, y + h - 1, 0x60101318);
        StatPanel.icon(g, icon, x + 1, y + 1, 0.75F);
        int tx = x + 14, textW = W - 16;
        GearHud.text(
                g,
                mc,
                "§7" + (name != null ? mc.font.plainSubstrByWidth(name, (int) (textW / 0.6F)) : LABELS[i]),
                tx,
                y + 1,
                0xFFFFFFFF);
        if (relic) {
            // Sentence buff: two lines at a smaller size.
            List<String> lines = StatPanel.wrap(mc.font, "§a" + (buff != null ? buff : ""), (int) (textW / 0.5F));
            for (int l = 0; l < Math.min(2, lines.size()); l++)
                EnergyHud.label(g, mc.font, lines.get(l), tx, y + 7 + l * 6, 0.5F, false);
        } else {
            String b = buff != null ? buff : name != null ? "" : "empty";
            GearHud.text(g, mc, "§a" + mc.font.plainSubstrByWidth(b, (int) (textW / 0.6F)), tx, y + 7, 0xFFFFFFFF);
        }
    }

    private TrinketHud() {}
}
