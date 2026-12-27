package ru.bulbasaur.office.usecase.port.out;

import java.util.List;
import java.util.UUID;

public interface JumpStyleRepositoryPort {
    String selected(UUID playerId);
    List<String> purchases(UUID playerId);
    void select(UUID playerId, String style);
}
