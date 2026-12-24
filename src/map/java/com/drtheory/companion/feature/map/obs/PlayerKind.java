package com.drtheory.companion.feature.map.obs;

import com.drtheory.companion.core.text.Strip;
import java.util.regex.Pattern;

/**
 * Real player or NPC. Dungeon Realms' NPCs (quest givers, smiths, guards) are {@code minecraft:player} entities (Citizens
 * style), so the entity type cannot tell them apart; the tab list can.
 * <p>
 * The rule ({@link #classify}): DR's tab list does not list everyone, so a player entity is a real {@link #PLAYER} when it
 * is listed, carries a class level tag on its plate, or has a valid Minecraft username as profile name; otherwise (spaces,
 * glyphs, a role line like "Vendor" or "Guild NPC" on the plate) it is an {@link #NPC}. A UUID of version 2 stays an NPC
 * (UUID versions do not help otherwise: DR's NPCs and players are both version 4). Pure (no Minecraft types).
 */
public enum PlayerKind {
    PLAYER,
    NPC;

    /** The UUID version Citizens-style NPCs carry. */
    public static final int NPC_UUID_VERSION = 2;

    private static final Pattern USERNAME = Pattern.compile("^[A-Za-z0-9_]{3,16}$");
    private static final Pattern LEVEL_TAG = Pattern.compile("\\[Lv \\d+ [A-Z]{3}]");
    private static final Pattern ROLE = Pattern.compile(
            "\\b(NPC|Vendor|Merchant|Guard|Trainer|Banker|Quest|Smith|Master|Registrar)\\b", Pattern.CASE_INSENSITIVE);

    /** Tab-list and UUID only (no name or plate information). */
    public static PlayerKind classify(boolean listedInTab, int uuidVersion) {
        return classify(listedInTab, uuidVersion, null, null);
    }

    /**
     * DR's tab list does not list everyone, so the profile name and the nameplate decide too: a version-2 UUID is an NPC;
     * a listed entry or a class level tag ({@code [Lv 20 REV]}) on the plate is a player; a plate whose second line names
     * a role ("Vendor", "Guild NPC") is an NPC; else a profile name that is a valid Minecraft username (no spaces or
     * glyphs) is a player, anything else an NPC.
     *
     * @param profileName the game profile name, or null when unknown (then only the tab list decides)
     * @param plate       text of the nameplate text display riding the entity, or null
     */
    public static PlayerKind classify(boolean listedInTab, int uuidVersion, String profileName, String plate) {
        if (uuidVersion == NPC_UUID_VERSION) return NPC;
        if (listedInTab) return PLAYER;
        if (plate != null && LEVEL_TAG.matcher(Strip.strip(plate)).find()) return PLAYER;
        if (plate != null) {
            String[] lines = Strip.strip(plate).split("\\R");
            if (lines.length > 1 && ROLE.matcher(lines[1]).find()) return NPC;
        }
        if (profileName == null) return NPC;
        return USERNAME.matcher(profileName).matches() ? PLAYER : NPC;
    }

    /**
     * An NPC's display name: the first readable line of its DR nameplate text display, else its custom name, else the
     * profile name. A line loses leading symbols and colour codes ("☣ Blacksmith" gives "Blacksmith").
     *
     * @param plate  text of a nameplate text display riding the NPC (may be several lines), or null
     * @param custom the entity's custom name, or null
     * @param profile the game profile name (always something, often a placeholder)
     */
    public static String npcName(String plate, String custom, String profile) {
        String n = firstLine(plate);
        if (n.isEmpty()) n = firstLine(custom);
        return n.isEmpty() ? (profile == null ? "" : profile.trim()) : n;
    }

    /** An NPC's role: the second readable line of its plate ("Vendor", "Guild NPC"), or "" when there is none. */
    public static String npcRole(String plate) {
        if (plate == null) return "";
        int seen = 0;
        for (String line : plate.split("\\R")) {
            String t = Strip.strip(line)
                    .replaceAll("[\\uE000-\\uF8FF]", "")
                    .replaceFirst("^[^\\p{L}\\p{N}]+", "")
                    .trim();
            if (!t.isEmpty() && ++seen == 2) return t;
        }
        return "";
    }

    private static String firstLine(String raw) {
        if (raw == null) return "";
        for (String line : raw.split("\\R")) {
            String t = Strip.strip(line)
                    .replaceAll("[\\uE000-\\uF8FF]", "")
                    .replaceFirst("^[^\\p{L}\\p{N}]+", "")
                    .trim();
            if (!t.isEmpty()) return t;
        }
        return "";
    }
}
