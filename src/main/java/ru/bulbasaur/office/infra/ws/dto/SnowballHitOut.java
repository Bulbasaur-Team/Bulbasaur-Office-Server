package ru.bulbasaur.office.infra.ws.dto;

/** Попадание: снежок рисуется на цели минуту. */
public record SnowballHitOut(String type, String throwId, String targetId, String targetLogin,
                             double offsetX, double offsetY, long expiresAt) {

    public static SnowballHitOut of(String throwId, String targetId, String targetLogin,
                                    double offsetX, double offsetY, long expiresAt) {
        return new SnowballHitOut("snowballHit", throwId, targetId, targetLogin, offsetX, offsetY, expiresAt);
    }
}
