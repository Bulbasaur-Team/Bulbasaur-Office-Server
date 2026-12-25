package ru.bulbasaur.office.domain.model;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;

/**
 * Новогодний подарок под ёлкой.
 * Окно 2027: 31 декабря 12:00 — 16 января 00:00 по Москве.
 */
public record NewYearGift(
        String code,
        String greeting,
        Instant availableFrom,
        Instant availableUntil,
        List<GiftReward> rewards
) {

    public static final ZoneId ZONE = NewYearSeason.ZONE;

    public static final NewYearGift NY_2027 = new NewYearGift(
            "ny_2027",
            "С новым 2027 годом!",
            //at(2026, 12, 31, 12, 0),
             at(2026, 12, 8, 0, 0), // временная заглушка: коробка уже лежит под ёлкой
            at(2027, 1, 16, 0, 0),
            List.of(
                    new GiftReward(GiftRewardKind.COINS, "coins", "20270 Bulba Coins", 20270),
                    new GiftReward(GiftRewardKind.WARDROBE, "top_ny_pajama", "Новогодняя пижама (верх)", 0),
                    new GiftReward(GiftRewardKind.WARDROBE, "bottom_ny_pajama", "Новогодняя пижама (низ)", 0))
    );

    public GiftPhase phase(Instant now, boolean claimed) {
        if (claimed) {
            return GiftPhase.CLAIMED;
        }
        if (now.isBefore(availableFrom)) {
            return GiftPhase.COUNTDOWN;
        }
        if (!now.isBefore(availableUntil)) {
            return GiftPhase.CLOSED;
        }
        return GiftPhase.READY;
    }

    public String unavailableMessage(GiftPhase phase) {
        return switch (phase) {
            case COUNTDOWN -> "Подарок ещё не появился";
            case CLOSED -> "Подарок уже исчез";
            case CLAIMED -> "Подарок уже забран";
            case READY -> "Подарок можно забрать";
        };
    }

    private static Instant at(int year, int month, int day, int hour, int minute) {
        return ZonedDateTime.of(year, month, day, hour, minute, 0, 0, ZONE).toInstant();
    }
}
