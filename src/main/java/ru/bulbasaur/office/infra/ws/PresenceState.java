package ru.bulbasaur.office.infra.ws;

import lombok.Getter;
import lombok.experimental.Accessors;
import org.springframework.web.socket.WebSocketSession;
import ru.bulbasaur.office.domain.model.PlayerAppearance;
import ru.bulbasaur.office.infra.ws.dto.SnowPatchDto;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Присутствие одного подключённого игрока: неизменяемые идентификаторы сессии и
 * изменяемые внешность/локация/позиция. Меняемые поля volatile — их читает поток рассылки,
 * а пишет поток обработки сообщений этой сессии.
 */
@Getter
@Accessors(fluent = true)
public class PresenceState {

    private final String sessionId;
    private final WebSocketSession session;
    private final UUID playerId;
    private final String login;

    private volatile PlayerAppearance appearance;
    private volatile String locationId;
    private volatile double x;
    private volatile double y;
    private volatile boolean facing;

    // Предмет в лапах: остальные рисуют его на игроке и видят, как он едет с ним между локациями.
    private volatile String heldItemId;
    private volatile String heldItemType;

    /** Снежки на спрайте. Едут с игроком между локациями, каждый живёт полчаса. */
    private final List<SnowPatchDto> snowPatches = new CopyOnWriteArrayList<>();

    /** Сколько снежков в лапах (0…100). Картинка одна, запас — число. */
    private volatile int snowballCount;

    public PresenceState(WebSocketSession session, UUID playerId, String login) {
        this.sessionId = session.getId();
        this.session = session;
        this.playerId = playerId;
        this.login = login;
    }

    public void place(PlayerAppearance appearance, String locationId, double x, double y, boolean facing) {
        this.appearance = appearance;
        this.locationId = locationId;
        this.x = x;
        this.y = y;
        this.facing = facing;
    }

    public void setAppearance(PlayerAppearance appearance) {
        this.appearance = appearance;
    }

    public void moveTo(double x, double y, boolean facing) {
        this.x = x;
        this.y = y;
        this.facing = facing;
    }

    public void hold(String itemId, String itemType) {
        this.heldItemId = itemId;
        this.heldItemType = itemType;
    }

    public void dropHeld() {
        this.heldItemId = null;
        this.heldItemType = null;
        this.snowballCount = 0;
    }

    /** Первый снежок из холодильника: в лапах уже snowball, запас был пуст. */
    public void grantFirstSnowball() {
        if (snowballCount == 0) {
            snowballCount = 1;
        }
    }

    /** Ещё один снежок к уже взятым. false — это не снежки или запас полный. */
    public boolean addSnowball() {
        if (!"snowball".equals(heldItemType) || snowballCount <= 0 || snowballCount >= 100) {
            return false;
        }
        snowballCount++;
        return true;
    }

    /**
     * Тратит один снежок на бросок.
     * @return сколько осталось, либо -1 если бросать нечего
     */
    public int consumeSnowball() {
        if (snowballCount <= 0 || !"snowball".equals(heldItemType)) {
            return -1;
        }
        snowballCount--;
        if (snowballCount == 0) {
            dropHeld();
        }
        return snowballCount;
    }

    /** Прилепить снежок. Если их больше пятнадцати — самые старые снимаются, их throwId возвращаются. */
    public List<String> addSnow(SnowPatchDto patch) {
        snowPatches.removeIf(existing -> existing.throwId().equals(patch.throwId()));
        snowPatches.add(patch);
        List<String> dropped = new ArrayList<>();
        while (snowPatches.size() > 15) {
            dropped.add(snowPatches.remove(0).throwId());
        }
        return dropped;
    }

    public List<String> sweepSnow(long now) {
        List<String> removed = new ArrayList<>();
        snowPatches.removeIf(patch -> {
            if (now < patch.expiresAt()) {
                return false;
            }
            removed.add(patch.throwId());
            return true;
        });
        return removed;
    }

    /** true — игрок уже прислал join и получил локацию (до этого он невидим для остальных). */
    public boolean isPlaced() {
        return appearance != null && locationId != null;
    }
}
