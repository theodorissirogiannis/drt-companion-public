package com.drtheory.companion.core.domain;

/** Where DR's own proc line goes: the main chat (as DR prints it), the DRT chat section, or nowhere. */
public enum ProcPlace {
    MAIN("main", "Main chat"),
    DRT("drt", "DRT section"),
    HIDDEN("hidden", "Hidden");

    private final String id;
    private final String label;

    ProcPlace(String id, String label) {
        this.id = id;
        this.label = label;
    }

    /** The value stored in the config. */
    public String id() {
        return id;
    }

    /** The name Settings shows. */
    public String label() {
        return label;
    }

    /** The place with this stored id; the main chat for anything else. */
    public static ProcPlace parse(String id) {
        for (ProcPlace p : values()) if (p.id.equals(id)) return p;
        return MAIN;
    }

    public ProcPlace next() {
        return values()[(ordinal() + 1) % values().length];
    }

    public ProcPlace previous() {
        return values()[(ordinal() + values().length - 1) % values().length];
    }
}
