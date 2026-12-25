package com.drtheory.companion.platform.session;

import com.drtheory.companion.core.text.Strip;
import com.drtheory.companion.platform.item.DrItem;
import com.drtheory.companion.platform.item.DrTags;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * The ability artifact the player cast last. DR's quickcast key selects the artifact's hotbar slot for a moment and then the
 * slot before it, so the artifact is in the main hand only briefly: {@link #watch} is called every tick and every frame and
 * keeps the ability of the last {@code WEAPON_ARTIFACT} seen in the hand ("[+4] Artifact: Smite" gives "Smite") with the
 * time it was last there. Both the HUD's cooldown bars and the Combat tab read it.
 */
public final class CastArtifact {

    private static @Nullable String ability;
    private static long seenAt;

    private CastArtifact() {}

    /** Notes the artifact in the main hand, if there is one. */
    public static void watch(Minecraft mc) {
        if (mc == null || mc.player == null) return;
        ItemStack st = mc.player.getMainHandItem();
        if (st.isEmpty() || !"WEAPON_ARTIFACT".equals(DrItem.str(st, DrTags.TYPE))) return;
        String n = abilityName(st.getHoverName().getString());
        if (n == null) return;
        ability = n;
        seenAt = System.currentTimeMillis();
    }

    /** The ability of the artifact last in the hand when that was at most {@code withinMs} before {@code now}, else null. */
    public static @Nullable String recent(long now, long withinMs) {
        return ability != null && seenAt > 0 && now - seenAt <= withinMs ? ability : null;
    }

    /** "[+4] Artifact: Smite" to "Smite"; null when the name has no "Artifact:". */
    public static @Nullable String abilityName(String hoverName) {
        String s = Strip.strip(hoverName);
        int i = s.indexOf("Artifact:");
        if (i < 0) return null;
        String n = s.substring(i + "Artifact:".length()).trim();
        return n.isEmpty() ? null : n;
    }

    /** On disconnect. */
    public static void reset() {
        ability = null;
        seenAt = 0;
    }
}
