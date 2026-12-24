package com.drtheory.companion.platform.item;

import com.drtheory.companion.core.chat.HoverRules;
import com.drtheory.companion.core.domain.Tier;
import com.drtheory.companion.core.io.Json;

/**
 * Derives tier / rarity / slot / level for an item shown in a "X dropped: SHOW" hover. The hover
 * carries only display NBT (name + lore, no DR keys), so:
 *   tier   <- material (DrItem.materialTier: copper T1 since the 2026-11 update), else the item level (crossbows,
 *             shields)
 *   rarity / level <- the last lore line, "Rare [Lv 18]" since 2026-11 (older items: "Rare" + a "Level: N" line);
 *             "Mythic" in §6 = MYTHIC, in §4 = RED_MYTHIC (verified)
 */
public final class HoverDrop {

    public final String slot;
    public final int tier;
    public final String tierSource;
    public final String rarity;
    public final int level;

    public HoverDrop(ItemRecord r) {
        String id = r.itemId.replace("minecraft:", "");
        HoverRules.Lore lore = HoverRules.lore(r.lore);
        int lvl = lore.level();
        String rar = lore.rarity();
        this.level = lvl;
        this.rarity = rar;
        this.slot = HoverRules.slot(id);
        int t = DrItem.materialTier(id);
        if (t > 0) {
            this.tier = t;
            this.tierSource = "material";
        } else {
            this.tier = Tier.fromLevel(lvl).number();
            this.tierSource = lvl > 0 ? "level" : "unknown";
        }
    }

    public boolean isGear() {
        return slot != null;
    }

    public Json toJson() {
        return Json.obj()
                .put("slot", slot)
                .put("tier", tier)
                .put("tierSource", tierSource)
                .put("rarity", rarity)
                .put("level", level);
    }
}
