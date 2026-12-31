package ru.bulbasaur.office.infra.rest;

import java.time.Instant;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import ru.bulbasaur.office.domain.model.GameId;
import ru.bulbasaur.office.infra.security.AuthPrincipal;
import ru.bulbasaur.office.usecase.*;
import ru.bulbasaur.office.usecase.dto.LeaderboardView;
import ru.bulbasaur.office.usecase.port.out.LeaderboardRepositoryPort;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class DeckController {
    private final DeckSessions sessions;
    private final DeckWardrobe wardrobe;
    private final GetWardrobeCatalogUsecase catalog;
    private final JumpStyleUsecase styles;
    private final LeaderboardRepositoryPort board;
    private final SubmitScoreUsecase submit;
    private final GetLeaderboardUsecase leaderboard;
    private final JdbcTemplate db;
    private final DeckDaily daily;
    private final EventLogService events;
    private static final int TOP = 5;

    // These device routes never grant access to endpoints protected by the Office JWT.
    @PostMapping("/auth/deck/start")
    public String start() { return sessions.start(); }

    public record Approval(String code) {}
    @PostMapping("/deck/confirm")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void confirm(@AuthenticationPrincipal AuthPrincipal player, @RequestBody Approval request) {
        sessions.confirm(request.code(), player.id());
    }

    @GetMapping("/deck/devices")
    public ResponseEntity<DeckSessions.Devices> devices(@AuthenticationPrincipal AuthPrincipal player) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(sessions.devices(player.id()));
    }

    @DeleteMapping("/deck/devices/{deviceId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revokeDevice(@AuthenticationPrincipal AuthPrincipal player,
                             @PathVariable("deviceId") java.util.UUID deviceId) {
        sessions.revokeDevice(player.id(), deviceId);
    }

    @PostMapping("/deck/revoke")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revoke(@AuthenticationPrincipal AuthPrincipal player) { sessions.revoke(player.id()); }

    @PostMapping("/auth/deck/poll")
    public ResponseEntity<String> poll(@RequestHeader("Authorization") String header) {
        String key = sessions.poll(header);
        return key == null ? ResponseEntity.accepted().build() : ResponseEntity.ok(key);
    }

    @PostMapping(value="/auth/deck/sync", produces=MediaType.APPLICATION_OCTET_STREAM_VALUE)
    public ResponseEntity<byte[]> sync(@RequestHeader("Authorization") String header,
            @RequestHeader(value="X-Deck-Portrait", defaultValue="") String portrait) {
        var player = sessions.player(header);
        var id = player.id();
        var data = wardrobe.encode(catalog.execute(id), styles.settings(id).selected(),
                board.valueOf(id, GameId.BULBA_JUMP).orElse(0L), "72x90".equals(portrait));
        // Hex keeps Unicode logins safe in HTTP headers and preserves BD02/BD03.
        String login = java.util.HexFormat.of().formatHex(player.login().getBytes(java.nio.charset.StandardCharsets.UTF_8));
        String scores = board.valueOf(id, GameId.BULBA_PIVVOT).orElse(0L) + ","
                + board.valueOf(id, GameId.BULBA_WORDLE).orElse(0L) + ","
                + board.valueOf(id, GameId.BULBA_PACKER).orElse(0L);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .header("X-Deck-Login",login).header("X-Deck-Scores",scores)
                .contentLength(data.length).body(data);
    }

    @PostMapping("/auth/deck/score")
    public ResponseEntity<byte[]> score(@RequestHeader("Authorization") String header,
            @RequestHeader(value="X-Deck-Leaderboard", defaultValue="") String format,
            @RequestBody String value) {
        var player = sessions.player(header);
        if (!value.matches("[0-9]{1,9}")) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        return scoreReply(format, submit.execute(player.id(), player.login(), GameId.BULBA_JUMP, Long.parseLong(value), TOP, EventLogService.Source.DECK));
    }

    // Distinct route prevents older servers from crediting arcade results to Jump.
    @PostMapping("/auth/deck/score/{game}")
    public ResponseEntity<byte[]> arcadeScore(@RequestHeader("Authorization") String header,
                              @RequestHeader(value="X-Deck-Leaderboard", defaultValue="") String format,
                              @PathVariable("game") String game, @RequestBody String value) {
        var player = sessions.player(header);
        GameId id = switch (game) {
            case "bulbapivvot" -> GameId.BULBA_PIVVOT;
            case "bulbawordle" -> GameId.BULBA_WORDLE;
            case "bulbapacker" -> GameId.BULBA_PACKER;
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        };
        if (!value.matches("[0-9]{1,9}")) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        long score = Long.parseLong(value);
        if ((id == GameId.BULBA_WORDLE && score != 1)
                || (id == GameId.BULBA_PIVVOT && score == 0)
                || (id == GameId.BULBA_PACKER && score % 10 != 0))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        return scoreReply(format, submit.execute(player.id(), player.login(), id, score, TOP, EventLogService.Source.DECK));
    }

    // A missed word must not increment the cumulative victory count.
    @PostMapping("/auth/deck/leaderboard/bulbawordle")
    public ResponseEntity<byte[]> wordleBoard(@RequestHeader(value="Authorization", defaultValue="") String header) {
        var player = sessions.player(header);
        return scoreReply("LB01", leaderboard.execute(GameId.BULBA_WORDLE, player.id(), player.login(), TOP));
    }

    private ResponseEntity<byte[]> scoreReply(String format, LeaderboardView view) {
        var response = ResponseEntity.ok().cacheControl(CacheControl.noStore());
        if (!"LB01".equals(format)) {
            return response.contentType(MediaType.TEXT_PLAIN).body("OK".getBytes(StandardCharsets.US_ASCII));
        }
        // Little endian: magic, personal rank (0 = unranked), personal value, row count.
        // Each row is a value, a current-player flag and a length-prefixed UTF-8 login.
        var out = ByteBuffer.allocate(17 + TOP * (10 + 255)).order(ByteOrder.LITTLE_ENDIAN);
        out.put("LB01".getBytes(StandardCharsets.US_ASCII));
        out.putInt(view.me() == null ? 0 : view.me().rank());
        out.putLong(view.me() == null ? 0L : view.me().value());
        out.put((byte)view.top().size());
        for (var row : view.top()) {
            byte[] name = row.login().getBytes(StandardCharsets.UTF_8);
            int length = Math.min(255, name.length);
            while (length < name.length && (name[length] & 0xC0) == 0x80) length--;
            out.putLong(row.value()).put((byte)(row.currentPlayer() ? 1 : 0));
            out.put((byte)length).put(name, 0, length);
        }
        return response.contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(java.util.Arrays.copyOf(out.array(), out.position()));
    }

    // Distinct route: an old server must never accept a retry as a fresh score.
    @Transactional
    @PostMapping("/auth/deck/results/{game}")
    public ResponseEntity<byte[]> result(@RequestHeader("Authorization") String header,
            @PathVariable("game") String game, @RequestBody String body) {
        var player = sessions.player(header);
        var id = GameId.fromCode(game).orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST));
        if (!body.matches("[a-f0-9]{32} [0-9]{1,10} [0-9]{1,9}"))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        var fields = body.split(" ");
        long value = Long.parseLong(fields[2]);
        boolean valid = switch (id) {
            case BULBA_JUMP -> true;
            case BULBA_PACKER -> value % 10 == 0;
            case BULBA_WORDLE -> value <= 1;
            case BULBA_PIVVOT -> value > 0;
            default -> false;
        };
        if (!valid) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        var bytes = ByteBuffer.wrap(java.util.HexFormat.of().parseHex(fields[0]));
        var attempt = new UUID(bytes.getLong(), bytes.getLong());
        int inserted = db.update("insert into deck_receipts(player_id,attempt_id) values (?,?) on conflict do nothing",
                player.id(), attempt);
        boolean missed = id == GameId.BULBA_WORDLE && value == 0;
        if (inserted != 0 && missed) events.gamePlayed(player.login(), id, 0, EventLogService.Source.DECK);
        var view = inserted == 0 || missed ? leaderboard.execute(id, player.id(), player.login(), TOP)
                : submit.execute(player.id(), player.login(), id, value, TOP, EventLogService.Source.DECK,
                        Instant.ofEpochSecond(Long.parseLong(fields[1])));
        return scoreReply("LB01", view);
    }

    @Transactional
    @PostMapping("/auth/deck/daily")
    public ResponseEntity<byte[]> daily(@RequestHeader("Authorization") String header, @RequestBody String body) {
        var state = daily.exchange(sessions.player(header), body, TOP);
        var ranks = scoreReply("LB01", state.board()).getBody();
        byte[] packet = ByteBuffer.allocate(38 + ranks.length).order(ByteOrder.LITTLE_ENDIAN)
                .put(state.header()).put(ranks).array();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(packet);
    }

    @PostMapping("/auth/deck/logout")
    public String logout(@RequestHeader("Authorization") String header) {
        sessions.logout(header);
        return "OK";
    }
}
