package ru.bulbasaur.office.usecase.port.out;

import java.time.Instant;
import java.util.UUID;

public interface GiftClaimRepositoryPort {

    boolean exists(UUID playerId, String giftCode);

    /** true — строка вставлена, false — подарок уже числится за игроком. */
    boolean insert(UUID playerId, String giftCode, Instant claimedAt);
}
