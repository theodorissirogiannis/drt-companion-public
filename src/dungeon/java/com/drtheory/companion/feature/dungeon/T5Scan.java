package com.drtheory.companion.feature.dungeon;

import com.drtheory.companion.platform.Displays;
import com.drtheory.companion.platform.input.EntitySnapshot;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Items;

/** Reads the client level for {@link T5Helper}: glacials and crystals in range, the bosses, their nameplate glyphs and the Cyclone's weapons. */
final class T5Scan {

    /** Glacial skeletons and crystals count within this many blocks of the player. */
    static final double RANGE = 48;

    /** A boss is in range within this many blocks; its nameplate and weapons are the display entities near it. */
    static final double BOSS_RANGE = 64;

    /** The weapons of a Cyclone ring the boss within this many blocks (the rings are about 3 and 6 blocks out). */
    static final double WEAPON_RANGE = 10;

    private T5Scan() {}

    static T5Helper.Scene scan(Minecraft mc) {
        if (mc.player == null || mc.level == null) return T5Helper.Scene.EMPTY;
        int glacials = 0, crystals = 0;
        Map<String, Entity> bosses = new HashMap<>();
        Map<Integer, String> plateOwner = new HashMap<>();
        List<Display.TextDisplay> plates = new ArrayList<>();
        List<Display.ItemDisplay> weapons = new ArrayList<>();
        for (Entity e : EntitySnapshot.of(mc)) {
            if (e == mc.player) continue;
            double d2 = e.distanceToSqr(mc.player);
            if (e instanceof Display.TextDisplay td) {
                if (td.getVehicle() instanceof LivingEntity) plates.add(td);
            } else if (e instanceof Display.ItemDisplay id) {
                if (golden(id)) weapons.add(id);
            } else if (d2 <= BOSS_RANGE * BOSS_RANGE) {
                String type = BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath();
                String key = T5Helper.bossKey(e.getName().getString());
                if (key != null && e instanceof LivingEntity) {
                    bosses.putIfAbsent(key, e);
                    plateOwner.put(e.getId(), key);
                } else if (d2 <= RANGE * RANGE) {
                    if (type.equals("end_crystal")) crystals++;
                    else if (type.equals("skeleton") && e.getName().getString().contains("Glacial Skeleton"))
                        glacials++;
                }
            }
        }
        Map<String, Set<Integer>> glyphs = new HashMap<>();
        for (Display.TextDisplay td : plates) {
            String key = plateOwner.get(td.getVehicle().getId());
            if (key != null)
                glyphs.computeIfAbsent(key, k -> new HashSet<>())
                        .addAll(glyphs(Displays.text(td).getString()));
        }
        Map<String, Integer> rings = new HashMap<>();
        for (Display.ItemDisplay w : weapons) {
            String near = nearest(bosses, w);
            if (near != null) rings.merge(near, 1, Integer::sum);
        }
        Map<String, T5Helper.Boss> out = new HashMap<>();
        for (String key : bosses.keySet())
            out.put(key, new T5Helper.Boss(true, glyphs.getOrDefault(key, Set.of()), rings.getOrDefault(key, 0)));
        return new T5Helper.Scene(glacials, crystals, out);
    }

    private static boolean golden(Display.ItemDisplay d) {
        var stack = Displays.item(d);
        return stack != null && (stack.is(Items.GOLDEN_AXE) || stack.is(Items.GOLDEN_SWORD));
    }

    private static String nearest(Map<String, Entity> bosses, Entity w) {
        String best = null;
        double bd = WEAPON_RANGE * WEAPON_RANGE;
        for (Map.Entry<String, Entity> b : bosses.entrySet()) {
            double d = b.getValue().distanceToSqr(w);
            if (d <= bd) {
                bd = d;
                best = b.getKey();
            }
        }
        return best;
    }

    /** The code points of {@code text} in the private-use area (the server's icon glyphs). */
    static Set<Integer> glyphs(String text) {
        Set<Integer> out = new HashSet<>();
        if (text != null)
            text.codePoints().filter(cp -> cp >= 0xE000 && cp <= 0xF8FF).forEach(out::add);
        return out;
    }
}
