package ru.bulbasaur.office.domain.model;

import java.time.LocalDate;
import java.time.ZoneId;

/** Новогодний сезон: 1 декабря — 15 января включительно, по московской дате. */
public final class NewYearSeason {

    public static final String SANTA_HAT = "hat_ny_santa";
    public static final ZoneId ZONE = ZoneId.of("Europe/Moscow");

    private NewYearSeason() {
    }

    public static boolean active(LocalDate date) {
        int month = date.getMonthValue();
        int day = date.getDayOfMonth();
        return (month == 12 && day >= 1) || (month == 1 && day <= 15);
    }

    public static boolean activeNow() {
        return active(LocalDate.now(ZONE));
    }

    public static boolean isSantaHat(String itemCode) {
        return SANTA_HAT.equals(itemCode);
    }
}
