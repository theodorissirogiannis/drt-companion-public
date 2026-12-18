package com.drtheory.companion.core.domain.event;

/** Gems earned, spent, taxed or banked; guild materials and shop purchases. */
public sealed interface GemEvent extends ChatEvent {

    /** "6G": gems received, after tax. */
    record GemsReceived(long amount, String text) implements GemEvent {}

    /** "-100G". */
    record GemsSpent(long amount) implements GemEvent {}

    /** Guild tax; {@code guild} is set for the usual wording, {@code text} for the alternative ones (the other is null). */
    record GemTax(long amount, String guild, String text) implements GemEvent {}

    /** "2 gems were generated as a territory bonus for X." */
    record TerritoryBonus(long amount, String territory) implements GemEvent {}

    /** "Your Gem Find resulted in gems." */
    record GemFindProc() implements GemEvent {}

    /** A gem note made from the bank balance. */
    record GemNoteCreated(long amount) implements GemEvent {}

    /** Bank notes combined into one. */
    record GemNotesCombined(String parts, long value) implements GemEvent {}

    /** "+7 Logs": a guild-village material. */
    record GuildMaterial(long amount, String material) implements GemEvent {}

    /** "You bought 1xDungeon Key." */
    record Purchase(String item, long amount) implements GemEvent {}
}
