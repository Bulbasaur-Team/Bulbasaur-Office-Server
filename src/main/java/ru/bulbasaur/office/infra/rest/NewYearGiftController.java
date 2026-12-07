package ru.bulbasaur.office.infra.rest;

import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ru.bulbasaur.office.infra.rest.dto.NewYearGiftResponse;
import ru.bulbasaur.office.infra.security.AuthPrincipal;
import ru.bulbasaur.office.usecase.ClaimNewYearGiftUsecase;
import ru.bulbasaur.office.usecase.GetNewYearGiftUsecase;

import java.time.Instant;

@RestController
@RequestMapping("/api/new-year/gift")
@RequiredArgsConstructor
public class NewYearGiftController {

    private final GetNewYearGiftUsecase getGift;
    private final ClaimNewYearGiftUsecase claimGift;

    @GetMapping
    public NewYearGiftResponse get(@AuthenticationPrincipal AuthPrincipal player) {
        return NewYearGiftResponse.from(getGift.execute(player.id(), Instant.now()));
    }

    @PostMapping("/claim")
    public NewYearGiftResponse claim(@AuthenticationPrincipal AuthPrincipal player) {
        return NewYearGiftResponse.from(claimGift.execute(player.id(), player.login(), Instant.now()));
    }
}
