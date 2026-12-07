package ru.bulbasaur.office.infra.persistence.connector;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import ru.bulbasaur.office.infra.persistence.repository.PlayerGiftClaimJpaRepository;
import ru.bulbasaur.office.usecase.port.out.GiftClaimRepositoryPort;

import java.time.Instant;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class GiftClaimConnector implements GiftClaimRepositoryPort {

    private final PlayerGiftClaimJpaRepository claims;

    @Override
    @Transactional(readOnly = true)
    public boolean exists(UUID playerId, String giftCode) {
        return claims.existsByPlayerIdAndGiftCode(playerId, giftCode);
    }

    @Override
    @Transactional
    public boolean insert(UUID playerId, String giftCode, Instant claimedAt) {
        return claims.insertIfAbsent(playerId, giftCode, claimedAt) > 0;
    }
}
