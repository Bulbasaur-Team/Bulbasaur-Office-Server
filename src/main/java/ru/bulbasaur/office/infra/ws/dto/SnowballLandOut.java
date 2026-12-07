package ru.bulbasaur.office.infra.ws.dto;

/** Пятно снега на полу. expiresAt — epoch ms, через полчаса пятно пропадает. */
public record SnowballLandOut(String type, String throwId, double x, double y, long expiresAt) {

    public static SnowballLandOut of(String throwId, double x, double y, long expiresAt) {
        return new SnowballLandOut("snowballLand", throwId, x, y, expiresAt);
    }
}
