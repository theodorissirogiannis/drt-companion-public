package com.drtheory.companion.core.skills;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.jspecify.annotations.Nullable;

/**
 * DR's names for the vanilla status effects it rides on (the owner's recorded tests): the ailments of {@link Ailments}
 * plus Void (raid omen) and Out of Energy (mining fatigue), with each effect's kind. An effect not listed keeps its
 * vanilla name and counts as a buff unless it is a plain vanilla debuff.
 */
public final class Effects {

    private Effects() {}

    /** Whether an effect helps or hurts the player. */
    public enum Kind {
        BUFF,
        DEBUFF
    }

    /** One effect: the vanilla id (path only), DR's name for it, its kind and a short text ("" when unknown). */
    public record Info(String effect, String name, Kind kind, String text) {}

    /** The effects DR renames, the ailments first. */
    public static final List<Info> ALL = table();

    private static List<Info> table() {
        List<Info> out = new ArrayList<>();
        for (Ailments.Ailment a : Ailments.ALL) out.add(new Info(a.effect(), a.name(), Kind.DEBUFF, a.text()));
        out.add(new Info("raid_omen", "Void", Kind.DEBUFF, ""));
        out.add(new Info("mining_fatigue", "Out of Energy", Kind.DEBUFF, ""));
        return List.copyOf(out);
    }

    private static final List<String> VANILLA_DEBUFFS = List.of(
            "wither", "blindness", "nausea", "darkness", "unluck", "levitation", "hunger", "infested", "oozing");

    /** The renamed effect on vanilla id {@code id} ("minecraft:raid_omen" or "raid_omen"), or null. */
    public static @Nullable Info byEffect(@Nullable String id) {
        String path = path(id);
        for (Info i : ALL) if (i.effect().equals(path)) return i;
        return null;
    }

    /** DR's name for effect {@code id}, or {@code vanilla} when DR does not rename it. */
    public static String name(@Nullable String id, String vanilla) {
        Info i = byEffect(id);
        return i == null ? vanilla : i.name();
    }

    /** The kind of effect {@code id}: listed ones as listed, plain vanilla debuffs as debuffs, the rest buffs. */
    public static Kind kind(@Nullable String id) {
        Info i = byEffect(id);
        if (i != null) return i.kind();
        return VANILLA_DEBUFFS.contains(path(id)) ? Kind.DEBUFF : Kind.BUFF;
    }

    private static String path(@Nullable String id) {
        if (id == null) return "";
        String path = id.toLowerCase(Locale.ROOT);
        int colon = path.indexOf(':');
        return colon >= 0 ? path.substring(colon + 1) : path;
    }
}
