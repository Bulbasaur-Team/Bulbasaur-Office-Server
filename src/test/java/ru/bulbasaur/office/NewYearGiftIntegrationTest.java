package ru.bulbasaur.office;

import io.restassured.http.ContentType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import ru.bulbasaur.office.domain.model.BulbaCoinKind;
import ru.bulbasaur.office.domain.model.GiftPhase;
import ru.bulbasaur.office.domain.model.NewYearGift;
import ru.bulbasaur.office.infra.persistence.repository.PlayerJpaRepository;
import ru.bulbasaur.office.usecase.ClaimNewYearGiftUsecase;
import ru.bulbasaur.office.usecase.GetNewYearGiftUsecase;
import ru.bulbasaur.office.usecase.dto.NewYearGiftView;
import ru.bulbasaur.office.usecase.port.out.BulbaCoinRepositoryPort;

import java.time.Instant;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NewYearGiftIntegrationTest extends BaseIntegrationTest {

    @Autowired
    private GetNewYearGiftUsecase getGift;

    @Autowired
    private ClaimNewYearGiftUsecase claimGift;

    @Autowired
    private PlayerJpaRepository playerRepository;

    @Autowired
    private BulbaCoinRepositoryPort coins;

    @BeforeEach
    void cleanUp() {
        playerRepository.deleteAll();
    }

    @Test
    void httpStatus_followsTheWindow_andDoesNotDependOnTheWallClock() {
        String token = register("ny-http", "secret123");

        String phase = given().header("Authorization", bearer(token))
                .when().get("/api/new-year/gift")
                .then().statusCode(200)
                .body("code", equalTo(NewYearGift.NY_2027.code()))
                .body("greeting", equalTo("С новым 2027 годом!"))
                .body("claimed", equalTo(false))
                .body("rewards[0].kind", equalTo("COINS"))
                .body("rewards[0].amount", equalTo(20270))
                .body("rewards[0].title", equalTo("20270 Bulba Coins"))
                .extract().path("phase");

        String serverNow = given().header("Authorization", bearer(token))
                .when().get("/api/new-year/gift")
                .then().statusCode(200)
                .extract().path("serverNow");
        String availableAt = given().header("Authorization", bearer(token))
                .when().get("/api/new-year/gift")
                .then().extract().path("availableAt");
        String endsAt = given().header("Authorization", bearer(token))
                .when().get("/api/new-year/gift")
                .then().extract().path("endsAt");

        Instant now = Instant.parse(serverNow);
        boolean claimed = false;
        String expected = NewYearGift.NY_2027.phase(now, claimed).wire();
        assertEquals(expected, phase);
        assertEquals(NewYearGift.NY_2027.availableFrom(), Instant.parse(availableAt));
        assertEquals(NewYearGift.NY_2027.availableUntil(), Instant.parse(endsAt));

        if ("ready".equals(phase)) {
            int before = given().header("Authorization", bearer(token))
                    .when().get("/api/new-year/gift")
                    .then().statusCode(200)
                    .extract().path("balance");
            given().header("Authorization", bearer(token))
                    .when().post("/api/new-year/gift/claim")
                    .then().statusCode(200)
                    .body("phase", equalTo("claimed"))
                    .body("claimed", equalTo(true))
                    .body("greeting", equalTo("С новым 2027 годом!"))
                    .body("balance", equalTo(before + 20270));
            given().header("Authorization", bearer(token))
                    .when().post("/api/new-year/gift/claim")
                    .then().statusCode(400)
                    .body("message", equalTo("Подарок уже забран"));
        } else {
            given().header("Authorization", bearer(token))
                    .when().post("/api/new-year/gift/claim")
                    .then().statusCode(400);
        }
    }

    @Test
    void claim_grants2027CoinsOnce_onlyInsideTheWindow() {
        register("ny-window", "secret123");
        UUID playerId = playerRepository.findByLogin("ny-window").orElseThrow().getId();
        Instant opens = NewYearGift.NY_2027.availableFrom();
        Instant lastSecond = NewYearGift.NY_2027.availableUntil().minusSeconds(1);
        Instant closed = NewYearGift.NY_2027.availableUntil();

        long start = coins.balanceOf(playerId);
        NewYearGiftView before = getGift.execute(playerId, opens.minusSeconds(1));
        assertEquals(GiftPhase.COUNTDOWN.wire(), before.phase());
        assertFalse(before.claimed());
        assertThrows(IllegalArgumentException.class,
                () -> claimGift.execute(playerId, "ny-window", opens.minusSeconds(1)));
        assertEquals(start, coins.balanceOf(playerId));

        NewYearGiftView taken = claimGift.execute(playerId, "ny-window", opens);
        assertEquals("claimed", taken.phase());
        assertTrue(taken.claimed());
        assertEquals("С новым 2027 годом!", taken.greeting());
        assertEquals(start + 20270, taken.balance());
        assertEquals(20270, taken.rewards().getFirst().amount());
        assertTrue(coins.existsLedger(playerId, BulbaCoinKind.NEW_YEAR_GIFT, "ny_2027:coins"));

        assertThrows(IllegalArgumentException.class,
                () -> claimGift.execute(playerId, "ny-window", lastSecond));
        assertEquals(start + 20270, coins.balanceOf(playerId));
        assertEquals("claimed", getGift.execute(playerId, closed).phase());

        register("ny-late", "secret123");
        UUID lateId = playerRepository.findByLogin("ny-late").orElseThrow().getId();
        IllegalArgumentException closedError = assertThrows(IllegalArgumentException.class,
                () -> claimGift.execute(lateId, "ny-late", closed));
        assertEquals("Подарок уже исчез", closedError.getMessage());
        assertEquals("closed", getGift.execute(lateId, closed).phase());

        long lateStart = coins.balanceOf(lateId);
        NewYearGiftView inTime = claimGift.execute(lateId, "ny-late", lastSecond);
        assertEquals(lateStart + 20270, inTime.balance());
    }

    private String register(String login, String password) {
        String body = jsonMapper.writeValueAsString(new AuthPayload(login, password));
        return given().contentType(ContentType.JSON).body(body)
                .when().post("/api/auth/register")
                .then().statusCode(200)
                .extract().path("token");
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }

    private record AuthPayload(String login, String password) {
    }
}
