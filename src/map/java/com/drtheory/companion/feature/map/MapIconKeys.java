package com.drtheory.companion.feature.map;

import com.drtheory.companion.feature.map.markers.MarkerGroup;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Which picture stands for what on the map, as data. Nothing is bundled: every icon is drawn from the game itself, either as a
 * crop of a vanilla entity texture ({@link Tex}, the mob heads), several crops over each other ({@link Layers}: witch, slime, magma cube), as a model the game draws ({@link Fish}, the ponds) or as a vanilla item ({@link Item}, the markers). This is the
 * single table; {@code view.MapIcons} only draws what it names. Pure (no Minecraft types) so the table is unit-tested.
 * <ul>
 * <li>Mobs: the face of the entity type ({@link #mobHead}); types without a face of their own map to the nearest one
 *     (stray / bogged to Skeleton, husk / drowned / zombie villager to Zombie, endermite to DR's Voidling), anything else to Skeleton.</li>
 * <li>Static markers: one item per group ({@link #group}). Ores are not here: each of DR's ten ores is drawn as its own
 *     native Minecraft block item (see {@code OreTypes}), so the deepslate and plain variants all look alike.</li>
 * <li>Ponds: a tropical fish by tier ({@link #fish}); chests: {@link #CHEST} plus a corner badge by type ({@link #chestBadge}).</li>
 * </ul>
 * {@code Theme.tierGlow} is the colour of the glow round an icon per tier (T1..T5); no tier is neutral grey.
 */
public final class MapIconKeys {

    /** What the map draws for one thing: a crop of a game texture, a game item or a game model. */
    public sealed interface Icon permits Tex, Item, Layers, Fish {}

    /**
     * A crop of a game texture under the {@code minecraft} namespace: {@code path} is the resource path, the region is {@code w} x
     * {@code h} px at ({@code u}, {@code v}) of a texture of {@code texW} x {@code texH}.
     */
    public record Tex(String path, int u, int v, int w, int h, int texW, int texH) implements Icon {}

    /** One crop of a {@link Layers} icon: {@code tex} drawn at ({@code dx}, {@code dy}) face pixels from the box's top left. */
    public record Layer(Tex tex, int dx, int dy) {}

    /**
     * A named vanilla tropical fish, drawn by the game's own entity renderer: {@code name} is its in-game name and {@code commonIndex}
     * its place in {@code TropicalFish.COMMON_VARIANTS} (the number of its {@code entity.minecraft.tropical_fish.predefined.<n>} lang key).
     */
    public record Fish(String name, int commonIndex) implements Icon {}

    /**
     * Several crops drawn over each other in a box of {@code w} x {@code h} face pixels (the first layer at the bottom): a model seen
     * from the front, such as a witch (head, nose, hat).
     */
    public record Layers(List<Layer> layers, int w, int h) implements Icon {
        public Layers {
            layers = List.copyOf(layers);
        }
    }

    /** A game item, drawn as the inventory draws it; {@code id} is its registry id ("minecraft:chest"). */
    public record Item(String id) implements Icon {}

    private static final Tex SKELETON = head("skeleton/skeleton", 8, 8, 8, 8, 64, 32);
    private static final Tex ZOMBIE = head("zombie/zombie", 8, 8, 8, 8, 64, 64);
    private static final Tex ZOMBIFIED_PIGLIN = head("piglin/zombified_piglin", 8, 8, 10, 8, 64, 64);
    /** The endermite's face: front of its first body segment (4 x 3 px with the red eye); DR's Voidlings, Void Rats and Void Spawn are endermites. */
    private static final Tex ENDERMITE = head("endermite/endermite", 2, 2, 4, 3, 64, 32);

    /**
     * The witch from the front, from {@code WitchModel} (64 x 128): the villager head (8 x 10, front at 8,8), the nose (2 x 4, front at
     * 26,2, 1 px under the chin line) and the hat's brim (10 x 2), cone (7 x 4) and upper cone (4 x 4), each leaning a little as in the model.
     */
    private static final Icon WITCH = new Layers(
            List.of(
                    new Layer(head("witch/witch", 8, 8, 8, 10, 64, 128), 1, 8),
                    new Layer(head("witch/witch", 26, 2, 2, 4, 64, 128), 4, 15),
                    new Layer(head("witch/witch", 10, 74, 10, 2, 64, 128), 0, 8),
                    new Layer(head("witch/witch", 7, 83, 7, 4, 64, 128), 2, 4),
                    new Layer(head("witch/witch", 4, 91, 4, 4, 64, 128), 4, 0)),
            10,
            19);

    /**
     * The slime from the front, from {@code SlimeModel}: the inner cube (6 x 6, front at 6,22), the translucent outer cube (8 x 8, front at 8,8, 70% opaque), then its
     * eyes (2 x 2 at 34,2 and 34,6) and mouth (1 x 1 at 33,9), drawn over the outer cube because at map size they would hardly show through it.
     */
    private static final Icon SLIME = new Layers(
            List.of(
                    new Layer(head("slime/slime", 6, 22, 6, 6, 64, 32), 1, 1),
                    new Layer(head("slime/slime", 8, 8, 8, 8, 64, 32), 0, 0),
                    new Layer(head("slime/slime", 34, 2, 2, 2, 64, 32), 1, 2),
                    new Layer(head("slime/slime", 34, 6, 2, 2, 64, 32), 5, 2),
                    new Layer(head("slime/slime", 33, 9, 1, 1, 64, 32), 4, 5)),
            8,
            8);

    /**
     * The magma cube from the front, from {@code MagmaCubeModel}: its 8 stacked 8 x 1 slices, each at its own texture offset (the glowing
     * core inside is hidden by them).
     */
    private static final Icon MAGMA_CUBE = new Layers(
            List.of(
                    magmaSlice(0, 0, 0),
                    magmaSlice(1, 0, 9),
                    magmaSlice(2, 0, 18),
                    magmaSlice(3, 0, 27),
                    magmaSlice(4, 32, 0),
                    magmaSlice(5, 32, 9),
                    magmaSlice(6, 32, 18),
                    magmaSlice(7, 32, 27)),
            8,
            8);

    private static final Map<String, Icon> MOBS = Map.ofEntries(
            Map.entry("skeleton", SKELETON),
            Map.entry("stray", SKELETON),
            Map.entry("bogged", SKELETON),
            Map.entry("zombie", ZOMBIE),
            Map.entry("husk", ZOMBIE),
            Map.entry("drowned", ZOMBIE),
            Map.entry("zombie_villager", ZOMBIE),
            Map.entry("cave_spider", head("spider/cave_spider", 40, 12, 8, 8, 64, 32)),
            Map.entry("spider", head("spider/spider", 40, 12, 8, 8, 64, 32)),
            Map.entry("silverfish", head("silverfish/silverfish", 2, 2, 3, 2, 64, 32)),
            Map.entry("slime", SLIME),
            Map.entry("magma_cube", MAGMA_CUBE),
            Map.entry("zombified_piglin", ZOMBIFIED_PIGLIN),
            Map.entry("zombie_pigman", ZOMBIFIED_PIGLIN),
            Map.entry("wither_skeleton", head("skeleton/wither_skeleton", 8, 8, 8, 8, 64, 32)),
            Map.entry("blaze", head("blaze/blaze", 8, 8, 8, 8, 64, 32)),
            Map.entry("witch", WITCH),
            Map.entry("enderman", head("enderman/enderman", 8, 8, 8, 8, 64, 32)),
            Map.entry("endermite", ENDERMITE),
            Map.entry("wolf", head("wolf/wolf", 4, 4, 6, 6, 64, 32)),
            Map.entry("iron_golem", head("iron_golem/iron_golem", 8, 8, 8, 10, 128, 128)));

    public static final Icon CHEST = item("chest");
    /**
     * The pond fish by tier: the game's own named tropical fish, drawn by the game's renderer ({@link Fish}); {@code TropicalFish.COMMON_VARIANTS}
     * lists them in the order of the lang keys {@code entity.minecraft.tropical_fish.predefined.<n>}. Unknown and T1 Black Tang (1), T2 Queen
     * Angelfish (13), T3 Moorish Idol (10), T4 Cichlid (4), T5 Yellow Tang (21).
     */
    private static final Icon[] FISH = {
        new Fish("Black Tang", 1), // unknown
        new Fish("Black Tang", 1), // T1
        new Fish("Queen Angelfish", 13),
        new Fish("Moorish Idol", 10),
        new Fish("Cichlid", 4),
        new Fish("Yellow Tang", 21)
    };

    private static final Map<MarkerGroup, Icon> GROUPS = Map.ofEntries(
            Map.entry(MarkerGroup.DUNGEONS, item("skull_banner_pattern")),
            Map.entry(MarkerGroup.RIFTS, item("end_rod")),
            Map.entry(MarkerGroup.ALTARS, item("end_portal_frame")),
            Map.entry(MarkerGroup.HEARTHSTONES, item("quartz")),
            Map.entry(MarkerGroup.MOBS, SKELETON),
            Map.entry(MarkerGroup.ELITES, SKELETON),
            Map.entry(MarkerGroup.PONDS, FISH[0]),
            Map.entry(MarkerGroup.NAMED_ELITES, item("wither_skeleton_skull")),
            Map.entry(MarkerGroup.OUTPOSTS, item("black_banner")),
            Map.entry(MarkerGroup.POIS, item("nether_star")),
            Map.entry(MarkerGroup.BEACONS, item("beacon")), // the beam colour is a ring drawn round it
            Map.entry(MarkerGroup.CONQUESTS, item("field_masoned_banner_pattern")));
    private static final Map<String, Icon> BADGES = Map.of(
            "food", item("bread"),
            "normal", item("chest"),
            "elite", item("ender_chest"),
            "misc", item("writable_book")); // the Miscellaneous chests

    private static Tex head(String entity, int u, int v, int w, int h, int texW, int texH) {
        return new Tex("textures/entity/" + entity + ".png", u, v, w, h, texW, texH);
    }

    private static Layer magmaSlice(int i, int u, int v) {
        return new Layer(head("slime/magmacube", 8 + u, 8 + v, 8, 1, 64, 64), 0, i);
    }

    private static Item item(String name) {
        return new Item("minecraft:" + name);
    }

    /** The head for an entity type id ("minecraft:zombie" or "zombie"); never null (unknown / null = Skeleton, as the webapp). */
    public static Icon mobHead(String type) {
        if (type == null) return SKELETON;
        String t = type.toLowerCase(Locale.ROOT);
        int c = t.indexOf(':');
        return MOBS.getOrDefault(c >= 0 ? t.substring(c + 1) : t, SKELETON);
    }

    /** The marker icon of a group (never null for the six marker groups; null for {@link MarkerGroup#ORES}, drawn per type). */
    public static Icon group(MarkerGroup g) {
        return GROUPS.get(g);
    }

    /** The pond fish by pond tier: T1 Black Tang, T2 Queen Angelfish, T3 Moorish Idol, T4 Cichlid, T5 Yellow Tang; unknown = Black Tang. */
    public static Icon fish(int tier) {
        return FISH[tier >= 1 && tier <= 5 ? tier : 0];
    }

    /** The corner badge of a chest type ("food", "normal", "elite", "misc"); null for an unknown type (the chest is drawn without a badge). */
    public static Icon chestBadge(String type) {
        return type == null ? null : BADGES.get(type);
    }

    /** "minecraft:cave_spider" -> "Cave spider" (a mob type for a tooltip); "" for null. */
    public static String typeLabel(String type) {
        if (type == null || type.isEmpty()) return "";
        int c = type.indexOf(':');
        String t = (c >= 0 ? type.substring(c + 1) : type).replace('_', ' ');
        return t.isEmpty() ? "" : Character.toUpperCase(t.charAt(0)) + t.substring(1);
    }

    /** Every icon the table names. */
    public static List<Icon> all() {
        Set<Icon> s = new LinkedHashSet<>(MOBS.values());
        s.add(CHEST);
        s.addAll(List.of(FISH));
        s.addAll(GROUPS.values());
        s.addAll(BADGES.values());
        return List.copyOf(s);
    }

    private MapIconKeys() {}
}
