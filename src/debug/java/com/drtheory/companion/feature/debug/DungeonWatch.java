package com.drtheory.companion.feature.debug;

import com.drtheory.companion.core.io.Json;
import com.drtheory.companion.core.text.Glyphs;
import com.drtheory.companion.platform.Displays;
import com.drtheory.companion.platform.input.EntitySnapshot;
import com.drtheory.companion.platform.item.DrTags;
import com.drtheory.companion.platform.item.ItemRecord;
import com.drtheory.companion.platform.session.Session;
import com.drtheory.companion.platform.text.Legacy;
import com.mojang.math.Transformation;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * Dungeon-run capture of the debug module (entities stream): item display poses and boss nameplate glyphs at 10 Hz
 * ({@code displays.jsonl}), the player's own effects every tick and Dungeon Key / modifier items in the inventory every
 * second ({@code player.jsonl}). Change-driven; a pass reads the client level only.
 */
final class DungeonWatch {

    /** Display entities are followed within this many blocks of the player. */
    static final double RANGE = 32;
    /** A pose change smaller than this in every component is not a change. */
    static final float POSE_EPSILON = 0.01f;

    private static final int POSE_LENGTH = 17; // x y z, translation(3), left(4), scale(3), right(4)

    private static final Map<Integer, float[]> POSES = new HashMap<>();
    private static final Map<Integer, String> PLATES = new HashMap<>();
    private static final Map<String, int[]> EFFECTS = new HashMap<>(); // id -> amplifier
    private static final Map<Integer, String> ITEMS = new HashMap<>(); // slot -> nbtHash#count

    private DungeonWatch() {}

    static void reset() {
        POSES.clear();
        PLATES.clear();
        EFFECTS.clear();
        ITEMS.clear();
    }

    /** True when any component differs by {@link #POSE_EPSILON} or more (or the arrays differ in size). */
    static boolean poseChanged(float[] before, float[] after) {
        if (before == null || after == null || before.length != after.length) return true;
        for (int i = 0; i < before.length; i++) if (Math.abs(before[i] - after[i]) >= POSE_EPSILON) return true;
        return false;
    }

    /** The code points above U+E000 (the server's private-use glyphs) of {@code text}, as upper-case hex. */
    static List<String> glyphs(String text) {
        List<String> out = new ArrayList<>();
        if (text == null) return out;
        text.codePoints().filter(Glyphs::isPrivateUse).forEach(cp -> out.add(String.format("%X", cp)));
        return out;
    }

    // ------------------------------------------------------------------ displays (10 Hz)

    static void displays(Minecraft mc) {
        Set<Integer> items = new HashSet<>();
        for (Entity e : EntitySnapshot.of(mc)) {
            if (e == mc.player || e.distanceToSqr(mc.player) > RANGE * RANGE) continue;
            if (e instanceof Display.ItemDisplay id) {
                items.add(id.getId());
                pose(id);
            } else if (e instanceof Display.TextDisplay td && td.getVehicle() instanceof LivingEntity v) {
                nameplate(td, v);
            }
        }
        POSES.keySet().removeIf(id -> {
            if (items.contains(id)) return false;
            DebugLogger.write(
                    "displays.jsonl",
                    Session.baseRow("display_gone").put("entityId", id).toString());
            return true;
        });
        PLATES.keySet().removeIf(id -> mc.level.getEntity(id) == null);
    }

