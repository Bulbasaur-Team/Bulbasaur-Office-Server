package ru.bulbasaur.office.infra.ws.handler;

import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketSession;
import ru.bulbasaur.office.infra.ws.PresenceRegistry;
import ru.bulbasaur.office.infra.ws.PresenceState;
import ru.bulbasaur.office.infra.ws.SnowSplatRegistry;
import ru.bulbasaur.office.infra.ws.WsMessenger;
import ru.bulbasaur.office.infra.ws.dto.ItemReleasedOut;
import ru.bulbasaur.office.infra.ws.dto.SnowHitRemovedOut;
import ru.bulbasaur.office.infra.ws.dto.SnowPatchDto;
import ru.bulbasaur.office.infra.ws.dto.SnowSplatRemovedOut;
import ru.bulbasaur.office.infra.ws.dto.SnowballHitMessage;
import ru.bulbasaur.office.infra.ws.dto.SnowballHitOut;
import ru.bulbasaur.office.infra.ws.dto.SnowballLandMessage;
import ru.bulbasaur.office.infra.ws.dto.SnowballLandOut;
import ru.bulbasaur.office.infra.ws.dto.SnowballThrowMessage;
import ru.bulbasaur.office.infra.ws.dto.SnowballThrownOut;
import ru.bulbasaur.office.usecase.EventLogService;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Броски снежков: полёт рисуют клиенты, попадание и пятна подтверждает сервер. */
@Component
@RequiredArgsConstructor
public class SnowballWsHandler {

    private static final long FLIGHT_MS = 8_000;
    private static final long PLAYER_SNOW_MS = 30 * 60 * 1000L;
    private static final double MAX_RANGE = 1100;
    private static final double THROW_SLACK = 160;
    private static final double MAX_OFFSET = 48;

    private final PresenceRegistry registry;
    private final SnowSplatRegistry splats;
    private final EventLogService eventLog;
    private final WsMessenger messenger;

    private final Map<String, OpenThrow> open = new ConcurrentHashMap<>();

    public void onThrow(WebSocketSession session, SnowballThrowMessage msg) {
        PresenceState state = registry.get(session.getId());
        if (state == null || !state.isPlaced() || msg == null) {
            return;
        }
        if (!validThrow(state, msg)) {
            return;
        }
        OpenThrow flight = new OpenThrow(session.getId(), state.locationId(), msg.x(), msg.y(), System.currentTimeMillis());
        if (open.putIfAbsent(msg.throwId(), flight) != null) {
            return;
        }
        int left = state.consumeSnowball();
        if (left < 0) {
            open.remove(msg.throwId());
            return;
        }
        if (left == 0) {
            messenger.broadcast(state.locationId(), session.getId(), ItemReleasedOut.of(session.getId()));
        }
        messenger.broadcast(state.locationId(), session.getId(),
                SnowballThrownOut.of(msg.throwId(), session.getId(), msg.x(), msg.y(), msg.angle(), msg.facing()));
    }

    /** Ещё один снежок из холодильника, пока запас меньше 100. */
    public void onTake(WebSocketSession session) {
        PresenceState state = registry.get(session.getId());
        if (state == null || !state.isPlaced()) {
            return;
        }
        state.addSnowball();
    }

    public void onLand(WebSocketSession session, SnowballLandMessage msg) {
        PresenceState state = registry.get(session.getId());
        OpenThrow flight = takeFlight(session.getId(), msg == null ? null : msg.throwId());
        if (state == null || !state.isPlaced() || flight == null || msg == null) {
            return;
        }
        if (!flight.locationId.equals(state.locationId()) || !near(flight.x, flight.y, msg.x(), msg.y(), MAX_RANGE)) {
            return;
        }
        long expiresAt = System.currentTimeMillis() + SnowSplatRegistry.TTL_MS;
        if (!splats.place(state.locationId(), msg.throwId(), msg.x(), msg.y(), expiresAt)) {
            return;
        }
        messenger.broadcastAll(state.locationId(), SnowballLandOut.of(msg.throwId(), msg.x(), msg.y(), expiresAt));
    }

