package ru.bulbasaur.office.domain.model;

import java.util.Locale;

/** Фаза новогоднего подарка под ёлкой. */
public enum GiftPhase {
    COUNTDOWN,
    READY,
    CLAIMED,
    CLOSED;

    public String wire() {
        return name().toLowerCase(Locale.ROOT);
    }
}
