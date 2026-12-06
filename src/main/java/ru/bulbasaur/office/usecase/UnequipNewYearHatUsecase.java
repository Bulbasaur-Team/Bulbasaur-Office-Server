package ru.bulbasaur.office.usecase;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.bulbasaur.office.domain.model.NewYearSeason;
import ru.bulbasaur.office.domain.model.WardrobeCategory;
import ru.bulbasaur.office.usecase.port.out.WardrobeRepositoryPort;

import java.util.List;
import java.util.UUID;

/** Снимает новогоднюю шапку со всех, кто её носит, когда сезон уже кончился. */
@Service
@RequiredArgsConstructor
public class UnequipNewYearHatUsecase {

    private final WardrobeRepositoryPort wardrobe;
    private final AppearanceBroadcaster appearanceBroadcaster;

    @Transactional
    public int execute() {
        if (NewYearSeason.activeNow()) {
            return 0;
        }
        List<UUID> wearing = wardrobe.playerIdsEquippedWith(NewYearSeason.SANTA_HAT);
        for (UUID playerId : wearing) {
            wardrobe.equip(playerId, WardrobeCategory.HAT, null);
            appearanceBroadcaster.broadcast(playerId, wardrobe.appearanceOf(playerId));
        }
        return wearing.size();
    }
}
