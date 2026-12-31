package ru.bulbasaur.office.usecase;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import ru.bulbasaur.office.domain.model.BulbaCoinKind;
import ru.bulbasaur.office.domain.model.GameId;
import ru.bulbasaur.office.usecase.dto.StoredPlayer;
import ru.bulbasaur.office.usecase.dto.WotdProgressView;
import ru.bulbasaur.office.usecase.dto.SaveWotdProgressCommand;
import ru.bulbasaur.office.usecase.dto.WotdProgressUpsert;
import ru.bulbasaur.office.usecase.port.out.LeaderboardRepositoryPort;
import ru.bulbasaur.office.usecase.port.out.PlayerRepositoryPort;
import ru.bulbasaur.office.usecase.port.out.WotdProgressRepositoryPort;
import ru.bulbasaur.office.usecase.port.out.DayPort;

import java.time.LocalDate;
import org.springframework.transaction.annotation.Transactional;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class SaveWotdProgressUsecase {

    private final WotdProgressRepositoryPort progress;
    private final DayPort day;
    private final RecheckAchievementsUsecase recheckAchievements;
    private final LeaderboardRepositoryPort leaderboard;
    private final PlayerRepositoryPort players;
    private final EventLogService eventLog;
    private final CreditBulbaCoinsUsecase credit;

    @Transactional
    public WotdProgressView execute(SaveWotdProgressCommand command) {
        return execute(command, day.today(), EventLogService.Source.OFFICE);
    }

    @Transactional
    public WotdProgressView execute(SaveWotdProgressCommand command, LocalDate today, EventLogService.Source source) {
        if (command.game() == GameId.BULBA_WORDLE) progress.lockPlayer(command.playerId());
        Optional<WotdProgressView> existing = progress.findPlayerProgress(command.playerId(), command.game(), today);

        if (existing.map(WotdProgressView::solved).orElse(false)) {
            return existing.get();
        }

        // нельзя проставить меньше попыток, чем было
        int prevAttempts = existing.map(WotdProgressView::attempts).orElse(0);
        if (command.game() == GameId.BULBA_WORDLE && existing.isPresent()) {
            var prior = existing.get().guesses();
            if (prevAttempts >= 6 || command.guesses().size() <= prior.size()
                    || !command.guesses().subList(0, prior.size()).equals(prior)) return existing.get();
        }
        if (command.attempts() < prevAttempts) {
            return existing.get();
        }

        progress.upsertPlayerProgress(WotdProgressUpsert.builder()
                .playerId(command.playerId())
                .game(command.game())
                .day(today)
                .solved(command.solved())
                .attempts(command.attempts())
                .guesses(command.guesses())
                .build());
        // Разгаданное слово дня засчитывается и в обычный (накопительный) лидерборд игры.
        // Сюда попадаем только если день ещё не был solved — двойного зачёта не будет.
        if (command.solved()) {
            GameId game = command.game();
            leaderboard.submit(command.playerId(), game, 1, game.direction(), game.accumulate());
            players.findById(command.playerId())
                    .map(StoredPlayer::login)
                    .ifPresent(login -> eventLog.wotdSolved(login, game, command.attempts(), source));
            String gameTitle = game == GameId.BULBA_GUESS ? "Bulba Guess" : "Bulba Wordle";
            credit.execute(command.playerId(), 500, BulbaCoinKind.WOTD_SOLVE,
                    "wotd:" + game.code() + ":" + today,
                    "Слово дня пройдено («" + gameTitle + "»)");
        }
        recheckAchievements.execute(command.playerId(), source);
        return new WotdProgressView(command.solved(), command.attempts(), command.guesses());
    }
}
