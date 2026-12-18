package com.drtheory.companion.feature.map;

/**
 * What counts as a complete scan, and which block updates matter, as pure rules.
 * <ul>
 * <li>A surface scan is complete when the chunks north and west of it were loaded (its hillshade reads their edge columns).</li>
 * <li>A cave / band / capture scan is complete when its ore exposure is resolved (no border ore waiting for an unloaded
 *     neighbour) and every section of the chunk was there.</li>
 * <li>A block update never causes a tile rescan (the server's blocks do not change under the map): only a change of a Dungeon
 *     Realms ore block asks for an ore-only look at the chunk. The exception is a guild village, which its guild rebuilds with every
 *     tier upgrade: its surface chunks are scanned again whenever they load ({@link #surfaceDoneCounts}) and when a block in them
 *     changes ({@link #villageRescan}).</li>
 * </ul>
 */
public final class ScanRules {

    public static boolean surfaceComplete(boolean northLoaded, boolean westLoaded) {
        return northLoaded && westLoaded;
    }

    public static boolean layersComplete(boolean oreWaiting, int sectionsSeen, int sectionsExpected) {
        return !oreWaiting && sectionsSeen == sectionsExpected;
    }

    /** What a live cave scan with the band window {@code lo..hi} must have done for the chunk to be skipped. */
    public static long caveNeeded(int lo, int hi, boolean ores) {
        return ScanDone.CAVE | ScanDone.bands(lo, hi) | (ores ? ScanDone.ORE : 0L);
    }

    /** What a finished capture scan of a chunk has done: everything. */
    public static long captureDone(int loBand, int hiBand) {
        return ScanDone.SURFACE | ScanDone.CAVE | ScanDone.ORE | ScanDone.bands(loBand, hiBand);
    }

    /** What a capture must see done to skip the chunk: the same as {@link #captureDone}. */
    public static long captureNeeded(int loBand, int hiBand) {
        return captureDone(loBand, hiBand);
    }

    /** Whether a surface chunk already scanned completely is skipped: never in a guild village (its buildings change with the tier). */
    public static boolean surfaceDoneCounts(String world) {
        return !MapWorld.isVillage(world);
    }

    /** Whether a block change in the world asks for a surface rescan of its chunk (a guild village only). */
    public static boolean villageRescan(String world) {
        return MapWorld.isVillage(world);
    }

    /** Whether a block change asks for an ore-only rescan of its chunk: only when an ore block appeared or went. */
    public static boolean oreRescan(boolean oldWasOre, boolean newIsOre) {
        return oldWasOre || newIsOre; // an ore appeared, went, or changed state
    }

    /** Whether a block change broke an ore: the old block was an ore and the new one is not the same ore (a state change of an ore, or a different ore, is not a mining). */
    public static boolean oreBroken(String oldType, String newType) {
        return oldType != null && !oldType.equals(newType);
    }

    /** The live surface / cave queues scan nothing while a capture is active in the world: the capture scans those chunks and writes them into the live tiles. */
    public static boolean liveScanWanted(boolean captureActiveInWorld) {
        return !captureActiveInWorld;
    }

    /** Whether a newly loaded chunk gets the ore-only look: ore is being recorded and the chunk lacks the ORE bit (cave mode, surface scan state and the rest do not matter). */
    public static boolean freshOreWanted(boolean recording, ScanDone done, long chunk) {
        return recording && !done.has(chunk, ScanDone.ORE);
    }

    private ScanRules() {}
}
