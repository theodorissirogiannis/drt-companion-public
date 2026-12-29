package com.drtheory.companion.core.domain.event;

/** New source evidence for previously recorded dungeon completions. No additional dungeon was completed. */
public record DungeonBinChanged() implements DomainEvent {}
