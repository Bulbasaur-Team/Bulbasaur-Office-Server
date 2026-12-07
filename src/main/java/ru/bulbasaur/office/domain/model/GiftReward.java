package ru.bulbasaur.office.domain.model;

/**
 * Одна часть подарка.
 * {@code code} уникален внутри подарка и попадает в ref журнала монет ({@code gift:code}).
 */
public record GiftReward(GiftRewardKind kind, String code, String title, long amount) {
}
