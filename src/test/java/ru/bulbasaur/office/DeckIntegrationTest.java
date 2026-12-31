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

    private String registerPlayer() {
        return given().contentType(ContentType.JSON)
            .body(java.util.Map.of("login","deck"+System.nanoTime(),"password","secret123"))
            .post("/api/auth/register").then().statusCode(200).extract().path("token");
    }

    private String link(String token) {
        String pair = given().post(DECK+"start").then().statusCode(200).extract().asString();
        given().auth().oauth2(token).contentType(ContentType.JSON)
            .body(java.util.Map.of("code",pair.substring(0,8))).post("/api/deck/confirm").then().statusCode(204);
        assertTrue(given().auth().oauth2(token).get("/api/deck/devices").jsonPath().getBoolean("pending"));
        return given().auth().oauth2(pair.substring(8)).post(DECK+"poll").then().statusCode(200).extract().asString();
    }

    @Test
    void list_and_unlink_only_own_active_devices(@org.springframework.beans.factory.annotation.Autowired
            org.springframework.jdbc.core.JdbcTemplate db) {
        String path = "/api/deck/devices";
        String me = registerPlayer(), other = registerPlayer();
        String first = link(me), second = link(me);
        given().get(path).then().statusCode(403);
        given().auth().oauth2(first).get(path).then().statusCode(403);
        var list = given().auth().oauth2(me).get(path).then().statusCode(200).extract().jsonPath();
        assertFalse(list.getBoolean("pending"));
        assertEquals(2,list.getList("devices").size());
        assertEquals(java.util.Set.of("id","model","linkedAt"),list.getMap("devices[0]").keySet());
        assertEquals("Bulba Deck nano",list.getString("devices[0].model"));
        java.time.Instant.parse(list.getString("devices[0].linkedAt"));
        String id = list.getString("devices[0].id");
        assertTrue(given().auth().oauth2(other).get(path).jsonPath().getList("devices").isEmpty());
        given().auth().oauth2(other).delete(path+"/"+id).then().statusCode(204);
        given().auth().oauth2(second).post(DECK+"sync").then().statusCode(200);
        given().auth().oauth2(me).delete(path+"/"+id).then().statusCode(204);
        given().auth().oauth2(second).post(DECK+"sync").then().statusCode(401);
        given().auth().oauth2(first).post(DECK+"sync").then().statusCode(200);
        assertEquals(1,given().auth().oauth2(me).get(path).jsonPath().getList("devices").size());
        db.update("update deck_sessions set expires_at=now() where device_id=?",
                java.util.UUID.fromString(list.getString("devices[1].id")));
        assertTrue(given().auth().oauth2(me).get(path).jsonPath().getList("devices").isEmpty());
    }
}
