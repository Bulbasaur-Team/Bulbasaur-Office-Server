package ru.bulbasaur.office.infra.rest;

import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ru.bulbasaur.office.infra.security.AuthPrincipal;
import ru.bulbasaur.office.usecase.JumpStyleUsecase;
import ru.bulbasaur.office.usecase.JumpStyleUsecase.Settings;

@RestController
@RequestMapping("/api/jump/styles")
@RequiredArgsConstructor
public class JumpStyleController {
    private final JumpStyleUsecase styles;

    @GetMapping
    public Settings settings(@AuthenticationPrincipal AuthPrincipal player) {
        return styles.settings(player.id());
    }

    @PostMapping("/{style}/buy")
    public Settings buy(@AuthenticationPrincipal AuthPrincipal player, @PathVariable String style) {
        return styles.buy(player.id(), player.login(), style);
    }

    @PostMapping("/{style}/select")
    public Settings select(@AuthenticationPrincipal AuthPrincipal player, @PathVariable String style) {
        return styles.select(player.id(), style);
    }
}
