package ru.bulbasaur.office.infra.ws.dto;

/** Снежок упал на пол или в препятствие. */
public record SnowballLandMessage(String throwId, double x, double y) {
}
