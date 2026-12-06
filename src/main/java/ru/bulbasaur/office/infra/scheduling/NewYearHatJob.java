package ru.bulbasaur.office.infra.scheduling;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import ru.bulbasaur.office.usecase.UnequipNewYearHatUsecase;

/**
 * В 00:00 по Москве снимает новогоднюю шапку, если сезон уже закончился
 * (после 15 января). Повтор при старте — если сервер пропустил полночь.
 */
@Component
@RequiredArgsConstructor
public class NewYearHatJob {

    private final UnequipNewYearHatUsecase unequipNewYearHat;

    @Scheduled(cron = "0 0 0 * * *", zone = "Europe/Moscow")
    public void atMoscowMidnight() {
        unequipNewYearHat.execute();
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onStartup() {
        unequipNewYearHat.execute();
    }
}
