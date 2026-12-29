package com.drtheory.companion.feature.qol;

import com.drtheory.companion.core.domain.ItemKind;
import com.drtheory.companion.platform.item.DrHints;
import com.drtheory.companion.platform.item.DrItem;
import com.drtheory.companion.platform.item.DrTags;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.world.item.ItemStack;

/** The player's name and the source of the original drop from DR's origin tag. */
final class GearOrigin {
    private static final Pattern RARITY =
            Pattern.compile("^(?:Common|Uncommon|Rare|Epic|Legendary|(?:Red )?Mythic)(?:\\s*\\[Lv [^]]+])?$");

    private GearOrigin() {}

    static void add(ItemStack stack, List<Component> lines) {
        var tag = DrItem.raw(stack);
        if (!ItemKind.isDropGear(DrItem.str(tag, DrTags.TYPE))) return;
        String raw = DrItem.str(tag, DrTags.ORIGIN);
        if (raw == null || raw.isBlank()) return;
        String text = describe(DrHints.provenance(raw));
        if (text.isEmpty()) return;
        var line = Component.literal(text)
                .withStyle(Style.EMPTY.withColor(0xAAAAAA).withItalic(false));
        for (int i = 1; i < lines.size(); i++) {
            if (RARITY.matcher(lines.get(i).getString()).matches()) {
                lines.add(i, line);
                return;
            }
        }
        lines.add(line);
    }

    static String describe(DrHints.Provenance origin) {
        String source = origin.category();
        if (source == null || source.isBlank()) return "";
        String context = origin.context();
        if (context != null && !context.isBlank()) {
            if (context.matches("[A-Z0-9]+(?:_[A-Z0-9]+)+")) {
                context = java.util.Arrays.stream(context.split("_"))
                        .map(word -> word.charAt(0) + word.substring(1).toLowerCase(Locale.ROOT))
                        .collect(java.util.stream.Collectors.joining(" "));
            }
            source += " · " + context;
        }
        String player = origin.player();
        return player == null || player.isBlank() ? "Origin · " + source : "Generated for " + player + " · " + source;
    }
}
