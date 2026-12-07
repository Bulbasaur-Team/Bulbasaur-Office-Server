package ru.bulbasaur.office.usecase;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.bulbasaur.office.domain.model.NewYearGift;
import ru.bulbasaur.office.usecase.dto.NewYearGiftView;
import ru.bulbasaur.office.usecase.port.out.BulbaCoinRepositoryPort;
import ru.bulbasaur.office.usecase.port.out.GiftClaimRepositoryPort;

import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class GetNewYearGiftUsecase {

    private final GiftClaimRepositoryPort claims;
    private final BulbaCoinRepositoryPort coins;

    @Transactional(readOnly = true)
    public NewYearGiftView execute(UUID playerId, Instant now) {
        NewYearGift gift = NewYearGift.NY_2027;
        return NewYearGiftView.of(gift, claims.exists(playerId, gift.code()), now, coins.balanceOf(playerId));
    }
}
