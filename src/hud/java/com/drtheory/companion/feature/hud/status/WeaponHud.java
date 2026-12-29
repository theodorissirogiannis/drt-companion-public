package com.drtheory.companion.feature.hud.status;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.api.v0.HudPhase;
import com.drtheory.companion.api.v0.ui.DataPalettes;
import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.api.v0.ui.UiAnchor;
import com.drtheory.companion.api.v0.ui.UiContribution;
import com.drtheory.companion.api.v0.ui.UiNode;
import com.drtheory.companion.api.v0.ui.UiSurface;
import com.drtheory.companion.core.domain.ItemKind;
import com.drtheory.companion.core.domain.Rarity;
import com.drtheory.companion.core.domain.Tier;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.core.text.ItemName;
import com.drtheory.companion.feature.hud.HudSettings;
import com.drtheory.companion.feature.hud.HudTokens;
import com.drtheory.companion.feature.hud.HudView;
import com.drtheory.companion.feature.hud.SlotOverlay;
import com.drtheory.companion.platform.item.DrItem;
import com.drtheory.companion.platform.item.DrTags;
import com.drtheory.companion.platform.text.Legacy;
import com.drtheory.companion.ui.CoreTokens;
import com.drtheory.companion.ui.PanelDraw;
import com.drtheory.companion.ui.ScaledText;
import com.drtheory.companion.ui.Theme;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.enchantment.Enchantment;

/**
 * Top-left card for the item in your main hand when it is a weapon (WEAPON, CROSSBOW, …) or a profession tool (PICKAXE,
 * FISHING_ROD): icon with rarity glow, name, DR enchant (+N), tier / rarity / level, durability, then its stats in the
 * game's own format (lore lines) and vanilla enchantments (e.g. a pickaxe's Efficiency).
 */
public final class WeaponHud {

    private static final Set<String> TYPES =
            Set.of("WEAPON", "CROSSBOW", "STAFF", "POLEARM", "SWORD", "AXE", "OFFHAND");
    /** Widest the card gets; narrower when its text is shorter (no empty space). */
    private static final int MAX_W = 170;

    private static final float NAME_S = 0.75F, TXT_S = 0.6F;

    /** The element's layout key and contribution id: the key the player's saved offset has always had. */
    static final Id ID = Id.of("hud", "weapon");

    /** The card as a contribution: top left, in the panels phase, shown while the Weapon HUD switch is on. */
    public static UiContribution contribution() {
        return UiContribution.of(
                        ID, UiSurface.OVERLAY, new UiAnchor(UiAnchor.Edge.TOP_LEFT, 2, 2), 40, WeaponHud::model)
                .visibleWhen(HudSettings.WEAPON_HUD)
                .inPhase(HudPhase.PANELS);
    }

    /** The card for the main-hand item (null: nothing to show); an empty placeholder while the Move HUD editor is open. */
    private static UiNode model() {
        Minecraft mc = Minecraft.getInstance();
        Player p = mc.player;
        if (p == null || p.isSpectator()) return null;
        ItemStack st = p.getMainHandItem();
        String type = DrItem.str(st, DrTags.TYPE);
        if (st.isEmpty() || type == null || !(TYPES.contains(type) || ItemKind.isTool(type)) || "OFFHAND".equals(type))
            return HudView.editing() ? new UiNode.Canvas("weapon", 120, 40, (pa, w, h, pt) -> {}) : null;
        List<String> lines = new ArrayList<>();
        int tier = DrItem.num(st, DrTags.TIER, 0),
                level = DrItem.num(st, DrTags.LEVEL, 0),
                ench = DrItem.num(st, DrTags.ENCHANT_LEVEL, 0);
        String rarity = DrItem.rarity(st);
        StringBuilder sub = new StringBuilder();
        if (tier > 0)
            sub.append('§')
                    .append(Theme.tierCode(Tier.of(tier)))
                    .append("T")
                    .append(tier)
                    .append(' ');
        if (rarity != null)
            sub.append('§')
                    .append(Rarity.codeOf(rarity))
                    .append(Rarity.displayOf(rarity))
                    .append(' ');
        if (level > 0) sub.append("§7Lv ").append(level).append(' ');
        float d = DrItem.durability(st);
        if (d >= 0)
            sub.append(d > 0.5F ? "§a" : d > 0.2F ? "§e" : "§c")
                    .append(Math.round(d * 100))
                    .append("%");
        // Stats exactly as the tooltip shows them, without the closing rarity line and the profession XP / level rows.
        ItemLore lore = st.get(DataComponents.LORE);
        if (lore != null) {
            for (Component c : lore.lines()) {
                String clean = c.getString().trim();
                if (clean.isEmpty() || clean.startsWith("Level:") || clean.startsWith("XP:")) continue;
                if (ItemName.head(clean) != null) continue;
                lines.add(Legacy.of(c));
            }
        }
        // Vanilla enchantments (a pickaxe's Efficiency etc.).
        for (Holder<Enchantment> h : st.getEnchantments().keySet()) {
            lines.add("§d"
                    + Enchantment.getFullname(h, st.getEnchantments().getLevel(h))
                            .getString());
        }
        // Wrap long lore lines to the card (they ran past it), then size the card to its widest line.
        String name = Legacy.of(st.getHoverName()) + (ench > 0 ? " §b+" + ench : "");
        int textMax = (int) ((MAX_W - 12) / TXT_S);
        List<String> wrapped = new ArrayList<>();
        for (String l : lines) wrapped.addAll(ScaledText.wrap(mc.font, l, textMax));
        // Name / sub line start at x + 25; keep 4 px after the longest one (the name was cut a few px short).
        int content = Math.max((int) Math.ceil(mc.font.width(name) * NAME_S), (int)
                        Math.ceil(mc.font.width(sub.toString().trim()) * TXT_S))
                + 25
                + 4;
        for (String l : wrapped) content = Math.max(content, (int) Math.ceil(mc.font.width(l) * TXT_S) + 10);
        int W = Math.min(MAX_W, content);
        int lineH = 7, h = 22 + wrapped.size() * lineH + 3;
        String shownName = mc.font.plainSubstrByWidth(name, (int) Math.floor((W - 27) / NAME_S));
        String subText = sub.toString().trim();
        ColourToken stripe = rarity != null ? DataPalettes.rarity(rarity) : CoreTokens.SLATE;
        return new UiNode.Canvas(
                "weapon", W, h, (pa, cw, ch, pt) -> draw(pa, st, W, h, stripe, shownName, subText, wrapped));
    }

    /** The card at the painter's origin: panel, rarity stripe, the item with its glow, name, tier line and stat lines. */
    static void draw(
            Painter p, ItemStack st, int w, int h, ColourToken stripe, String name, String sub, List<String> lines) {
        p.fill(0, 0, w, h, HudTokens.PANEL);
        p.fill(0, 0, 2, h, stripe);
        SlotOverlay.drawSized(p, st, 5, 3, 16);
        p.stack(st, 5, 3);
        PanelDraw.small(p, name, 25, 4, NAME_S);
        PanelDraw.small(p, sub, 25, 13, TXT_S);
        for (int i = 0; i < lines.size(); i++) PanelDraw.small(p, lines.get(i), 6, 23 + i * 7, TXT_S);
    }

    private WeaponHud() {}
}
