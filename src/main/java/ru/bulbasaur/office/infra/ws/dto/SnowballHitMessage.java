package ru.bulbasaur.office.infra.ws.dto;

/** Снежок попал в другого игрока. offset — место на спрайте. */
public record SnowballHitMessage(String throwId, String targetId, double offsetX, double offsetY) {
}
