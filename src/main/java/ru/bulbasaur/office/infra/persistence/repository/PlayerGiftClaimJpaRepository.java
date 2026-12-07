package ru.bulbasaur.office.infra.persistence.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import ru.bulbasaur.office.infra.persistence.entity.PlayerGiftClaimEntity;

import java.time.Instant;
import java.util.UUID;

public interface PlayerGiftClaimJpaRepository
        extends JpaRepository<PlayerGiftClaimEntity, PlayerGiftClaimEntity.Pk> {

    boolean existsByPlayerIdAndGiftCode(UUID playerId, String giftCode);

    @Modifying
    @Query(value = """
            insert into player_gift_claims (player_id, gift_code, claimed_at)
            values (:playerId, :giftCode, :claimedAt)
            on conflict do nothing
            """, nativeQuery = true)
    int insertIfAbsent(
            @Param("playerId") UUID playerId,
            @Param("giftCode") String giftCode,
            @Param("claimedAt") Instant claimedAt);
}
