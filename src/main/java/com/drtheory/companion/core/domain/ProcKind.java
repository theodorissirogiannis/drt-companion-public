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
    OTHER("other", false),
    /** Fishing and mining result lines: no sound, no settings row; their line goes where {@link #OTHER}'s goes. */
    TREASURE_FIND("treasure_find", false, false),
    JUNK_FIND("junk_find", false, false),
    DOUBLE_FIND("double_find", false, false),
    TRIPLE_FIND("triple_find", false, false);

    /** The resource namespace of the mod's sound events. */
    public static final String NAMESPACE = "drtcompanion";

    private final String id;
    private final boolean sound;
    private final boolean listed;

    ProcKind(String id, boolean sound) {
        this(id, sound, true);
    }

    ProcKind(String id, boolean sound, boolean listed) {
        this.id = id;
        this.sound = sound;
        this.listed = listed;
    }

    /** Whether Settings shows rows for the kind; the find kinds only tell Statistics what DR printed. */
    public boolean inSettings() {
        return listed;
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
        if (s.contains("treasure find")) return TREASURE_FIND;
        if (s.contains("junk find")) return JUNK_FIND;
        if (s.contains("double find") || s.contains("double ore")) return DOUBLE_FIND;
        if (s.contains("triple find")) return TRIPLE_FIND;
        return OTHER;
    }
}
