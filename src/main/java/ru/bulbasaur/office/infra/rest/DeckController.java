package ru.bulbasaur.office.infra.rest;

import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import ru.bulbasaur.office.domain.model.GameId;
import ru.bulbasaur.office.infra.security.AuthPrincipal;
import ru.bulbasaur.office.usecase.*;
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
        var id = sessions.player(header).id();
        var data = wardrobe.encode(catalog.execute(id), styles.settings(id).selected(),
                board.valueOf(id, GameId.BULBA_JUMP).orElse(0L), "72x90".equals(portrait));
        return ResponseEntity.ok().contentLength(data.length).body(data);
    }

    @PostMapping("/auth/deck/score")
    public String score(@RequestHeader("Authorization") String header, @RequestBody String value) {
        var player = sessions.player(header);
        if (!value.matches("[0-9]{1,9}")) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        submit.execute(player.id(), player.login(), GameId.BULBA_JUMP, Long.parseLong(value), 5, EventLogService.Source.DECK);
        return "OK";
    }

    @PostMapping("/auth/deck/logout")
    public String logout(@RequestHeader("Authorization") String header) {
        sessions.logout(header);
        return "OK";
    }
}
