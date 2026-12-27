package com.drtheory.companion.feature.wiki.model;

import com.drtheory.companion.core.domain.Rarity;
import com.drtheory.companion.core.domain.world.WorldCatalog;
import java.util.ArrayList;
import java.util.List;

/**
 * The item tooltip of a named elite's mythic piece, as DR shows it in the inventory: the coloured name, the base stats, the
 * bonus stats, the rarity line and the flavour line. {@code red} is the Red Mythic (after an Orb of Transcendence): its base
 * stats, the word "Mythic" dark red and the frame DR draws for a Red Mythic. Lines use legacy colour codes.
 */
public record WikiTip(String name, List<String> lines, String style, String icon) {

    /** The Mythic tooltip of {@code it}. */
    public static WikiTip mythic(WorldCatalog.EliteItem it) {
        return build(it, false);
    }

    /** The Red Mythic tooltip of {@code it}, or null for a piece with no red variant. */
    public static WikiTip red(WorldCatalog.EliteItem it) {
        return it.red() == null ? null : build(it, true);
    }

    private static WikiTip build(WorldCatalog.EliteItem it, boolean red) {
        List<String> out = new ArrayList<>();
        for (String s : red ? it.red().base() : it.base()) out.add("§7" + s);
        for (String s : it.bonus()) out.add("§c" + s);
        String rarity = it.rarity();
        out.add(red && rarity.startsWith("Mythic") ? "§4Mythic§7" + rarity.substring(6) : "§6" + rarity);
        if (!it.flavor().isEmpty()) out.add("§8§o" + it.flavor());
        String style = Rarity.tooltipStyleOf(red ? "RED_MYTHIC" : "MYTHIC");
        return new WikiTip("§" + it.colour() + it.name(), List.copyOf(out), style, it.id());
    }
}
