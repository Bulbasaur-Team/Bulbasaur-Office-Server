package ru.bulbasaur.office;

import io.restassured.http.ContentType;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;
import java.nio.*;
import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.*;

@TestPropertySource(properties="deck.assets=bundled")
class DeckIntegrationTest extends BaseIntegrationTest {
    private static final String DECK="/api/auth/deck/";

    @Test
    void pairing_sync_score_and_revoke() {
        String login = "deck"+System.nanoTime();
        String token = given().contentType(ContentType.JSON)
            .body(java.util.Map.of("login",login,"password","secret123"))
            .post("/api/auth/register").then().statusCode(200).extract().path("token");
        var user = given().header("Authorization","Bearer "+token);
        String pair = given().post(DECK+"start").then().statusCode(200).extract().asString();
        assertTrue(pair.matches("[A-F0-9]{8}[a-f0-9]{64}"));
        var ticket=given().header("Authorization","Bearer "+pair.substring(8));
        ticket.post(DECK+"poll").then().statusCode(202);
        ticket.post(DECK+"sync").then().statusCode(401);
        String code = "{\"code\":\""+pair.substring(0,8)+"\"}";
        given().contentType(ContentType.JSON).body(code).post("/api/deck/confirm").then().statusCode(403);
        user.contentType(ContentType.JSON).body(code).post("/api/deck/confirm").then().statusCode(204);
        user.post("/api/deck/confirm").then().statusCode(410);
        String key = ticket.post(DECK+"poll").then().statusCode(200).extract().asString();
        assertTrue(key.matches("[a-f0-9]{64}"));
        ticket.post(DECK+"poll").then().statusCode(410);
        var deck=given().header("Authorization","Bearer "+key);
        deck.get("/api/wardrobe/catalog").then().statusCode(403);
        deck.contentType(ContentType.TEXT).body("1234").post(DECK+"score").then().statusCode(200);
        byte[] bytes = deck.post(DECK+"sync").then().statusCode(200).extract().asByteArray();
        var data=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        assertEquals("BD02",new String(bytes,0,4,java.nio.charset.StandardCharsets.US_ASCII));
        assertEquals(0,data.get(4));
        assertEquals(3,data.get(5));
        assertEquals(1234,data.getInt(8));
        assertEquals(12+data.getShort(6)+1530*3,bytes.length);
        user.post("/api/deck/revoke").then().statusCode(204);
        deck.post(DECK+"sync").then().statusCode(401);
    }
}
