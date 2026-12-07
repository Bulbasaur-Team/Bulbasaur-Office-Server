package ru.bulbasaur.office.infra.ws.dto;

/** Пятно снега на полу локации. */
public record SnowSplatDto(String throwId, double x, double y, long expiresAt) {
}
