package ru.bulbasaur.office.infra.ws.dto;

/** Бросок снежка. x/y — позиция игрока, не точка вылета: дуло клиент считает сам. */
public record SnowballThrowMessage(String throwId, String itemId, double x, double y, double angle, boolean facing) {
}
