package ru.bulbasaur.office;

import io.restassured.http.ContentType;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import ru.bulbasaur.office.infra.persistence.repository.EventLogJpaRepository;
import ru.bulbasaur.office.infra.persistence.repository.PlayerJpaRepository;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.equalTo;
import static org.junit.jupiter.api.Assertions.assertEquals;

class JumpStyleIntegrationTest extends BaseIntegrationTest {
    @Autowired PlayerJpaRepository players;
    @Autowired EventLogJpaRepository events;

    @Test
    void purchase_is_permanent_and_logged_once() {
        String token = given().contentType(ContentType.JSON)
                .body("{\"login\":\"jumper\",\"password\":\"secret123\"}")
                .post("/api/auth/register").then().statusCode(200).extract().path("token");
        var auth = given().header("Authorization", "Bearer " + token);
        String url = "/api/jump/styles";
        auth.get(url).then().statusCode(200).body("selected", equalTo("default"), "price", equalTo(5000));
        auth.post(url + "/space/select").then().statusCode(400);
        auth.post(url + "/space/buy").then().statusCode(400);
        var player = players.findByLogin("jumper").orElseThrow();
        long initial = player.getBulbaCoinBalance();
        player.setBulbaCoinBalance(initial + 5000);
        players.save(player);
        auth.post(url + "/default/buy").then().statusCode(400);
        auth.post(url + "/unknown/buy").then().statusCode(400);
        for (int i = 0; i < 2; i++) {
            auth.post(url + "/space/buy").then().statusCode(200)
                    .body("selected", equalTo("space"), "balance", equalTo((int) initial),
                            "purchased", contains("space"));
        }
        auth.post(url + "/default/select").then().statusCode(200);
        auth.get(url).then().body("selected", equalTo("default"), "purchased", contains("space"));
        auth.post(url + "/space/select").then().statusCode(200);
        auth.get(url).then().body("selected", equalTo("space"));
        assertEquals(1, events.findAll().stream().filter(e -> e.getMessage().contains("jumper")
                && e.getMessage().contains("Space") && e.getMessage().contains("5000")).count());
    }
}
