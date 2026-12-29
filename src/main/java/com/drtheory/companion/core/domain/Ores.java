package com.drtheory.companion.core.domain;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * The ores of Dungeon Realms and which blocks they are. Pure (no Minecraft types). DR has exactly ten, each one block id
 * with a tier (the wiki's "ores" section, {@code assets/drtcompanion/wiki/wiki.json}; {@code OresTest} checks this table
 * against that file): a Metal is the deepslate variant of a vanilla ore, a Gemstone the plain one, so the vanilla name says
 * nothing ({@code minecraft:iron_ore} is Amethyst, {@code minecraft:deepslate_iron_ore} is Iron). Every other block, vanilla
 * ores included, is no ore for the map.
 * <p>
 * The <b>type</b> of an ore is its block id path ({@code deepslate_coal_ore}): it names the exact block (so the map draws
 * that block's own item), keys the filter switches ({@code map.markers.ore.<type>}) and is what a vein stores. {@link #name}
 * is the DR name ("Copper Ore"), {@link #tier} the DR tier.
 */
public final class Ores {

    /** One DR ore: its type (block id path), DR name, tier and kind. */
    public record Ore(String type, String name, int tier, String kind) {}

    /** The ten ores in wiki order (tier, metal then gemstone). */
    public static final List<Ore> ORES = List.of(
            new Ore("deepslate_coal_ore", "Copper Ore", 1, "Metal"),
            new Ore("coal_ore", "Coal Ore", 1, "Gemstone"),
            new Ore("deepslate_emerald_ore", "Tin Ore", 2, "Metal"),
            new Ore("emerald_ore", "Emerald Ore", 2, "Gemstone"),
            new Ore("deepslate_iron_ore", "Iron Ore", 3, "Metal"),
            new Ore("iron_ore", "Amethyst Ore", 3, "Gemstone"),
            new Ore("deepslate_diamond_ore", "Mithril Ore", 4, "Metal"),
            new Ore("diamond_ore", "Lapis Lazuli Ore", 4, "Gemstone"),
            new Ore("deepslate_gold_ore", "Orichalcum Ore", 5, "Metal"),
            new Ore("gold_ore", "Hellstar Ore", 5, "Gemstone"));

    /** The types, in {@link #ORES} order (what the filter panel lists). */
    public static final List<String> TYPES = ORES.stream().map(Ore::type).toList();

    private static final Map<String, Ore> BY_TYPE =
            ORES.stream().collect(Collectors.toUnmodifiableMap(Ore::type, o -> o));

    /** The ore type of the block with this registry id ("minecraft:iron_ore" or "iron_ore"), or null when it is no DR ore. */
    public static String typeOf(String id) {
        if (id == null) return null;
        String full = id.toLowerCase(Locale.ROOT);
        int colon = full.indexOf(':');
        if (colon >= 0 && !"minecraft".equals(full.substring(0, colon))) return null;
        String path = colon >= 0 ? full.substring(colon + 1) : full;
        return BY_TYPE.containsKey(path) ? path : null;
    }

    public static boolean isOre(String id) {
        return typeOf(id) != null;
    }

    /** The ore of a type, or null (an unknown type). */
    public static Ore of(String type) {
        return type == null ? null : BY_TYPE.get(type);
    }

    /** The DR tier of an ore type, 0 when unknown. */
    public static int tier(String type) {
        Ore o = of(type);
        return o == null ? 0 : o.tier();
    }

    /** A profession item can omit its tier tag. Its DR ore name still identifies the tier. */
    public static int tierOfName(int itemTier, String name) {
        if (itemTier >= 1 && itemTier <= 5) return itemTier;
        if (name != null) for (Ore ore : ORES) if (ore.name().equalsIgnoreCase(name.trim())) return ore.tier();
        return 0;
    }

    /** The shop catalog's id of an ore: its DR name without " Ore", upper-cased with underscores ("LAPIS_LAZULI"). */
    public static String shopKey(Ore o) {
        return label(o.type()).toUpperCase(Locale.ROOT).replace(' ', '_');
    }

    /** The DR tier of an ore by its shop catalog id ("HELLSTAR" is 5), 0 when unknown. */
    public static int tierOfShopKey(String key) {
        if (key == null) return 0;
        for (Ore o : ORES) if (shopKey(o).equals(key)) return o.tier();
        return 0;
    }

    /** The ores as the marker menu lists them: by tier, the Gemstone (plain block) before the Metal. */
    public static List<Ore> menuOrder() {
        List<Ore> out = new ArrayList<>();
        for (int t = 1; t <= 5; t++) {
            for (Ore o : ORES) if (o.tier() == t && "Gemstone".equals(o.kind())) out.add(o);
            for (Ore o : ORES) if (o.tier() == t && "Metal".equals(o.kind())) out.add(o);
        }
        return List.copyOf(out);
    }

    /** "minecraft:" + the type: the block (and item) id of the ore. */
    public static String blockId(String type) {
        return "minecraft:" + type;
    }

    /** The DR name without " Ore" ("Copper", "Lapis Lazuli"); an unknown type is spelled out from its id. */
    public static String label(String type) {
        Ore o = of(type);
        if (o != null)
            return o.name().endsWith(" Ore") ? o.name().substring(0, o.name().length() - 4) : o.name();
        if (type == null || type.isEmpty()) return "Ore";
        String t = type.replace('_', ' ');
        return Character.toUpperCase(t.charAt(0)) + t.substring(1);
    }

    private Ores() {}
}
