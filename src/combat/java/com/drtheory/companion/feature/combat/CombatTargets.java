package com.drtheory.companion.feature.combat;

import com.drtheory.companion.core.combat.Names;
import com.drtheory.companion.core.combat.Proc;
import com.drtheory.companion.core.text.Strip;
import com.drtheory.companion.platform.Displays;
import com.drtheory.companion.platform.hudtext.DrHudText;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;

/**
 * Which entity a damage line you dealt landed on, so the combat tracker keeps ailments, shock and void per mob (its UUID) and two mobs
 * with the same name never share them: the entity one of your bolts landed next to, else the one you attacked, else the nearest one
 * whose name plate carries the line's name. DR's name plate (a text display riding the entity) also shows the ailments on it, as the
 * icons {@code U+F300} fire (Scorch) ... {@code U+F305} void ({@link #ailments}).
 */
final class CombatTargets {

    /** A line this soon after one of your bolts landed next to an entity of its name is that entity's. */
    private static final long BOLT_MS = 50;
    /** A line this soon after you attacked an entity of its name is that entity's. */
    private static final long ATTACK_MS = 1500;
    /** How far the nearest entity with the line's name is looked for. */
    private static final double NEAR = 32;

    private static final Map<String, Entity> SEEN = new LinkedHashMap<String, Entity>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Entity> e) {
            return size() > 128;
        }
    };
    private static @Nullable Entity bolt, attacked;
    private static long boltAt, attackedAt;

    private CombatTargets() {}

    /** One of your bolts landed next to {@code e}. */
    static void boltLanded(Entity e, long now) {
        bolt = e;
        boltAt = now;
    }

    /** You attacked {@code e} (the client's own attack). */
    static void attacked(Entity e, long now) {
        if (!(e instanceof LivingEntity)) return;
        attacked = e;
        attackedAt = now;
    }

    /** The UUID of the entity a line naming {@code name} landed on, or null when none is known. */
    static @Nullable String of(String name, long now) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null || mc.level == null) return null;
        String want = Names.clean(Strip.strip(name)).toLowerCase(java.util.Locale.ROOT);
        Entity found = null;
        if (bolt != null && now - boltAt <= BOLT_MS && named(bolt, want)) found = bolt;
        else if (attacked != null && now - attackedAt <= ATTACK_MS && named(attacked, want)) found = attacked;
        else {
            double best = NEAR * NEAR;
            for (Entity e :
                    mc.level.getEntities(mc.player, mc.player.getBoundingBox().inflate(NEAR))) {
                if (!(e instanceof LivingEntity) || !named(e, want)) continue;
                double d = e.distanceToSqr(mc.player);
                if (d < best) {
                    best = d;
                    found = e;
                }
            }
        }
        if (found == null) return null;
        String id = found.getUUID().toString();
        SEEN.put(id, found);
        return id;
    }

    /** The ailments by the icons on the plate of the entity {@code uuid}, or null when it is gone or has no plate. */
    static @Nullable Set<Proc> ailments(String uuid) {
        Entity e = SEEN.get(uuid);
        if (e == null || e.isRemoved()) return null;
        Component plate = plate(e);
        return plate == null ? null : icons(plate.getString());
    }

    /** The maximum HP of the entity {@code uuid} by its plate (the HP over the share of coloured bar cells), or -1. */
    static long maxHp(String uuid) {
        Entity e = SEEN.get(uuid);
        if (e == null || e.isRemoved()) return -1;
        Component plate = plate(e);
        DrHudText.Plate pl = plate == null ? null : DrHudText.plate(plate);
        if (pl == null || !pl.hasHealth() || pl.filled <= 0 || pl.over > 0) return -1;
        return Math.round(pl.hp * pl.cells / (double) pl.filled);
    }

    /** The ailment icons in a plate's text. */
    static Set<Proc> icons(String text) {
        Set<Proc> out = EnumSet.noneOf(Proc.class);
        for (int i = 0; i < text.length(); i++)
            switch (text.charAt(i)) {
                case '\uF300' -> out.add(Proc.OUT_SCORCH);
                case '\uF301' -> out.add(Proc.OUT_CHILL);
                case '\uF302' -> out.add(Proc.OUT_SHOCK);
                case '\uF303' -> out.add(Proc.OUT_POISON);
                case '\uF304' -> out.add(Proc.OUT_PURIFY);
                case '\uF305' -> out.add(Proc.OUT_VOID);
                default -> {}
            }
        return out;
    }

    /** "[DOG] ☣ Thieving Slime [Lv 4]" (the plate's first line) to "thieving slime". */
    static String plateName(String text) {
        String first = Strip.strip(text.split("\n", 2)[0])
                .replaceAll("[\\uE000-\\uF8FF]", "")
                .trim();
        int lv = first.lastIndexOf(" [Lv");
        if (lv >= 0) first = first.substring(0, lv);
        if (first.startsWith("[")) {
            int close = first.indexOf("] ");
            if (close > 0) first = first.substring(close + 2);
        }
        return Names.clean(first).toLowerCase(java.util.Locale.ROOT);
    }

    private static boolean named(Entity e, String want) {
        if (e instanceof Player p) return p.getGameProfile().name().equalsIgnoreCase(want);
        Component plate = plate(e);
        return plate != null && plateName(plate.getString()).equals(want);
    }

    private static @Nullable Component plate(Entity e) {
        for (Entity p : e.getPassengers()) if (p instanceof Display.TextDisplay td) return Displays.text(td);
        return null;
    }

    /** On disconnect. */
    static void reset() {
        SEEN.clear();
        bolt = attacked = null;
        boltAt = attackedAt = 0;
    }
}
