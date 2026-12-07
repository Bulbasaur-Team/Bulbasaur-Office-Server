package ru.bulbasaur.office.infra.rest.dto;

import ru.bulbasaur.office.usecase.dto.NewYearGiftView;

import java.time.Instant;
import java.util.List;

public record NewYearGiftResponse(
        String code,
        String greeting,
        Instant availableAt,
        Instant endsAt,
        Instant serverNow,
        String phase,
        boolean claimed,
        long balance,
        List<Reward> rewards
) {

    public record Reward(String kind, String code, String title, long amount) {
    }

    public static NewYearGiftResponse from(NewYearGiftView view) {
        return new NewYearGiftResponse(
                view.code(),
                view.greeting(),
                view.availableAt(),
                view.endsAt(),
                view.serverNow(),
                view.phase(),
                view.claimed(),
                view.balance(),
                view.rewards().stream()
                        .map(r -> new Reward(r.kind(), r.code(), r.title(), r.amount()))
                        .toList());
    }
}
