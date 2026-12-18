package com.drtheory.companion.platform.input;

/**
 * The take-item packet, handled before vanilla removes the ground item.
 *
 * @param itemEntityId the ground item's entity id
 * @param collectorId the collecting entity's id
 * @param amount how many were taken
 */
public record ItemPickup(int itemEntityId, int collectorId, int amount) {}
