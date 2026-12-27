package ru.bulbasaur.office.infra.persistence.connector;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import ru.bulbasaur.office.domain.model.BulbaCoinKind;
import ru.bulbasaur.office.usecase.port.out.JumpStyleRepositoryPort;

import java.util.List;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class JumpStyleConnector implements JumpStyleRepositoryPort {
    private final JdbcClient jdbc;

    @Override
    public String selected(UUID playerId) {
        return jdbc.sql("select jump_style from players where id = ?")
                .param(playerId).query(String.class).single();
    }

    @Override
    public List<String> purchases(UUID playerId) {
        // Стиль покупается навсегда. Уникальная запись списания служит подтверждением покупки.
        return jdbc.sql("select ref from bulba_coin_ledger where player_id = ? and kind = ?")
                .params(playerId, BulbaCoinKind.JUMP_STYLE_BUY.name()).query(String.class).list();
    }

    @Override
    public void select(UUID playerId, String style) {
        jdbc.sql("update players set jump_style = ? where id = ?").params(style, playerId).update();
    }
}
