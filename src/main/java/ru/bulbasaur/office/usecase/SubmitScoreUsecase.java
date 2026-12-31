package ru.bulbasaur.office.usecase;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import ru.bulbasaur.office.domain.model.BulbaCoinKind;
import ru.bulbasaur.office.domain.model.GameId;
import ru.bulbasaur.office.usecase.dto.LeaderboardView;
import ru.bulbasaur.office.usecase.port.out.LeaderboardRepositoryPort;

import java.time.Instant;
import java.util.UUID;

/** Отправка результата (сохраняется лучший) и возврат обновлённого лидерборда. */
@Service
@RequiredArgsConstructor
public class SubmitScoreUsecase {

    /** Победа в обычном Bulba Guess, не в слове дня. */
    private static final long GUESS_WIN_REWARD = 200;

    private final LeaderboardRepositoryPort leaderboard;
    private final GetLeaderboardUsecase getLeaderboard;
    private final RecheckAchievementsUsecase recheckAchievements;
    private final EventLogService eventLog;
    private final CreditBulbaCoinsUsecase credit;
    private final JumpSeasonUsecase jumpSeasons;

    public LeaderboardView execute(UUID playerId, String login, GameId game, long value, int limit) {
        return execute(playerId, login, game, value, limit, EventLogService.Source.OFFICE);
    }

    public LeaderboardView execute(UUID playerId, String login, GameId game, long value, int limit, EventLogService.Source source) {
        return execute(playerId, login, game, value, limit, source, Instant.now());
    }

    public LeaderboardView execute(UUID playerId, String login, GameId game, long value, int limit,
                                   EventLogService.Source source, Instant playedAt) {
        Integer previousRank = leaderboard.valueOf(playerId, game)
                .map(v -> (int) leaderboard.betterCount(game, v, game.direction()) + 1)
                .orElse(null);

        leaderboard.submit(playerId, game, value, game.direction(), game.accumulate());
        if (game == GameId.BULBA_JUMP) {
            // Сезонный рекорд живёт отдельно: в зачёт идёт попытка внутри окна, даже если вечный рекорд выше.
            jumpSeasons.record(playerId, value, Instant.now(), playedAt);
        }
        if (game == GameId.BULBA_GUESS && value == 1) {
            credit.execute(playerId, GUESS_WIN_REWARD, BulbaCoinKind.GUESS_WIN,
                    "guess:win:" + UUID.randomUUID(),
                    "Bulba Guess: победа");
        }
        recheckAchievements.execute(playerId, source);
        LeaderboardView view = getLeaderboard.execute(game, playerId, login, limit);
        // Для консоли фиксируем и попытки за пределами видимого топа.
        if (view.me() != null && view.me().rank() <= view.top().size()) {
            int rank = view.me().rank();
            if (previousRank == null || previousRank != rank) {
                eventLog.leaderboardEntry(login, game, rank, view.me().value(), source);
            } else {
                eventLog.gamePlayed(login, game, value, source);
            }
        } else if (source == EventLogService.Source.DECK) {
            eventLog.gamePlayed(login, game, value, source);
        }
        return view;
    }
}
