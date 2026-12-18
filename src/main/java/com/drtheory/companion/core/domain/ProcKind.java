package com.drtheory.companion.core.domain;

import com.drtheory.companion.core.io.Lang;
import java.util.Locale;

/**
 * The kinds of proc line DR prints ("Your Item Find resulted in a drop."): each has its own sound event and its own
 * "where does DR's line go" choice. Party / alignment bonus and relic modifier lines are {@link #OTHER}: no sound.
 */
public enum ProcKind {
    ITEM_FIND("item_find", true),
    GEM_FIND("gem_find", true),
    KEY_FIND("key_find", true),
    LOOT_BUFF("loot_buff", true),
    OTHER("other", false);

    /** The resource namespace of the mod's sound events. */
    public static final String NAMESPACE = "drtcompanion";

    private final String id;
    private final boolean sound;

    ProcKind(String id, boolean sound) {
        this.id = id;
        this.sound = sound;
    }

    /** The short id ({@code item_find}). */
    public String id() {
        return id;
    }

    /** The name Settings shows. */
    public String label() {
        return Lang.get("drtcompanion.proc." + id + ".name");
    }

    /** Whether the kind has a sound of its own. */
    public boolean hasSound() {
        return sound;
    }

    /** The sound event's path in {@code sounds.json} ({@code proc.item_find}). */
    public String eventPath() {
        return "proc." + id;
    }

    /** The full sound event id ({@code drtcompanion:proc.item_find}); what a resource pack's {@code sounds.json} names. */
    public String eventId() {
        return NAMESPACE + ":" + eventPath();
    }

    /** The kind with this short id ({@code item_find}); {@link #OTHER} for anything else. */
    public static ProcKind byId(String id) {
        for (ProcKind k : values()) if (k.id.equals(id)) return k;
        return OTHER;
    }

    /** The kind of a proc by the source the line names ("Item Find", "Global Loot Buff", "alignment bonus"...). */
    public static ProcKind ofSource(String source) {
        String s = source == null ? "" : source.toLowerCase(Locale.ROOT);
        if (s.contains("item find")) return ITEM_FIND;
        if (s.contains("gem find")) return GEM_FIND;
        if (s.contains("key find")) return KEY_FIND;
        if (s.contains("loot buff")) return LOOT_BUFF;
        return OTHER;
    }
}
