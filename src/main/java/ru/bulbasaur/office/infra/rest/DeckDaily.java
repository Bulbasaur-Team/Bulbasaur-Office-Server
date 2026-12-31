package ru.bulbasaur.office.infra.rest;

import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import ru.bulbasaur.office.infra.security.AuthPrincipal;
import ru.bulbasaur.office.usecase.*;
import ru.bulbasaur.office.usecase.dto.*;
import ru.bulbasaur.office.usecase.port.out.DayPort;
import ru.bulbasaur.office.usecase.port.out.WotdSeedPort;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.*;

import static ru.bulbasaur.office.domain.model.GameId.BULBA_WORDLE;

@Component
class DeckDaily {
    private final DayPort day;
    private final WotdSeedPort seeds;
    private final GetWotdProgressUsecase get;
    private final SaveWotdProgressUsecase save;
    private final GetWotdLeaderboardUsecase leaderboard;
    private final List<String> words;
    private final Map<Integer,String> dictionary = new HashMap<>();

    DeckDaily(DayPort day, WotdSeedPort seeds, GetWotdProgressUsecase get,
              SaveWotdProgressUsecase save, GetWotdLeaderboardUsecase leaderboard) throws IOException {
        this.day=day;
        this.seeds=seeds;
        this.get=get;
        this.save=save;
        this.leaderboard=leaderboard;
        var text = new ClassPathResource("deck-wordle.txt").getContentAsString(StandardCharsets.UTF_8);
        words = text.lines().map(w -> w.trim().toLowerCase(Locale.ROOT).replace('ё','е'))
                .filter(w -> w.length()==5).toList();
        for (String word : words) dictionary.put(pack(word), word);
    }

    private int pack(String word) {
        int bits=0;
        for (int i=0; i<5; i++) bits |= (word.charAt(i)-'а') << (5*i);
        return bits;
    }

    record State(byte[] header, LeaderboardView board) {}

    State exchange(AuthPrincipal player, String body, int limit) {
        var today = day.today();
        // Keep the original file order and unsigned FNV-1a used by src/data/wotd.ts.
        int hash = 0x811c9dc5;
        for (char c : seeds.seed(BULBA_WORDLE.code(), today).toCharArray()) hash = (hash ^ c)*0x01000193;
        var answer = words.get(Integer.remainderUnsigned(hash, words.size()));
        WotdProgressView state;
        if ("get".equals(body)) {
            state = get.execute(BULBA_WORDLE, player.id());
        } else {
            if (!body.matches("[0-9]{1,6}( [0-9]{1,8}){1,6}")) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
            var fields = body.split(" ");
            if (Long.parseLong(fields[0]) != today.toEpochDay()) {
                state = get.execute(BULBA_WORDLE, player.id());
            } else {
                List<String> guesses = new ArrayList<>();
                for (int i=1; i<fields.length; i++) {
                    var guess = dictionary.get(Integer.parseInt(fields[i]));
                    if (guess==null || guesses.contains(answer)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
                    guesses.add(guess);
                }
                var command = new SaveWotdProgressCommand(player.id(), BULBA_WORDLE,
                        guesses.contains(answer), guesses.size(), guesses);
                state = save.execute(command, today, EventLogService.Source.DECK);
            }
        }
        var board = leaderboard.execute(new GetWotdLeaderboardQuery(BULBA_WORDLE, player.id(), player.login(), limit));
        if (!today.equals(day.today())) throw new ResponseStatusException(HttpStatus.CONFLICT);
        var guesses = state.guesses().stream().filter(w -> w.matches("[а-я]{5}")).limit(6).toList();
        var header = ByteBuffer.allocate(38).order(ByteOrder.LITTLE_ENDIAN);
        header.put("WD01".getBytes(StandardCharsets.US_ASCII)).putInt((int)today.toEpochDay())
                .putInt(pack(answer)).put((byte)guesses.size()).put((byte)(state.solved()?1:0));
        guesses.forEach(w -> header.putInt(pack(w)));
        return new State(header.array(),board);
    }
}
