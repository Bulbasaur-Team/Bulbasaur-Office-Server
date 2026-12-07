package ru.bulbasaur.office.infra.ws.dto;

/** Снежок на игроке растаял. */
public record SnowHitRemovedOut(String type, String targetId, String throwId) {

    public static SnowHitRemovedOut of(String targetId, String throwId) {
        return new SnowHitRemovedOut("snowHitRemoved", targetId, throwId);
    }
}
