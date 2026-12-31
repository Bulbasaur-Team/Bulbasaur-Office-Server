package ru.bulbasaur.office.infra.rest;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import ru.bulbasaur.office.usecase.dto.WardrobeCatalogView;

import java.io.*;
import java.net.URI;
import java.net.http.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;

@Component
public class DeckWardrobe {
    private static final List<String> STYLES = List.of("default","space","doodle","new-year","cyberpunk");
    private static final int SIZE = 1530;
    private static final int PIXELS = 72 * 90;
    private static final int PORTRAIT = PIXELS * 2 + PIXELS / 8;
    private final URI source;
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    private Instant retryAt = Instant.MIN;
    private Map<String,byte[]> cache;

    public DeckWardrobe(@Value("${deck.assets:}") String url, @Value("${app.cors.origin}") String site) throws IOException {
        source = URI.create(url.isBlank() ? site + "/Bulbasaur-Office/deck-hd.bin" : url);
        try (var stream = DeckWardrobe.class.getResourceAsStream("/deck.bin")) {
            cache = decode(Objects.requireNonNull(stream).readAllBytes());
        }
    }

    static Map<String,byte[]> decode(byte[] pack) throws IOException {
        var in = new DataInputStream(new ByteArrayInputStream(pack));
        int layerSize = switch (in.readInt()) {
            case 0x42444131 -> SIZE;
            case 0x42444132 -> SIZE + PORTRAIT;
            default -> throw new IOException("Invalid deck pack");
        };
        Map<String,byte[]> layers = new HashMap<>();
        while (in.available()>0) {
            String name = new String(in.readNBytes(in.readUnsignedByte()), StandardCharsets.UTF_8);
            byte[] data = in.readNBytes(layerSize);
            if (name.isBlank() || data.length!=layerSize || layers.put(name,data)!=null)
                throw new IOException("Invalid deck layer");
        }
        if (!layers.keySet().containsAll(List.of("body","body_no_ears","bottom_black_shorts","top_hoodie_black")))
            throw new IOException("Incomplete deck pack");
        return Map.copyOf(layers);
    }

    // Public, version-independent pack published with the website. No credentials sent.
    private synchronized Map<String,byte[]> layers() {
        if (Instant.now().isBefore(retryAt)) return cache;
        retryAt = Instant.now().plusSeconds(60);
        if (source.toString().equals("bundled")) return cache;
        try {
            var request = HttpRequest.newBuilder(source).timeout(Duration.ofSeconds(3)).GET().build();
            var response = client.send(request,HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode()==200 && response.body().length<=2_000_000)
                cache = decode(response.body());
        } catch (IOException ignored) {
            // Keep the last complete pack if the website is offline or mid-release.
        } catch (InterruptedException ex) { Thread.currentThread().interrupt(); }
        return cache;
    }

    public byte[] encode(WardrobeCatalogView catalog, String style, long best, boolean requestPortrait) {
        var images = layers();
        var a = catalog.appearance();
        var names = new ArrayList<String>();
        names.add(a.hat()==null ? "body" : "body_no_ears");
        names.add(Objects.requireNonNullElse(a.bottom(),"bottom_black_shorts"));
        names.add(Objects.requireNonNullElse(a.top(),"top_hoodie_black"));
        if (a.shoes()!=null) names.add(a.shoes());
        if (a.glasses()!=null) names.add(a.glasses());
        if (a.hat()!=null) names.add(a.hat());
        var index = new StringBuilder();
        catalog.items().forEach(i -> index.append(i.code()).append(i.owned() ? "\t1\n" : "\t0\n"));
        byte[] codes = index.toString().getBytes(StandardCharsets.UTF_8);
        if (codes.length>16384 || !images.keySet().containsAll(names))
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Обновление гардероба ещё не готово");
        int length = 12 + codes.length + SIZE * names.size();
        // Keep BD02 for old firmware, the bundled pack and the C6 response size limit.
        boolean hd = requestPortrait && images.get("body").length == SIZE + PORTRAIT
                && length + PORTRAIT <= 26000;
        var packet = ByteBuffer.allocate(length + (hd ? PORTRAIT : 0)).order(ByteOrder.LITTLE_ENDIAN);
        packet.put((hd ? "BD03" : "BD02").getBytes(StandardCharsets.US_ASCII))
              .put((byte)Math.max(0,STYLES.indexOf(style)))
              .put((byte)names.size()).putShort((short)codes.length).putInt((int)best).put(codes);
        names.forEach(name -> packet.put(images.get(name), 0, SIZE));
        if (hd) {
            for (String name : names) overlay(packet.array(), length, images.get(name));
        }
        return packet.array();
    }

    // Only the composed menu portrait is sent. Each pixel is RGB565 plus one visibility bit.
    static void overlay(byte[] dest, int offset, byte[] layer) {
        for (int i = 0; i < PIXELS; i++) {
            int mask = PIXELS * 2 + (i >> 3);
            int bit = 128 >> (i & 7);
            if ((layer[SIZE + mask] & bit) == 0) continue;
            dest[offset + mask] |= (byte)bit;
            dest[offset + i*2] = layer[SIZE + i*2];
            dest[offset + i*2 + 1] = layer[SIZE + i*2 + 1];
        }
    }
}
