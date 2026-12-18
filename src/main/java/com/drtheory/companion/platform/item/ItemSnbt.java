package com.drtheory.companion.platform.item;

import com.mojang.serialization.DataResult;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.ItemStack;

/**
 * An item stack as SNBT text (the full stack: id, count and every component, so lore and DR's pack model survive), for the markers and
 * the shop history. Needs the client's registries, so both directions return null / empty while there is no level.
 */
public final class ItemSnbt {

    private static final int CACHE = 256;
    private static final Map<String, ItemStack> DECODED = new LinkedHashMap<>(64, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, ItemStack> e) {
            return size() > CACHE;
        }
    };

    private static HolderLookup.Provider registries() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? null : mc.level.registryAccess();
    }

    /** The stack's SNBT, or null when it cannot be encoded (no level, empty stack). */
    public static String encode(ItemStack st) {
        HolderLookup.Provider r = registries();
        if (r == null || st == null || st.isEmpty()) return null;
        try {
            DataResult<Tag> res = ItemStack.CODEC.encodeStart(RegistryOps.create(NbtOps.INSTANCE, r), st);
            return res.result().map(Tag::toString).orElse(null);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** The stack of an SNBT text from {@link #encode}, or {@link ItemStack#EMPTY} when it is unreadable or there is no level yet. */
    public static synchronized ItemStack decode(String snbt) {
        if (snbt == null || snbt.isEmpty()) return ItemStack.EMPTY;
        ItemStack hit = DECODED.get(snbt);
        if (hit != null) return hit;
        HolderLookup.Provider r = registries();
        if (r == null) return ItemStack.EMPTY;
        try {
            Tag t = TagParser.parseCompoundFully(snbt);
            ItemStack st = ItemStack.CODEC
                    .parse(RegistryOps.create(NbtOps.INSTANCE, r), t)
                    .result()
                    .orElse(ItemStack.EMPTY);
            DECODED.put(snbt, st);
            return st;
        } catch (Exception e) {
            DECODED.put(snbt, ItemStack.EMPTY); // a text that does not parse is not parsed again every frame
            return ItemStack.EMPTY;
        }
    }

    private ItemSnbt() {}
}
