package ru.bulbasaur.office.infra.ws;

import org.junit.jupiter.api.Test;
import ru.bulbasaur.office.usecase.EventLogService;
import ru.bulbasaur.office.usecase.dto.LogEvent;
import ru.bulbasaur.office.usecase.port.out.EventLogPort;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class SnowballTest {

    @Test
    void hitIsLoggedWithBothLogins() {
        List<String> messages = new ArrayList<>();
        EventLogPort port = new EventLogPort() {
            @Override
            public void append(String level, String logger, String message) {
                messages.add(logger + " " + message);
            }

            @Override
            public List<LogEvent> recent(int limit) {
                return List.of();
            }
        };
        new EventLogService(port).snowballHit("alpha", "beta");
        assertThat(messages).containsExactly(
                "snowball-service Бульбазавр alpha попал снежком в бульбазавра beta");
    }

    @Test
    void floorSnowExpiresAndDoesNotReturn() {
        SnowSplatRegistry registry = new SnowSplatRegistry();
        long expiresAt = System.currentTimeMillis() + 1_000;
        assertThat(registry.place("chill-zone", "throw-1", 10, 20, expiresAt)).isTrue();
        assertThat(registry.snapshot("chill-zone")).hasSize(1);

        assertThat(registry.place("chill-zone", "throw-old", 1, 1, System.currentTimeMillis() - 1)).isFalse();
        assertThat(registry.snapshot("chill-zone")).hasSize(1);
    }
}
