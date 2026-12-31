package ru.bulbasaur.office.usecase;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import ru.bulbasaur.office.domain.model.Achievement;
import ru.bulbasaur.office.domain.model.GameId;
import ru.bulbasaur.office.domain.model.Role;
import ru.bulbasaur.office.usecase.dto.JumpSeasonPrizeLine;
import ru.bulbasaur.office.usecase.port.out.EventLogPort;

import java.util.List;
import java.util.Locale;

/**
 * Запись событий Бульба Офиса в журнал в виде, похожем на логи микросервиса.
 * Текст события формируется здесь, оболочку строки (время, уровень, логгер)
 * добавляет слой представления при выдаче.
 */
@Service
@RequiredArgsConstructor
public class EventLogService {

    private static final String INFO = "INFO";

    private final EventLogPort log;

    public enum Source {
        OFFICE, DECK;

        String actor(String login) {
            return "Бульбазавр " + login + (this == DECK ? " (используя Bulba Deck)" : "");
        }
    }

    public void deckLinked(String login, String model) {
        log.append(INFO, "bulba-deck-service", Source.DECK.actor(login) + " привязал " + model);
    }

    public void deckUnlinked(String login, String model, Source source) {
        log.append(INFO, "bulba-deck-service", source.actor(login) + " отвязал " + model);
    }

    public void playerRegistered(String login) {
        log.append(INFO, "registration-service", "Зарегистрировался новый Бульбазавр: " + login);
    }

    public void achievementGranted(String login, Achievement achievement, Source source) {
        log.append(INFO, "achievement-service",
                source.actor(login) + " получил ачивку «" + achievement.title() + "»");
    }

    public void wotdSolved(String login, GameId game, int attempts, Source source) {
        log.append(INFO, "wotd-service",
                source.actor(login) + " отгадал слово дня в " + gameTitle(game)
                        + " за " + attempts + " " + attemptsWord(attempts));
    }

    public void roleChanged(String login, Role role) {
        log.append(INFO, "player-service",
                "Бульбазавр " + login + " сменил роль, теперь он " + roleTitle(role));
    }

    public void leaderboardEntry(String login, GameId game, int position, long value, Source source) {
        log.append(INFO, "leaderboard-service",
                source.actor(login) + " сыграл в игру " + gameTitle(game)
                        + " и попал в лидерборд на " + position + " место с результатом " + result(game, value));
    }

    public void gamePlayed(String login, GameId game, long value, Source source) {
        log.append(INFO, "leaderboard-service",
                source.actor(login) + " сыграл в игру " + gameTitle(game)
                        + " с результатом " + result(game, value));
    }

    /** Партия аэрохоккея: счёт в пользу победителя или ничья. */
    public void airHockeyPlayed(String redLogin, String blueLogin, int redScore, int blueScore, String winnerLogin) {
        String score = redScore + ":" + blueScore;
        String outcome;
        if (winnerLogin == null || winnerLogin.isBlank()) {
            outcome = "ничья";
        } else {
            outcome = "в пользу " + winnerLogin;
        }
        log.append(INFO, "airhockey-service",
                "Бульбазавры " + redLogin + " и " + blueLogin
                        + " сыграли в аэрохоккей, счёт " + score + " " + outcome);
    }

    public void jumpStyleBought(String login, String style, long price) {
        log.append(INFO, "bulba-jump-service",
                "Бульбазавр " + login + " купил стиль «" + style + "» для Bulba Jump за " + price + " BC");
    }

    public void wardrobeItemBought(String login, String itemName, long price) {
        log.append(INFO, "wardrobe-service",
                "Бульбазавр " + login + " купил «" + itemName + "» за " + price + " Bulba Coins");
    }

    public void wardrobeItemSold(String login, String itemName, long refund) {
        log.append(INFO, "wardrobe-service",
                "Бульбазавр " + login + " продал «" + itemName + "» за " + refund + " Bulba Coins");
    }

    public void quizLevelReached(String login, int level) {
        log.append(INFO, "bulbaquiz-service",
                "Бульбазавр " + login + " перешел на " + level + " уровень в Bulba Quiz");
    }

    public void quizChestOpened(String login, String reward) {
        log.append(INFO, "bulbaquiz-service",
                "Бульбазавр " + login + " открыл сундук и получил " + reward);
    }

