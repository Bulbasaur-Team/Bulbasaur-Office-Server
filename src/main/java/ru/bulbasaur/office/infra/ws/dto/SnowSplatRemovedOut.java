package ru.bulbasaur.office.infra.ws.dto;

/** Пятно снега на полу истекло. */
public record SnowSplatRemovedOut(String type, String throwId) {

    public static SnowSplatRemovedOut of(String throwId) {
        return new SnowSplatRemovedOut("snowSplatRemoved", throwId);
    }
}
