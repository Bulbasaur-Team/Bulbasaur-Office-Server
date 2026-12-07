package ru.bulbasaur.office.infra.persistence.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.io.Serializable;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "player_gift_claims")
@IdClass(PlayerGiftClaimEntity.Pk.class)
@Getter
@Setter
@NoArgsConstructor
public class PlayerGiftClaimEntity {

    @Id
    private UUID playerId;

    @Id
    private String giftCode;

    private Instant claimedAt;

    @Getter
    @Setter
    @NoArgsConstructor
    public static class Pk implements Serializable {
        private UUID playerId;
        private String giftCode;

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof Pk pk)) return false;
            return Objects.equals(playerId, pk.playerId) && Objects.equals(giftCode, pk.giftCode);
        }

        @Override
        public int hashCode() {
            return Objects.hash(playerId, giftCode);
        }
    }
}