    public void questStarted(String login, String questTitle) {
        log.append(INFO, "quest-service",
                "Бульбазавр " + login + " начал квест «" + questTitle + "»");
    }

    public void questCompleted(String login, String questTitle) {
        log.append(INFO, "quest-service",
                "Бульбазавр " + login + " завершил квест «" + questTitle + "»");
    }

    public void newYearGiftClaimed(String login, String summary) {
        log.append(INFO, "gift-service",
                "Бульбазавр " + login + " забрал новогодний подарок: " + summary);
    }

    public void snowballHit(String attackerLogin, String targetLogin) {
        log.append(INFO, "snowball-service",
                "Бульбазавр " + attackerLogin + " попал снежком в бульбазавра " + targetLogin);
    }

    /** Призы за закрытый сезон Bulba Jump — одна строка на принтер в дата-центре. */
    public void jumpSeasonRewarded(int seasonNumber, List<JumpSeasonPrizeLine> places) {
        if (places.isEmpty()) {
            log.append(INFO, "jump-season-service",
                    "Сезон " + seasonNumber + " Bulba Jump завершился без результатов, Bulba Coins не начислялись");
            return;
        }
        StringBuilder message = new StringBuilder();
        message.append("Завершился сезон ").append(seasonNumber)
                .append(" Bulba Jump. Начислены Bulba Coins: ");
        for (int i = 0; i < places.size(); i++) {
            if (i > 0) {
                message.append(", ");
            }
            JumpSeasonPrizeLine place = places.get(i);
            message.append(place.place()).append(" место — ").append(place.login())
                    .append(" (").append(place.score()).append(" ").append(pointsWord(place.score()))
                    .append(", ").append(place.coins()).append(" Bulba Coins)");
        }
        log.append(INFO, "jump-season-service", message.toString());
    }

    private static String gameTitle(GameId game) {
        return switch (game) {
            case BULBA_JUMP -> "Bulba Jump";
            case BULBA_PACKER -> "Bulba Packer";
            case BULBA_RACING -> "Bulba Racing";
            case BULBA_PARKING -> "Bulba Parking";
            case BULBA_TANKS -> "Bulba Tanks";
            case BULBA_COLORS -> "Bulba Colors";
            case BULBA_SURKI -> "Bulba Surki";
            case BULBA_PIVVOT -> "Bulba Pivvot";
            case BULBA_GUESS -> "Bulba Guess";
            case BULBA_WORDLE -> "Bulba Wordle";
            case BULBA_QUIZ -> "Bulba Quiz";
        };
    }

    private static String roleTitle(Role role) {
        return switch (role) {
            case DEV -> "бэкендер";
            case DEV_FE -> "фронтендер";
            case QA -> "тестировщик";
            case LEAD -> "тимлид";
            case ANALYSIS -> "аналитик";
            case DESIGN -> "дизайнер";
            case PRODUCT_OWNER -> "продакт-оунер";
        };
    }

    private static String result(GameId game, long value) {
        return switch (game) {
            case BULBA_PARKING -> String.format(Locale.ROOT, "%.1f с", value / 1000.0);
            case BULBA_PIVVOT -> String.format(Locale.ROOT, "%.1f с", value / 1000.0);
            case BULBA_GUESS, BULBA_WORDLE -> value + " " + wordsWord(value);
            case BULBA_QUIZ -> value + " " + levelWord(value);
            case BULBA_JUMP, BULBA_PACKER, BULBA_RACING, BULBA_TANKS, BULBA_COLORS, BULBA_SURKI -> value + " " + pointsWord(value);
        };
    }

    private static String attemptsWord(long n) {
        return plural(n, "попытку", "попытки", "попыток");
    }

    private static String wordsWord(long n) {
        return plural(n, "слово", "слова", "слов");
    }

    private static String pointsWord(long n) {
        return plural(n, "очко", "очка", "очков");
    }

    private static String levelWord(long n) {
        return plural(n, "уровень", "уровня", "уровней");
    }

    private static String plural(long n, String one, String few, String many) {
        long mod100 = Math.abs(n) % 100;
        long mod10 = mod100 % 10;
        if (mod100 >= 11 && mod100 <= 14) {
            return many;
        }
        if (mod10 == 1) {
            return one;
        }
        if (mod10 >= 2 && mod10 <= 4) {
            return few;
        }
        return many;
    }
}
