package ru.bulbasaur.office.infra.ws.dto;

import ru.bulbasaur.office.domain.model.PlayerAppearance;

import java.util.List;

/**
 * Состояние одного игрока в комнате для рассылки другим. id — id WebSocket-сессии.
 * heldItemId/heldItemType — предмет в лапах (null, если руки пусты).
 * snow — снежки, прилипшие к спрайту.
 */
public record PlayerState(String id, String login, PlayerAppearance appearance,
                          double x, double y, boolean facing,
                          String heldItemId, String heldItemType,
                          List<SnowPatchDto> snow) {
}