    private static void pose(Display.ItemDisplay d) {
        Display.RenderState rs = d.renderState();
        if (rs == null) return; // not rendered yet
        Transformation t = rs.transformation().get(1f);
        float[] now = {
            (float) d.getX(),
            (float) d.getY(),
            (float) d.getZ(),
            t.translation().x(),
            t.translation().y(),
            t.translation().z(),
            t.leftRotation().x(),
            t.leftRotation().y(),
            t.leftRotation().z(),
            t.leftRotation().w(),
            t.scale().x(),
            t.scale().y(),
            t.scale().z(),
            t.rightRotation().x(),
            t.rightRotation().y(),
            t.rightRotation().z(),
            t.rightRotation().w()
        };
        float[] old = POSES.put(d.getId(), now);
        if (old != null && !poseChanged(old, now)) {
            POSES.put(d.getId(), old); // keep the baseline the threshold is measured against
            return;
        }
        ItemStack s = Displays.item(d);
        Json row = Session.baseRow("display_pose")
                .put("entityId", d.getId())
                .put("x", r3(now[0]))
                .put("y", r3(now[1]))
                .put("z", r3(now[2]))
                .raw("translation", vec(now, 3, 3))
                .raw("leftRotation", vec(now, 6, 4))
                .raw("scale", vec(now, 10, 3))
                .raw("rightRotation", vec(now, 13, 4))
                .put("item", s == null || s.isEmpty() ? "" : new ItemRecord(s).itemId);
        DebugLogger.write("displays.jsonl", row.toString());
    }

    private static void nameplate(Display.TextDisplay td, LivingEntity vehicle) {
        String text = Legacy.of(Displays.text(td));
        String old = PLATES.put(td.getId(), text);
        if (text.equals(old)) return;
        List<String> glyphs = glyphs(text);
        DebugLogger.write(
                "displays.jsonl",
                Session.baseRow("nameplate")
                        .put("entityId", td.getId())
                        .put("vehicleId", vehicle.getId())
                        .put("vehicleType", String.valueOf(BuiltInRegistries.ENTITY_TYPE.getKey(vehicle.getType())))
                        .put("text", text)
                        .putStrings("glyphs", glyphs)
                        .toString());
    }

    private static String vec(float[] a, int from, int n) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < n; i++) sb.append(i > 0 ? "," : "").append(r3(a[from + i]));
        return sb.append(']').toString();
    }

    private static double r3(double v) {
        return Math.round(v * 1000) / 1000.0;
    }

    // ------------------------------------------------------------------ own effects (every tick)

    static void effects(Minecraft mc) {
        Set<String> present = new HashSet<>();
        for (MobEffectInstance e : mc.player.getActiveEffects()) {
            String id = e.getEffect().getRegisteredName();
            present.add(id);
            int[] old = EFFECTS.put(id, new int[] {e.getAmplifier()});
            if (old != null && old[0] == e.getAmplifier()) continue;
            DebugLogger.write("player.jsonl", effectRow(old == null ? "effect_start" : "effect_change", id, e));
        }
        EFFECTS.keySet().removeIf(id -> {
            if (present.contains(id)) return false;
            DebugLogger.write(
                    "player.jsonl",
                    Session.baseRow("effect_end").put("effect", id).toString());
            return true;
        });
    }

    private static String effectRow(String event, String id, MobEffectInstance e) {
        return Session.baseRow(event)
                .put("effect", id)
                .put("amplifier", e.getAmplifier())
                .put("duration", e.getDuration())
                .put("ambient", e.isAmbient())
                .put("visible", e.isVisible())
                .toString();
    }

    // ------------------------------------------------------------------ dungeon keys / modifiers (every 20 ticks)

    static void items(Minecraft mc) {
        Inventory inv = mc.player.getInventory();
        Set<Integer> present = new HashSet<>();
        for (int slot = 0; slot < inv.getContainerSize(); slot++) {
            ItemStack s = inv.getItem(slot);
            if (s.isEmpty()) continue;
            ItemRecord r = new ItemRecord(s);
            if (!isDungeonItem(r.str(DrTags.TYPE))) continue;
            present.add(slot);
            String sig = r.nbtHash + "#" + r.count;
            if (sig.equals(ITEMS.put(slot, sig))) continue;
            DebugLogger.write(
                    "player.jsonl",
                    Session.baseRow("dr_item")
                            .put("slot", slot)
                            .raw("item", DebugLogger.compact(r))
                            .toString());
        }
        ITEMS.keySet().removeIf(slot -> {
            if (present.contains(slot)) return false;
            DebugLogger.write(
                    "player.jsonl",
                    Session.baseRow("dr_item_gone").put("slot", slot).toString());
            return true;
        });
    }

    static boolean isDungeonItem(String drType) {
        return "DUNGEON_KEY".equals(drType) || "DUNGEON_MODIFIER".equals(drType);
    }
}
