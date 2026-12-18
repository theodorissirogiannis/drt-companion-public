package com.drtheory.companion.platform.item;

import com.drtheory.companion.core.domain.Rarity;
import com.drtheory.companion.core.io.Json;
import com.drtheory.companion.core.text.Parse;
import com.drtheory.companion.core.text.Strip;
import com.drtheory.companion.platform.text.Legacy;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.ByteArrayTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;

/**
 * Immutable capture of one ItemStack (Minecraft 26.3): identity key, hashes, display text and DR's custom data.
 *
 * Items no longer carry free-form NBT; plugin data lives in the {@code minecraft:custom_data} component. Paper plugins
 * often nest it under {@code PublicBukkitValues} with a {@code plugin:} namespace, so {@link #tag} is a flattened DR
 * view: root keys of custom_data plus PublicBukkitValues entries with the namespace stripped. The untouched
 * custom_data is kept in {@link #rawTag} and the full component patch is logged too — after the server update the
 * layout must be re-verified from a capture (FINDINGS.md).
 */
public final class ItemRecord {

    public final String itemId;
    public final int meta; // damage value (was metadata in 1.12)
    public final int count;
    /** Durability changes on use; it must not change the item's identity. */
    public final boolean damageable;

    public final String name; // legacy §-coded hover name
    /** A 1-count copy for HUD icons. */
    public final ItemStack icon;

    public final List<String> lore; // legacy §-coded lore lines
    public final CompoundTag tag; // flattened DR view (see class doc), null when no custom data
    public final CompoundTag rawTag; // custom_data exactly as received
    public final String components; // full component patch (discovery)
    public final String snbt;
    public final String nbtHash;
    public final List<DrHints.Hit> hints;
    public final String dupe;
    /** sha1 of the DR view without volatile keys (durability, tool xp) — "did the item really change". */
    public final String semHash;

    public final String drType;
    public final int tier;
    public final String rarity;
    public final int xp;

    /** Change during normal use, so they must not count as the item being modified (26.3 capture: 4,174 of 4,196
     *  "modified" rows were dr:durability ticking down; pouches change gem_value as they fill). */
    private static final String[] VOLATILE_KEYS = {"durability", "xp", "mob_kills", "player_kills"};

    public ItemRecord(ItemStack stack) {
        this.itemId = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        this.damageable = stack.isDamageableItem();
        this.meta = damageable ? stack.getDamageValue() : 0;
        this.count = stack.getCount();
        this.name = Legacy.of(stack.getHoverName());
        this.icon = stack.copy();
        this.icon.setCount(1);
        CustomData cd = stack.get(DataComponents.CUSTOM_DATA);
        this.rawTag = cd == null || cd.isEmpty() ? null : cd.copyTag();
        this.tag = rawTag == null ? null : flatten(rawTag);
        String patch;
        try {
            patch = stack.getComponentsPatch().toString();
        } catch (Exception e) {
            patch = null;
        }
        this.components = patch;
        this.snbt = rawTag != null ? rawTag.toString() : "";
        this.nbtHash = sha1(snbt);
        this.lore = readLore(stack);
        this.hints = DrHints.find(tag);
        String d = str(DrTags.DUPE);
        this.dupe = d != null ? d : DrHints.first(hints, "dupe");
        this.drType = str(DrTags.TYPE);
        this.tier = num(DrTags.TIER, 0);
        this.rarity = str(DrTags.RARITY);
        this.xp = num(DrTags.XP, -1);
        if (tag != null) {
            // Hash the flattened keys only: the nested PublicBukkitValues copy still holds dr:durability etc.
            CompoundTag sem = tag.copy();
            sem.remove("PublicBukkitValues");
            for (String k : VOLATILE_KEYS) sem.remove(k);
            if ("GEM_POUCH".equals(drType)) sem.remove(DrTags.GEM_VALUE);
            this.semHash = sha1(sem.toString());
        } else {
            this.semHash = nbtHash;
        }
    }

    /** custom_data root keys + PublicBukkitValues entries with "plugin:" stripped (root wins on clashes). */
    static CompoundTag flatten(CompoundTag raw) {
        CompoundTag out = raw.copy();
        CompoundTag pbv = raw.getCompoundOrEmpty("PublicBukkitValues");
        for (String k : pbv.keySet()) {
            int i = k.indexOf(':');
            String key = i >= 0 ? k.substring(i + 1) : k;
            if (!out.contains(key)) out.put(key, pbv.get(k).copy());
        }
        return out;
    }

    public long originAgeMs(long now) {
        Long ts = DrHints.originTimestampMs(str(DrTags.ORIGIN));
        return ts == null ? -1 : Math.max(0, now - ts);
    }

    /** mythic=1 -> MYTHIC (gold), mythic=2 -> RED_MYTHIC (dark red, transcendence), else the NBT rarity. */
    public String effectiveRarity() {
        return Rarity.effective(num(DrTags.MYTHIC, 0), rarity);
    }

    /** DR string ({@link DrTags.Order#ITEM_RECORD}), or null. camelCase keys also match their 26.3 snake_case name (keyType → key_type). */
    public String str(String key) {
        return get(key) instanceof StringTag st ? st.value() : null;
    }

