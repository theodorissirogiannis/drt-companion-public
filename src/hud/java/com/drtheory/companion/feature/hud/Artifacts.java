package com.drtheory.companion.feature.hud;

import com.drtheory.companion.core.domain.ItemKind;
import com.drtheory.companion.platform.item.DrItem;
import com.drtheory.companion.platform.item.DrTags;
import com.drtheory.companion.platform.session.CastArtifact;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * The ability artifact on the hotbar, when there is only one: the artifact cooldown's name of last resort (the cast one, from
 * {@link CastArtifact}, comes first; with two or more on the hotbar the last one touched says nothing about the cast).
 */
public final class Artifacts {

    private Artifacts() {}

    /** The ability of the only artifact on the hotbar ("Smite"), or null when it holds none or several. */
    public static @Nullable String equipped(Minecraft mc) {
        if (mc.player == null) return null;
        Inventory inv = mc.player.getInventory();
        String found = null;
        for (int i = 0; i < Inventory.getSelectionSize(); i++) {
            ItemStack st = inv.getItem(i);
            if (st.isEmpty() || !ItemKind.isDropArtifact(DrItem.str(st, DrTags.TYPE))) continue;
            if (found != null) return null;
            found = CastArtifact.abilityName(st.getHoverName().getString());
            if (found == null) return null;
        }
        return found;
    }
}
