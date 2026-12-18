package com.drtheory.companion.feature.map.obs;

import com.drtheory.companion.core.text.Strip;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Which living entities count as DR mobs, pure (no Minecraft types). DR's mobs use vanilla types of every kind: a bandit is
 * a skeleton, but a "Loyal Wolf" is a wolf and an "Altar Guardian" an iron golem, so the class (hostile or not) says
 * nothing. A mob is any non-player living entity that carries a DR name (the nameplate text display riding it, or a custom
 * name with a colour or a level), except the ones that only look like mobs: armor stands, mounts (DR shows "Adventurer's
 * Horse" as a horse), villager-type NPCs, tropical fish (the pond tracker's), displays, items and players (DR's NPCs, see
 * {@link PlayerKind}).
 */
public final class MobRule {

    private static final Pattern LEVEL_TAG_ANYWHERE = Pattern.compile("(?s).*\\[Lv\\.? ?\\d+.*");

    /** Types that are never mobs, whatever their name. */
    private static final Set<String> EXCLUDED = Set.of(
            "minecraft:player",
            "minecraft:armor_stand",
            "minecraft:tropical_fish",
            "minecraft:villager",
            "minecraft:wandering_trader",
            "minecraft:horse",
            "minecraft:donkey",
            "minecraft:mule",
            "minecraft:skeleton_horse",
            "minecraft:zombie_horse",
            "minecraft:camel",
            "minecraft:camel_husk",
            "minecraft:llama",
            "minecraft:trader_llama",
            "minecraft:happy_ghast",
            "minecraft:nautilus",
            "minecraft:zombie_nautilus",
            "minecraft:text_display",
            "minecraft:item_display",
            "minecraft:block_display",
            "minecraft:item",
            "minecraft:interaction");

    /**
     * Whether an entity is a mob.
     *
     * @param typeId     the entity type id ("minecraft:wolf")
     * @param isMount    an {@code AbstractHorse} or other rideable mount class (the type ids are excluded too)
     * @param hasPlate   a DR nameplate text display rides it
     * @param customName its custom name as plain text ("Loyal Wolf"), null when none
     * @param styled     the name carries a colour (a client name has no section signs; its style has the colour)
     */
    public static boolean isMob(String typeId, boolean isMount, boolean hasPlate, String customName, boolean styled) {
        if (typeId == null || isMount || EXCLUDED.contains(typeId)) return false;
        return hasPlate || hasDrName(customName, styled);
    }

    /** A custom name that looks like DR's: it has a letter and a colour (or section-sign code) or a level ("[Lv 15]"). */
    public static boolean hasDrName(String name, boolean styled) {
        if (name == null || name.isBlank()) return false;
        String text = Strip.strip(name);
        boolean letter = false;
        for (int i = 0; i < text.length(); i++)
            if (Character.isLetter(text.charAt(i))) {
                letter = true;
                break;
            }
        if (!letter) return false;
        return styled
                || name.indexOf('§') >= 0
                || LEVEL_TAG_ANYWHERE.matcher(name).matches();
    }

    private MobRule() {}
}
