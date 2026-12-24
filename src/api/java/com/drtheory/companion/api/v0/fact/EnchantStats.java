package com.drtheory.companion.api.v0.fact;

/** What the enchant streak reads of an item: its enchant level, its {@code dr:item_flags} and whether a protection scroll sits on it. */
public record EnchantStats(int level, int flags, boolean protectedItem) {}
