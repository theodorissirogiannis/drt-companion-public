package com.drtheory.companion.core.domain.event;

/**
 * What a server line means, once a translator ({@code core.chat.parse}) has read its wording: a plain value, no
 * Minecraft types and no text left to compare. A tracker applies the event to its state, counters and event log.
 */
public interface DomainEvent {}
