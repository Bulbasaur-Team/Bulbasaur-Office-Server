package ru.bulbasaur.office.infra.ws.dto;

import java.util.List;

/** Снег на полу комнаты — снапшот при входе. */
public record SnowSplatsOut(String type, List<SnowSplatDto> splats) {

    public static SnowSplatsOut of(List<SnowSplatDto> splats) {
        return new SnowSplatsOut("snowSplats", splats);
    }
}
