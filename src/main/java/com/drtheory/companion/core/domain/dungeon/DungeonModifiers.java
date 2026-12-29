package com.drtheory.companion.core.domain.dungeon;

import com.drtheory.companion.core.io.BundledJson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * The Dungeoneer's modifiers as the bundled {@code assets/drtcompanion/wiki/dungeons.json} lists them (written by
 * {@code scripts/wiki/gen_dungeons.py}): the wiki shows them as text, the Dungeon module builds keys from them
 * ({@link #forTier}). A broken resource leaves the list empty rather than breaking the game.
 */
public final class DungeonModifiers {

    private static final String RESOURCE = "/assets/drtcompanion/wiki/dungeons.json";

    /**
     * A Dungeoneer modifier: loot = the loot multiplier one stack adds, damage = the % all monsters' damage rises; difficulty = low / medium /
     * high / very_high as the DRT webapp rates it; boss only on the T5-only ones.
     */
    public record Modifier(
            String name,
            double loot,
            String effect,
            int damage,
            int stack,
            String rarity,
            String difficulty,
            @Nullable String boss) {}

    /** The price of a modifier, the ones every dungeon offers and the ones only tier 5 offers. */
    public record Modifiers(String price, List<Modifier> common, List<Modifier> t5) {}

    private static @Nullable Modifiers bundled;

    private DungeonModifiers() {}

    /** The modifiers of the bundled file, read once. */
    public static synchronized Modifiers bundled() {
        if (bundled == null)
            bundled = BundledJson.read(
                    RESOURCE,
                    t -> parse(com.google.gson.JsonParser.parseString(t)
                            .getAsJsonObject()
                            .getAsJsonObject("modifiers")),
                    new Modifiers("", List.of(), List.of()));
        return bundled;
    }

    /** The {@code modifiers} object of {@code dungeons.json}. */
    public static Modifiers parse(JsonObject m) {
        return new Modifiers(
                m.get("price").getAsString(), mods(m.getAsJsonArray("common")), mods(m.getAsJsonArray("t5")));
    }

    private static List<Modifier> mods(JsonArray a) {
        List<Modifier> out = new ArrayList<>();
        for (JsonElement e : a) {
            JsonObject o = e.getAsJsonObject();
            out.add(new Modifier(
                    o.get("name").getAsString(),
                    o.get("loot").getAsDouble(),
                    o.get("effect").getAsString(),
                    o.get("damage").getAsInt(),
                    o.get("stack").getAsInt(),
                    o.get("rarity").getAsString(),
                    o.get("difficulty").getAsString(),
                    o.has("boss") ? o.get("boss").getAsString() : null));
        }
        return out;
    }

    /** A modifier as the key builder knows it. */
    public static DungeonModifier of(Modifier m) {
        return new DungeonModifier(
                DungeonModifier.typeOf(m.name()),
                m.name(),
                m.loot(),
                m.damage(),
                m.stack(),
                m.rarity(),
                m.difficulty(),
                m.effect());
    }

    /** Every modifier a dungeon of {@code tier} offers (the common ones, and the tier 5 ones in tier 5). */
    public static List<DungeonModifier> forTier(int tier) {
        Modifiers m = bundled();
        List<DungeonModifier> out = new ArrayList<>();
        for (Modifier w : m.common()) out.add(of(w));
        if (tier == 5) for (Modifier w : m.t5()) out.add(of(w));
        return out;
    }
}
