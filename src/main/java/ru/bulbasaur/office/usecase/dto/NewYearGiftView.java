package ru.bulbasaur.office.usecase.dto;

import ru.bulbasaur.office.domain.model.GiftReward;
import ru.bulbasaur.office.domain.model.NewYearGift;

import java.time.Instant;
import java.util.List;

public record NewYearGiftView(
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

    public static NewYearGiftView of(NewYearGift gift, boolean claimed, Instant now, long balance) {
        List<Reward> rewards = gift.rewards().stream()
                .map(NewYearGiftView::toReward)
                .toList();
        return new NewYearGiftView(
                gift.code(),
                gift.greeting(),
                gift.availableFrom(),
                gift.availableUntil(),
                now,
                gift.phase(now, claimed).wire(),
                claimed,
                balance,
                rewards);
    }

    private static Reward toReward(GiftReward reward) {
        return new Reward(reward.kind().name(), reward.code(), reward.title(), reward.amount());
    }
}