    /** DR int (any numeric type; numeric strings accepted), or the fallback. */
    public int num(String key, int fallback) {
        Tag t = get(key);
        if (t instanceof NumericTag n) return n.intValue();
        if (t instanceof StringTag st) return Parse.intOf(st.value().trim()).orElse(fallback);
        return fallback;
    }

    /** {@link DrTags.Order#ITEM_RECORD} with the snake_case alias (1.12 keys were camelCase: keyType, tabletType, gemValue, fishType…). */
    private Tag get(String key) {
        Tag t = DrTags.get(rawTag, key, DrTags.Order.ITEM_RECORD);
        if (t == null) {
            String snake = key.replaceAll("([a-z0-9])([A-Z])", "$1_$2").toLowerCase(Locale.ROOT);
            if (!snake.equals(key)) t = DrTags.get(rawTag, snake, DrTags.Order.ITEM_RECORD);
        }
        if (t == null && key.equals("enchant")) t = DrTags.get(rawTag, DrTags.ENCHANT_LEVEL, DrTags.Order.ITEM_RECORD);
        return t;
    }

    /**
     * Decoded doubles of one section ("modifiers" = permanent stats, "temp_modifiers" = bonus stats). On 26.3 an entry
     * is a byte array of little-endian doubles. A <b>rolled</b> entry is those doubles plus a trailing flag byte 1
     * ({@link #isRolled}): each double is the <b>roll fraction q in 0..1</b> within the lore range, not a stat value —
     * 9 bytes = one roll, 17 bytes = a min-max stat (DMG, ARMOR) with one q per end. A fixed item-kind stat
     * (EXECUTE on swords) is a bare double (8 bytes, no flag) holding the value itself. The flag byte is not returned.
     */
    public LinkedHashMap<String, double[]> stats(String section) {
        LinkedHashMap<String, double[]> out = new LinkedHashMap<>();
        Tag sec = DrTags.get(rawTag, section, DrTags.Order.ITEM_RECORD);
        if (!(sec instanceof CompoundTag c)) return out;
        for (String k : c.keySet()) {
            Tag v = c.get(k);
            String name = k.indexOf(':') >= 0 ? k.substring(k.indexOf(':') + 1) : k;
            if (v instanceof ByteArrayTag b) {
                out.put(name, decodeDoubles(b.getAsByteArray()));
            } else if (v instanceof NumericTag n) {
                out.put(name, new double[] {n.doubleValue()});
            }
        }
        return out;
    }

    /** True for a rolled entry: little-endian doubles plus a trailing flag byte 1 (length 8n+1, n >= 1). */
    public static boolean isRolled(byte[] a) {
        return a.length >= 9 && a.length % 8 == 1 && a[a.length - 1] == 1;
    }

    /** The little-endian doubles of an entry, without the flag byte of a rolled one (see {@link #stats}). */
    public static double[] decodeDoubles(byte[] a) {
        double[] d = new double[a.length / 8];
        ByteBuffer bb = ByteBuffer.wrap(a).order(ByteOrder.LITTLE_ENDIAN);
        for (int i = 0; i < d.length; i++) d[i] = bb.getDouble(i * 8);
        return d;
    }

    public String cleanName() {
        return Strip.strip(name);
    }

    /** Identity used for diffing: the dupe id when present, else item+damage-kind+DR data (a stack "kind"). */
    public String key() {
        return dupe != null ? "dupe:" + dupe : "kind:" + baseKind() + "#" + semHash;
    }

    /** item id + damage (wildcarded for damageable items), e.g. "minecraft:emerald@0". */
    public String baseKind() {
        return itemId + "@" + (damageable ? "*" : String.valueOf(meta));
    }

    public Json toJson() {
        Json j = Json.obj()
                .put("id", itemId)
                .put("meta", meta)
                .put("count", count)
                .put("damageable", damageable)
                .put("name", name)
                .put("nameClean", cleanName())
                .putStrings("lore", lore)
                .putStrings("loreClean", clean(lore))
                .put("dupe", dupe)
                .put("nbtHash", nbtHash)
                .put("semHash", semHash)
                .put("drType", drType)
                .put("tier", tier)
                .put("rarity", rarity)
                .put("effectiveRarity", effectiveRarity())
                .raw("hints", DrHints.hitsJson(hints))
                .put("origin", DrHints.parseOrigin(str(DrTags.ORIGIN)));
        j.raw(
                "mythic",
                DrTags.get(rawTag, DrTags.MYTHIC, DrTags.Order.ITEM_RECORD) != null
                        ? String.valueOf(num(DrTags.MYTHIC, 0))
                        : "null");
        return j.raw("nbt", tag != null ? NbtJson.toJson(tag) : "null")
                .put("snbt", snbt)
                .put("components", components);
    }

    private static List<String> readLore(ItemStack stack) {
        List<String> out = new ArrayList<>();
        ItemLore lore = stack.get(DataComponents.LORE);
        if (lore == null) return out;
        for (Component line : lore.lines()) out.add(Legacy.of(line));
        return out;
    }

    private static List<String> clean(List<String> in) {
        List<String> out = new ArrayList<>(in.size());
        for (String s : in) out.add(Strip.strip(s));
        return out;
    }

    static String sha1(String s) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-1").digest(s.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 10; i++) sb.append(String.format("%02x", d[i]));
            return sb.toString();
        } catch (Exception e) {
            return Integer.toHexString(s.hashCode());
        }
    }
}
