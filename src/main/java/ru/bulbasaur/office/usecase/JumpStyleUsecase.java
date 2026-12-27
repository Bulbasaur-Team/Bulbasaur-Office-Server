package ru.bulbasaur.office.usecase;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.bulbasaur.office.domain.model.BulbaCoinKind;
import ru.bulbasaur.office.usecase.port.out.BulbaCoinRepositoryPort;
import ru.bulbasaur.office.usecase.port.out.JumpStyleRepositoryPort;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional
public class JumpStyleUsecase {
    private static final long PRICE = 5000;
    private static final Map<String, String> PAID = Map.of(
            "space", "Space", "doodle", "Doodle Jump", "new-year", "New Year", "cyberpunk", "Cyberpunk");

    private final JumpStyleRepositoryPort styles;
    private final BulbaCoinRepositoryPort coins;
    private final DebitBulbaCoinsUsecase debit;
    private final EventLogService events;

    public record Settings(String selected, List<String> purchased, long price, long balance) {}

    @Transactional(readOnly = true)
    public Settings settings(UUID id) {
        return new Settings(styles.selected(id), styles.purchases(id), PRICE, coins.balanceOf(id));
    }

    public Settings buy(UUID id, String login, String style) {
        String name = PAID.get(style);
        if (name == null) throw new IllegalArgumentException("Стиль недоступен для покупки");
        if (!styles.purchases(id).contains(style) &&
                debit.execute(id, PRICE, BulbaCoinKind.JUMP_STYLE_BUY, style, "Стиль Bulba Jump: " + name)) {
            events.jumpStyleBought(login, name, PRICE);
        }
        styles.select(id, style);
        return settings(id);
    }

    public Settings select(UUID id, String style) {
        if (!"default".equals(style) && !(PAID.containsKey(style) && styles.purchases(id).contains(style))) {
            throw new IllegalArgumentException("Стиль не куплен");
        }
        styles.select(id, style);
        return settings(id);
    }
}