    public void onHit(WebSocketSession session, SnowballHitMessage msg) {
        PresenceState state = registry.get(session.getId());
        OpenThrow flight = takeFlight(session.getId(), msg == null ? null : msg.throwId());
        if (state == null || !state.isPlaced() || flight == null || msg == null || msg.targetId() == null) {
            return;
        }
        PresenceState target = registry.get(msg.targetId());
        if (target == null || !target.isPlaced()
                || !state.locationId().equals(target.locationId())
                || target.sessionId().equals(state.sessionId())) {
            return;
        }
        if (!flight.locationId.equals(state.locationId())
                || !near(flight.x, flight.y, target.x(), target.y(), MAX_RANGE)) {
            return;
        }
        double ox = clamp(msg.offsetX(), MAX_OFFSET);
        double oy = clamp(msg.offsetY(), MAX_OFFSET);
        long expiresAt = System.currentTimeMillis() + PLAYER_SNOW_MS;
        List<String> dropped = target.addSnow(new SnowPatchDto(msg.throwId(), ox, oy, expiresAt));
        eventLog.snowballHit(state.login(), target.login());
        messenger.broadcastAll(state.locationId(),
                SnowballHitOut.of(msg.throwId(), target.sessionId(), target.login(), ox, oy, expiresAt));
        for (String throwId : dropped) {
            messenger.broadcastAll(state.locationId(), SnowHitRemovedOut.of(target.sessionId(), throwId));
        }
    }

    @Scheduled(fixedRate = 5_000)
    public void sweep() {
        long now = System.currentTimeMillis();
        open.values().removeIf(flight -> now - flight.startedAt > FLIGHT_MS);
        for (Map.Entry<String, List<String>> entry : splats.sweepExpired().entrySet()) {
            for (String throwId : entry.getValue()) {
                messenger.broadcastAll(entry.getKey(), SnowSplatRemovedOut.of(throwId));
            }
        }
        for (PresenceState state : registry.allPlaced()) {
            for (String throwId : state.sweepSnow(now)) {
                messenger.broadcastAll(state.locationId(), SnowHitRemovedOut.of(state.sessionId(), throwId));
            }
        }
    }

    private OpenThrow takeFlight(String sessionId, String throwId) {
        if (throwId == null || throwId.length() > 64) {
            return null;
        }
        OpenThrow flight = open.remove(throwId);
        if (flight == null || !flight.sessionId.equals(sessionId)) {
            if (flight != null) {
                open.putIfAbsent(throwId, flight);
            }
            return null;
        }
        if (System.currentTimeMillis() - flight.startedAt > FLIGHT_MS) {
            return null;
        }
        return flight;
    }

    private static boolean validThrow(PresenceState state, SnowballThrowMessage msg) {
        if (msg.throwId() == null || msg.throwId().length() < 6 || msg.throwId().length() > 64) {
            return false;
        }
        if (msg.itemId() == null || !msg.itemId().equals(state.heldItemId()) || !"snowball".equals(state.heldItemType())) {
            return false;
        }
        if (!finite(msg.x()) || !finite(msg.y()) || !finite(msg.angle())) {
            return false;
        }
        if (msg.angle() < 0 || msg.angle() > 90) {
            return false;
        }
        return near(state.x(), state.y(), msg.x(), msg.y(), THROW_SLACK);
    }

    private static boolean near(double x1, double y1, double x2, double y2, double max) {
        if (!finite(x2) || !finite(y2)) {
            return false;
        }
        double dx = x1 - x2;
        double dy = y1 - y2;
        return dx * dx + dy * dy <= max * max;
    }

    private static boolean finite(double value) {
        return !Double.isNaN(value) && !Double.isInfinite(value);
    }

    private static double clamp(double value, double limit) {
        if (!finite(value)) {
            return 0;
        }
        return Math.max(-limit, Math.min(limit, value));
    }

    private record OpenThrow(String sessionId, String locationId, double x, double y, long startedAt) {
    }
}
