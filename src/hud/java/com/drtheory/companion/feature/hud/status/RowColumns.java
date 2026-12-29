package com.drtheory.companion.feature.hud.status;

/**
 * How the rows under the HP / XP frame show, by how many there are (owner, 2026-12-26): one full-width column of full-size rows,
 * and past {@link #ICONS_FROM} rows every row becomes an icon on the icon line under the frame's bars. Between the two, the fish,
 * beacon and bakery buffs move from rows to icons once the rows they sit among number {@link #BUFFS_TO_ICONS_FROM}. The hunger
 * and profession bars are not rows in this sense: they never count and never turn into icons. Pure maths: no drawing, no settings.
 *
 * @param mode the layout
 */
record RowColumns(Mode mode) {

    /** How the rows under the frame are laid out. */
    enum Mode {
        ONE_COLUMN,
        ICONS
    }

    /** From this many rows every row becomes an icon (the safety net for a long list). */
    static final int ICONS_FROM = 9;

    /** From this many fish, beacon, bakery, passive and ailment rows the fish, beacon and bakery buffs become icons. */
    static final int BUFFS_TO_ICONS_FROM = 5;

    /** The layout for {@code rows} rows in all (hunger and the profession bar not counted). */
    static RowColumns of(int rows) {
        return new RowColumns(rows >= ICONS_FROM ? Mode.ICONS : Mode.ONE_COLUMN);
    }

    /**
     * Whether the fish, beacon and bakery buffs are icons: {@code rows} counts them with the passive rows (a merged line as its
     * lines) and the ailment rows.
     */
    static boolean buffsAsIcons(int rows) {
        return rows >= BUFFS_TO_ICONS_FROM;
    }

    /** Whether every row is an icon. */
    boolean icons() {
        return mode == Mode.ICONS;
    }
}
