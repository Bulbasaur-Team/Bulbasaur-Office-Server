package ru.bulbasaur.office.infra.ws.dto;

/** Кто-то бросил снежок — остальные рисуют тот же полёт. */
public record SnowballThrownOut(String type, String throwId, String sessionId,
                                double x, double y, double angle, boolean facing) {

    public static SnowballThrownOut of(String throwId, String sessionId,
                                       double x, double y, double angle, boolean facing) {
        return new SnowballThrownOut("snowballThrown", throwId, sessionId, x, y, angle, facing);
    }
}
