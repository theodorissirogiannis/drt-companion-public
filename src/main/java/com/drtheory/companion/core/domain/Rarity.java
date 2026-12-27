package com.drtheory.companion.core.domain;

import java.util.List;
import java.util.Locale;

/**
 * An item rarity as the server names it in the item's {@code rarity} tag ({@code COMMON} ... {@code LEGENDARY}, with
 * {@code mythic=1} / {@code 2} giving {@link #MYTHIC} / {@link #RED_MYTHIC}). The legacy colour code and the number
 * of bars live here; the RGB colour is {@code Theme.rarity}.
 */
public enum Rarity {
    COMMON('7', 1, "Common"),
    UNCOMMON('a', 2, "Uncommon"),
    RARE('b', 3, "Rare"),
    EPIC('5', 4, "Epic"),
    LEGENDARY('e', 5, "Legendary"),
    MYTHIC('6', 5, "Mythic"),
    RED_MYTHIC('4', 5, "Red Mythic");

    /** The five rarities gear and shop items come in, lowest first. */
    public static final List<Rarity> GEAR = List.of(COMMON, UNCOMMON, RARE, EPIC, LEGENDARY);

    /** The gear rarities plus Mythic, the six the shop filters and the dry-streak lists offer. */
    public static final List<Rarity> LISTED = List.of(COMMON, UNCOMMON, RARE, EPIC, LEGENDARY, MYTHIC);

    private final char code;
    private final int rank;
    private final String display;

    Rarity(char code, int rank, String display) {
        this.code = code;
        this.rank = rank;
        this.display = display;
    }

    /** The legacy colour code (the character after the section sign). */
    public char code() {
        return code;
    }

    /** 1 (Common) to 5 (Legendary) filled bars; the mythics are full. */
    public int rank() {
        return rank;
    }

    /** "Common", "Red Mythic", ... */
    public String display() {
        return display;
    }

    /** The upper-case names ({@code "COMMON"} ...) of these rarities, in order. */
    public static List<String> names(List<Rarity> rarities) {
        return rarities.stream().map(Rarity::name).toList();
    }

    /** The first letter of the display name (C U R E L M), as the grade bar shows it. */
    public char letter() {
        return display.charAt(0);
    }

    /**
     * The rarity an altar takes four pieces of to make this one: Uncommon, Rare and Epic have one; Common, Legendary and
     * the mythics do not (null).
     */
    public Rarity below() {
        int i = GEAR.indexOf(this);
        return i >= 1 && i <= 3 ? GEAR.get(i - 1) : null;
    }

    /** The rarity with this upper-case name ({@code "EPIC"}, {@code "RED_MYTHIC"}); null for anything else. */
    public static Rarity parse(String name) {
        if (name == null) return null;
        for (Rarity r : values()) if (r.name().equals(name)) return r;
        return null;
    }

    /** The rarity's colour code; {@code '7'} (grey) for null or a name that is not a rarity. */
    public static char codeOf(String name) {
        Rarity r = parse(name);
        return r == null ? '7' : r.code;
    }

    /** The bars to draw: 0 for null, the rank for a rarity, 5 for any other name (today's behaviour). */
    public static int rankOf(String name) {
        if (name == null) return 0;
        Rarity r = parse(name);
        return r == null ? 5 : r.rank;
    }

    /** The name to show: "" for null, {@link #display()} for a rarity, else the name with only its first letter kept. */
    public static String displayOf(String name) {
        if (name == null || name.isEmpty()) return "";
        Rarity r = parse(name);
        return r != null ? r.display : name.charAt(0) + name.substring(1).toLowerCase(Locale.ROOT);
    }

    /** The rarity name an item shows: {@code mythic=1} is MYTHIC, {@code mythic=2} RED_MYTHIC, else the item's {@code rarity} tag. */
    public static String effective(int mythic, String rarityTag) {
        return mythic == 2 ? "RED_MYTHIC" : mythic == 1 ? "MYTHIC" : rarityTag;
    }

    /** The id of the tooltip frame DR's resource pack draws for this rarity name, or null for a name that is not a rarity. */
    public static String tooltipStyleOf(String name) {
        Rarity r = parse(name);
        if (r == null) return null;
        return "minecraft:" + (r == RED_MYTHIC ? "mythic_ultimate" : r.name().toLowerCase(Locale.ROOT));
    }
}
