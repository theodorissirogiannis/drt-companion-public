package com.drtheory.companion.core.domain.event;

/** The events of the chat-line rule table, by domain. */
public sealed interface ChatEvent extends DomainEvent
        permits GemEvent, VaultEvent, ProfessionEvent, DropEvent, SessionEvent {}
