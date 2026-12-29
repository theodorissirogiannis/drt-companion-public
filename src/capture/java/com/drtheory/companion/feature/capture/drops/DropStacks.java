package com.drtheory.companion.feature.capture.drops;

import com.drtheory.companion.core.domain.Rarity;
import com.drtheory.companion.core.domain.run.RunRows;
import com.drtheory.companion.platform.item.ItemSnbt;
import com.drtheory.companion.platform.text.LegacyText;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.TooltipDisplay;

/**
 * The item of a {@code drops.jsonl} row as a stack, for the Runs menu's icon and tooltip. A new row stores the stack
 * ({@code stack}, SNBT) and shows exactly as it dropped; an older row has only the item id, the clean name and the
 * lore lines, so the stack is rebuilt from those.
 */
public final class DropStacks {

    private static final Map<JsonObject, ItemStack> CACHE = new WeakHashMap<>();

    /** The field of a row that holds the stack's SNBT. */
    public static final String STACK = "stack";

    /** The row's stack, or {@link ItemStack#EMPTY} when the item is unknown or there is no world yet. */
    public static synchronized ItemStack of(JsonObject d) {
        ItemStack hit = CACHE.get(d);
        if (hit != null) return hit;
        ItemStack st = ItemSnbt.decode(RunRows.str(d, STACK));
        if (st.isEmpty()) st = rebuild(d);
        if (!st.isEmpty()) CACHE.put(d, st);
        return st;
    }

    private static ItemStack rebuild(JsonObject d) {
        String item = RunRows.str(d, "item");
        Identifier id = item == null ? null : Identifier.tryParse(item);
        if (id == null || !BuiltInRegistries.ITEM.containsKey(id)) return ItemStack.EMPTY;
        ItemStack st = new ItemStack(BuiltInRegistries.ITEM.getValue(id));
        if (st.isEmpty()) return st;
        st.set(DataComponents.CUSTOM_NAME, plain(coloured(d)));
        List<Component> lore = new ArrayList<>();
        for (String l : loreOf(d)) lore.add(plain(l));
        st.set(DataComponents.LORE, new ItemLore(lore));
        String style = Rarity.tooltipStyleOf(RunRows.str(d, "rarity"));
        Identifier styleId = style == null ? null : Identifier.tryParse(style);
        if (styleId != null) st.set(DataComponents.TOOLTIP_STYLE, styleId);
        st.set(
                DataComponents.TOOLTIP_DISPLAY,
                TooltipDisplay.DEFAULT.withHidden(DataComponents.ATTRIBUTE_MODIFIERS, true));
        return st;
    }

    /** Not italic: a custom name and lore lines are italic unless a style says otherwise. */
    private static Component plain(String legacy) {
        return Component.empty().withStyle(Style.EMPTY.withItalic(false)).append(LegacyText.of(legacy));
    }

    /** The name in its rarity colour, "§6Leather Coif". */
    public static String coloured(JsonObject d) {
        String name = RunRows.str(d, "name");
        String rarity = RunRows.str(d, "rarity");
        if (name == null) name = "?";
        return rarity == null ? name : "§" + Rarity.codeOf(rarity) + name;
    }

    /** The row's lore lines (§-coded, as DR sent them), empty when the row has none. */
    static List<String> loreOf(JsonObject d) {
        List<String> out = new ArrayList<>();
        if (d.has("lore") && d.get("lore").isJsonArray()) {
            for (JsonElement el : d.getAsJsonArray("lore")) out.add(el.getAsString());
        }
        return out;
    }

    /** The short grey line under the name: "T3 Rare Lv12 +3"; the full stats are in the tooltip. */
    public static String summary(JsonObject d) {
        StringBuilder sb = new StringBuilder();
        int tier = intOf(d, "tier");
        if (tier > 0) sb.append('T').append(tier);
        String rarity = RunRows.str(d, "rarity");
        if (rarity != null && !rarity.isEmpty())
            sb.append(sb.length() > 0 ? " " : "").append(Rarity.displayOf(rarity));
        int level = intOf(d, "level");
        if (level > 0) sb.append(sb.length() > 0 ? " " : "").append("Lv").append(level);
        int enchant = intOf(d, "enchant");
        if (enchant > 0) sb.append(sb.length() > 0 ? " " : "").append('+').append(enchant);
        return sb.toString();
    }

    private static int intOf(JsonObject d, String k) {
        return d.has(k) && d.get(k).isJsonPrimitive() ? d.get(k).getAsInt() : 0;
    }

    private DropStacks() {}
}
