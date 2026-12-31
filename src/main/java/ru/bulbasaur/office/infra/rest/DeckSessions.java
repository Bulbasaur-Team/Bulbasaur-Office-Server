package ru.bulbasaur.office.infra.rest;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import ru.bulbasaur.office.usecase.EventLogService;
import org.springframework.web.server.ResponseStatusException;
import ru.bulbasaur.office.infra.security.AuthPrincipal;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.Instant;
import java.util.*;

@Service
@RequiredArgsConstructor
public class DeckSessions {
    private final JdbcTemplate db;
    private final TransactionTemplate transactions;
    private final EventLogService events;
    private final SecureRandom rng = new SecureRandom();
    // Pending links live for three minutes on the single Office instance.
    private final Map<String, Pending> pending = new HashMap<>();
    private record Pending(String ticketHash, Instant expires, UUID owner) {}

    private String secret(int length) {
        byte[] bytes = new byte[length];
        rng.nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }

    private static String hash(String key) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(key.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }

    private static String digest(String header) {
        if (!header.matches("Bearer [0-9a-f]{64}")) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        return hash(header.substring(7));
    }

    private void prune() {
        Instant now = Instant.now();
        pending.values().removeIf(p -> !p.expires().isAfter(now));
    }

    public synchronized String start() {
        prune();
        if (pending.size() >= 512) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS);
        String code;
        do { code = secret(4).toUpperCase(Locale.ROOT); } while (pending.containsKey(code));
        String ticket = secret(32);
        pending.put(code, new Pending(hash(ticket), Instant.now().plusSeconds(180), null));
        return code + ticket;
    }

    public synchronized void confirm(String code, UUID player) {
        prune();
        var p = pending.get(code);
        if (p == null || p.owner() != null)
            throw new ResponseStatusException(HttpStatus.GONE, "Код истёк или уже использован. Запроси новый на консоли.");
        pending.put(code, new Pending(p.ticketHash(), p.expires(), player));
    }

    public synchronized String poll(String header) {
        prune();
        String ticket = digest(header);
        var it = pending.values().iterator();
        while (it.hasNext()) {
            var p = it.next();
            if (!ticket.equals(p.ticketHash())) continue;
            if (p.owner() == null) return null;
            String key = secret(32);
            // Commit the session and its event before consuming the single-use ticket.
            transactions.executeWithoutResult(tx -> {
                db.update("delete from deck_sessions where expires_at <= now()");
                String model = db.queryForObject("""
                        insert into deck_sessions (key_hash, player_id) values (?, ?) returning model
                        """, String.class, hash(key), p.owner());
                String login = db.queryForObject("select login from players where id=?", String.class, p.owner());
                events.deckLinked(login, model);
            });
            it.remove();
            return key;
        }
        throw new ResponseStatusException(HttpStatus.GONE);
    }

    public AuthPrincipal player(String header) {
        return db.query("""
                select p.id, p.login from deck_sessions s join players p on p.id=s.player_id
                where s.key_hash=? and s.expires_at > now()
                """, (rs, row) -> new AuthPrincipal(rs.getObject(1,UUID.class), rs.getString(2)),
                digest(header)).stream().findFirst().orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
    }

    public void logout(String header) {
        unlink("s.key_hash=?", EventLogService.Source.DECK, digest(header));
    }

    public record Device(UUID id, String model, Instant linkedAt) {}
    public record Devices(List<Device> devices, boolean pending) {}

    public Devices devices(UUID player) {
        boolean waiting;
        synchronized (this) {
            prune();
            waiting = pending.values().stream().anyMatch(p -> player.equals(p.owner()));
        }
        var rows = db.query("""
                select device_id, model, linked_at from deck_sessions
                where player_id=? and expires_at > now() order by linked_at desc, device_id
                """, (rs, row) -> new Device(rs.getObject(1, UUID.class), rs.getString(2),
                        rs.getTimestamp(3).toInstant()), player);
        return new Devices(rows, waiting);
    }

    public void revokeDevice(UUID player, UUID device) {
        unlink("s.player_id=? and s.device_id=?", EventLogService.Source.OFFICE, player, device);
    }

    public synchronized void revoke(UUID player) {
        unlink("s.player_id=?", EventLogService.Source.OFFICE, player);
        pending.values().removeIf(p -> player.equals(p.owner()));
    }

    // Only rows actually removed produce events, including when a device retries logout.
    private void unlink(String predicate, EventLogService.Source source, Object... args) {
        transactions.executeWithoutResult(tx -> {
            var removed = db.query("""
                    delete from deck_sessions s using players p
                    where p.id=s.player_id and s.expires_at > now() and %s
                    returning p.login, s.model
                    """.formatted(predicate), (rs, row) -> Map.entry(rs.getString(1), rs.getString(2)), args);
            removed.forEach(device -> events.deckUnlinked(device.getKey(), device.getValue(), source));
        });
    }
}
