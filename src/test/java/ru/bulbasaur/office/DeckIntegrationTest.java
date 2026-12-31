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

    @Test
    void logs_distinguish_deck_and_browser_and_only_record_real_links(
            @org.springframework.beans.factory.annotation.Autowired org.springframework.jdbc.core.JdbcTemplate db) {
        String login = "deck"+System.nanoTime();
        String token = given().contentType(ContentType.JSON)
                .body(java.util.Map.of("login",login,"password","secret123"))
                .post("/api/auth/register").then().statusCode(200).extract().path("token");
        String key = link(token);
        var console = given().auth().oauth2(key).contentType(ContentType.TEXT);
        console.body("12345").post(DECK+"score").then().statusCode(200);
        console.body("111").post(DECK+"score").then().statusCode(200);
        given().auth().oauth2(token).contentType(ContentType.JSON).body("{\"value\":222}")
                .post("/api/leaderboard/bulbajump").then().statusCode(200);
        console.post(DECK+"logout").then().statusCode(200);
        console.post(DECK+"logout").then().statusCode(200);

        link(token);
        var web = given().auth().oauth2(token);
        String path = "/api/deck/devices";
        String id = web.get(path).jsonPath().getString("devices[0].id");
        given().auth().oauth2(registerPlayer()).delete(path+"/"+id).then().statusCode(204);
        web.delete(path+"/"+id).then().statusCode(204);
        web.delete(path+"/"+id).then().statusCode(204);
        link(token);
        link(token);
        web.post("/api/deck/revoke").then().statusCode(204);
        web.post("/api/deck/revoke").then().statusCode(204);

        String actor = "Бульбазавр "+login;
        String deck = actor+" (используя Bulba Deck)";
        var lines = db.queryForList("select message from event_log where message like ?", String.class, actor+" %");
        assertEquals(4, java.util.Collections.frequency(lines, deck+" привязал Bulba Deck nano"));
        assertEquals(1, java.util.Collections.frequency(lines, deck+" отвязал Bulba Deck nano"));
        assertEquals(3, java.util.Collections.frequency(lines, actor+" отвязал Bulba Deck nano"));
        assertTrue(lines.stream().anyMatch(s -> s.startsWith(deck+" получил ачивку")));
        assertEquals(2, lines.stream().filter(s -> s.startsWith(deck+" сыграл в игру Bulba Jump")).count());
        assertTrue(lines.contains(actor+" сыграл в игру Bulba Jump с результатом 222 очка"));
        assertTrue(lines.stream().noneMatch(s -> s.contains(key)));
    }

    @Test
    void arcade_scores_login_and_separate_jump_record() {
        String login = "Игрок"+System.nanoTime();
        String token = given().contentType(ContentType.JSON)
            .body(java.util.Map.of("login",login,"password","secret123"))
            .post("/api/auth/register").then().statusCode(200).extract().path("token");
        var deck = given().auth().oauth2(link(token)).contentType(ContentType.TEXT);
        deck.body("14567").post(DECK+"score/bulbapivvot").then().statusCode(200);
        deck.body("20").post(DECK+"score/bulbapacker").then().statusCode(200);
        deck.body("2").post(DECK+"score/bulbawordle").then().statusCode(400);
        deck.body("1").post(DECK+"score/bulbawordle").then().statusCode(200);
        deck.body("1").post(DECK+"score/bulbawordle").then().statusCode(200);
        deck.body("1").post(DECK+"score/bulbaguess").then().statusCode(400);
        var sync = deck.post(DECK+"sync").then().statusCode(200).extract();
        assertEquals("14567,2,20", sync.header("X-Deck-Scores"));
        assertEquals(login,new String(java.util.HexFormat.of().parseHex(sync.header("X-Deck-Login")),
                java.nio.charset.StandardCharsets.UTF_8));
        assertEquals(0,ByteBuffer.wrap(sync.asByteArray()).order(ByteOrder.LITTLE_ENDIAN).getInt(8));
    }
}
