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
    void deck_leaderboard_includes_personal_rank_below_top_and_read_only_wordle() {
        var deck = given().auth().oauth2(link(registerPlayer())).contentType(ContentType.TEXT);
        assertEquals("OK", deck.body("20").post(DECK+"score/bulbapacker").then().statusCode(200).extract().asString());
        for (int i=0; i<5; i++) {
            given().auth().oauth2(link(registerPlayer())).contentType(ContentType.TEXT)
                    .body(String.valueOf(100+i*10)).post(DECK+"score/bulbapacker").then().statusCode(200);
        }
        deck.header("X-Deck-Leaderboard","LB01");
        var pack = readBoard(deck.body("10").post(DECK+"score/bulbapacker"));
        assertTrue(pack.getInt(4) >= 6);
        assertEquals(20, pack.getLong(8));
        assertEquals(5, pack.get(16));
        var jump = readBoard(deck.body("987654321").post(DECK+"score"));
        assertTrue(jump.getInt(4)>0);
        assertEquals(987654321L, jump.getLong(8));
        assertEquals(14567L, readBoard(deck.body("14567").post(DECK+"score/bulbapivvot")).getLong(8));
        String path = DECK+"leaderboard/bulbawordle";
        given().post(path).then().statusCode(401);
        assertEquals(0, readBoard(deck.post(path)).getInt(4));
        assertEquals(1, readBoard(deck.body("1").post(DECK+"score/bulbawordle")).getLong(8));
        assertEquals(1, readBoard(deck.post(path)).getLong(8));
    }

    private ByteBuffer readBoard(io.restassured.response.Response response) {
        var bytes = response.then().statusCode(200).extract().asByteArray();
        assertEquals("LB01", new String(bytes,0,4,java.nio.charset.StandardCharsets.US_ASCII));
        var board = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        board.position(17);
        for (int i=0; i<board.get(16); i++) {
            long value = board.getLong();
            if (board.get()!=0) assertEquals(board.getLong(8), value);
            int size = Byte.toUnsignedInt(board.get());
            assertTrue(size>0);
            board.position(board.position()+size);
        }
        assertFalse(board.hasRemaining());
        return board;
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
    @Test
    void retries_do_not_count_twice_and_undated_jump_is_lifetime_only(
            @org.springframework.beans.factory.annotation.Autowired org.springframework.jdbc.core.JdbcTemplate db) {
        var deck = given().auth().oauth2(link(registerPlayer())).contentType(ContentType.TEXT);
        String id = "0123456789abcdef0123456789abcdef";
        String path = DECK+"results/bulbawordle";
        for (int i=0;i<2;i++)
            assertEquals(1,readBoard(deck.body(id+" 0 1").post(path)).getLong(8));
        assertEquals(2,readBoard(deck.body("f"+id.substring(1)+" 0 1").post(path)).getLong(8));
        for (int i=0;i<2;i++)
            assertEquals(2,readBoard(deck.body("d"+id.substring(1)+" 0 0").post(path)).getLong(8));
        deck.body(id+" 0 2").post(path).then().statusCode(400);
        deck.body(id+" 0 1").post(DECK+"results/bulbaguess").then().statusCode(400);
        assertEquals(1234,readBoard(deck.body("a"+id.substring(1)+" 0 1234").post(DECK+"results/bulbajump")).getLong(8));
        String count = "select count(*) from jump_season_score where player_id in (select player_id from deck_receipts where attempt_id=?)";
        var receipt = java.util.UUID.fromString("a1234567-89ab-cdef-0123-456789abcdef");
        assertEquals(0,db.queryForObject(count,Integer.class,receipt));
        String now = Long.toString(java.time.Instant.now().getEpochSecond());
        readBoard(deck.body("b"+id.substring(1)+" "+now+" 1200").post(DECK+"results/bulbajump"));
        assertEquals(1,db.queryForObject(count,Integer.class,receipt));
    }

    @Test
    void daily_resumes_and_awards_once() {
        String token = registerPlayer();
        var deck = given().auth().oauth2(link(token)).contentType(ContentType.TEXT);
        String path = DECK+"daily";
        var first = ByteBuffer.wrap(deck.body("get").post(path).then().statusCode(200).extract().asByteArray())
                .order(ByteOrder.LITTLE_ENDIAN);
        assertEquals("WD01",new String(first.array(),0,4,java.nio.charset.StandardCharsets.US_ASCII));
        int date=first.getInt(4), answer=first.getInt(8);
        // Submit a valid dictionary word other than today's answer.
        String guess="аббат";
        int wrong=0;
        for(int i=0;i<5;i++)wrong|=(guess.charAt(i)-'а')<<(i*5);
        if(wrong==answer) {
            wrong=0;
            for(int i=0;i<5;i++)wrong|=("абзац".charAt(i)-'а')<<(i*5);
        }
        assertEquals(0,deck.body((date-1)+" "+answer).post(path).then().statusCode(200).extract().asByteArray()[12]);
        assertEquals(1,deck.body(date+" "+wrong).post(path).then().statusCode(200).extract().asByteArray()[12]);
        var stale=deck.body(date+" "+answer).post(path).then().statusCode(200).extract().asByteArray();
        assertEquals(0, stale[13]);
        for(int i=0;i<2;i++){
            var done=deck.body(date+" "+wrong+" "+answer).post(path).then().statusCode(200).extract().asByteArray();
            assertEquals(2,done[12]);
            assertEquals(1,done[13]);
            assertEquals(2,ByteBuffer.wrap(done).order(ByteOrder.LITTLE_ENDIAN).getLong(38+8));
        }
        var web=given().auth().oauth2(token).get("/api/wotd/bulbawordle/progress").then().statusCode(200).extract().jsonPath();
        assertTrue(web.getBoolean("solved"));
        assertEquals(2,web.getList("guesses").size());
        assertEquals(1,readBoard(deck.post(DECK+"leaderboard/bulbawordle")).getLong(8));
    }
}
