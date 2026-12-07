package ru.bulbasaur.office.infra.ws;

import org.springframework.stereotype.Component;
import ru.bulbasaur.office.infra.ws.dto.SnowSplatDto;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Снег на полу: как чашка кофе, живёт полчаса и виден всем в локации.
 * В памяти, при рестарте сервера тает.
 */
@Component
public class SnowSplatRegistry {

    public static final long TTL_MS = 30 * 60 * 1000L;

    private static final int MAX_PER_LOCATION = 80;
    private static final int MAX_ID_LENGTH = 64;

    private final Map<String, Map<String, SnowSplatDto>> byLocation = new ConcurrentHashMap<>();

    public List<SnowSplatDto> snapshot(String locationId) {
        long now = System.currentTimeMillis();
        return itemsOf(locationId).values().stream()
                .filter(item -> now < item.expiresAt())
                .toList();
    }

    /** Положить пятно. false — мусорные данные. При переполнении вытесняется самое старое. */
    public boolean place(String locationId, String throwId, double x, double y, long expiresAt) {
        if (throwId == null || throwId.length() > MAX_ID_LENGTH || expiresAt <= System.currentTimeMillis()) {
            return false;
        }
        Map<String, SnowSplatDto> items = itemsOf(locationId);
        if (items.size() >= MAX_PER_LOCATION && !items.containsKey(throwId)) {
            items.values().stream()
                    .min(Comparator.comparingLong(SnowSplatDto::expiresAt))
                    .ifPresent(oldest -> items.remove(oldest.throwId()));
        }
        items.put(throwId, new SnowSplatDto(throwId, x, y, expiresAt));
        return true;
    }

    public Map<String, List<String>> sweepExpired() {
        long now = System.currentTimeMillis();
        Map<String, List<String>> removed = new ConcurrentHashMap<>();
        for (Map.Entry<String, Map<String, SnowSplatDto>> entry : byLocation.entrySet()) {
            List<String> ids = new ArrayList<>();
            entry.getValue().values().removeIf(item -> {
                if (now < item.expiresAt()) {
                    return false;
                }
                ids.add(item.throwId());
                return true;
            });
            if (!ids.isEmpty()) {
                removed.put(entry.getKey(), ids);
            }
        }
        return removed;
    }

    private Map<String, SnowSplatDto> itemsOf(String locationId) {
        return byLocation.computeIfAbsent(locationId, id -> new ConcurrentHashMap<>());
    }
}
