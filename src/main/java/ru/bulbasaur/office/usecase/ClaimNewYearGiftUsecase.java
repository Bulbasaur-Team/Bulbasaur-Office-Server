package ru.bulbasaur.office.usecase;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.bulbasaur.office.domain.model.BulbaCoinKind;
import ru.bulbasaur.office.domain.model.GiftPhase;
import ru.bulbasaur.office.domain.model.GiftReward;
import ru.bulbasaur.office.domain.model.GiftRewardKind;
import ru.bulbasaur.office.domain.model.NewYearGift;
import ru.bulbasaur.office.usecase.dto.NewYearGiftView;
import ru.bulbasaur.office.usecase.port.out.BulbaCoinRepositoryPort;
import ru.bulbasaur.office.usecase.port.out.GiftClaimRepositoryPort;
import ru.bulbasaur.office.usecase.port.out.WardrobeRepositoryPort;

import java.time.Instant;
import java.util.UUID;
import java.util.stream.Collectors;

/** Забрать подарок под ёлкой. Повторно — нельзя. Награды идемпотентны по коду подарка. */
@Service
@RequiredArgsConstructor
public class ClaimNewYearGiftUsecase {

    private final GiftClaimRepositoryPort claims;
    private final BulbaCoinRepositoryPort coins;
    private final CreditBulbaCoinsUsecase credit;
    private final WardrobeRepositoryPort wardrobe;
    private final EventLogService eventLog;

    @Transactional
    public NewYearGiftView execute(UUID playerId, String login, Instant now) {
        NewYearGift gift = NewYearGift.NY_2027;
        if (claims.exists(playerId, gift.code())) {
            throw new IllegalArgumentException(gift.unavailableMessage(GiftPhase.CLAIMED));
        }
        GiftPhase phase = gift.phase(now, false);
        if (phase != GiftPhase.READY) {
            throw new IllegalArgumentException(gift.unavailableMessage(phase));
        }
        if (!claims.insert(playerId, gift.code(), now)) {
            throw new IllegalArgumentException(gift.unavailableMessage(GiftPhase.CLAIMED));
        }
        for (GiftReward reward : gift.rewards()) {
            apply(playerId, gift, reward);
        }
        eventLog.newYearGiftClaimed(login, gift.rewards().stream()
                .map(GiftReward::title)
                .collect(Collectors.joining(", ")));
        return NewYearGiftView.of(gift, true, now, coins.balanceOf(playerId));
    }

    private void apply(UUID playerId, NewYearGift gift, GiftReward reward) {
        if (reward.kind() == GiftRewardKind.COINS) {
            credit.execute(
                    playerId,
                    reward.amount(),
                    BulbaCoinKind.NEW_YEAR_GIFT,
                    gift.code() + ":" + reward.code(),
                    reward.title());
            return;
        }
        if (reward.kind() == GiftRewardKind.WARDROBE) {
            if (wardrobe.findItem(reward.code(), playerId).isEmpty()) {
                throw new IllegalStateException("В каталоге нет предмета подарка: " + reward.code());
            }
            wardrobe.grantItem(playerId, reward.code());
            return;
        }
        throw new IllegalStateException("Неизвестный тип награды: " + reward.kind());
    }
}
