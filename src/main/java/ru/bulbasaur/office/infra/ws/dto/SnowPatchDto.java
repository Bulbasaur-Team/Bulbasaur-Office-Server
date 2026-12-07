package ru.bulbasaur.office.infra.ws.dto;

/** Снежок на игроке: смещение в координатах неперевёрнутого спрайта, срок — epoch ms. */
public record SnowPatchDto(String throwId, double offsetX, double offsetY, long expiresAt) {
}
