package com.sakan.property.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sakan.common.exception.ResourceNotFoundException;
import com.sakan.support.tags.UnitTest;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

@UnitTest
class SupabaseImageStorageTest {

    private static final String SERVICE_KEY = "test-service-role-key";
    private static final String BUCKET = "property-images";

    private HttpServer server;
    private SupabaseImageStorage storage;
    private final AtomicReference<RecordedRequest> lastRequest = new AtomicReference<>();
    private final AtomicReference<StubResponse> nextResponse = new AtomicReference<>();

    private record RecordedRequest(
            String method,
            String path,
            String authorization,
            String apikey,
            String contentType,
            String upsert,
            byte[] body) {}

    private record StubResponse(int status, byte[] body) {}

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", this::handle);
        server.start();
        String baseUrl = "http://127.0.0.1:" + server.getAddress().getPort() + "/";
        storage = new SupabaseImageStorage(HttpClient.newHttpClient(), baseUrl, SERVICE_KEY, BUCKET);
    }

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop(0);
        }
    }

    private void handle(HttpExchange exchange) throws IOException {
        byte[] body = exchange.getRequestBody().readAllBytes();
        lastRequest.set(new RecordedRequest(
                exchange.getRequestMethod(),
                exchange.getRequestURI().getPath(),
                exchange.getRequestHeaders().getFirst("Authorization"),
                exchange.getRequestHeaders().getFirst("apikey"),
                exchange.getRequestHeaders().getFirst("Content-Type"),
                exchange.getRequestHeaders().getFirst("x-upsert"),
                body));
        StubResponse stub = nextResponse.get();
        byte[] respBody = stub.body();
        exchange.sendResponseHeaders(stub.status(), respBody.length == 0 ? -1 : respBody.length);
        if (respBody.length > 0) {
            exchange.getResponseBody().write(respBody);
        }
        exchange.close();
    }

    @Test
    void saveUploadsJpegWithAuthAndUpsertHeaders() throws IOException {
        UUID id = UUID.randomUUID();
        byte[] bytes = new byte[] {1, 2, 3, 4};
        nextResponse.set(new StubResponse(200, "{}".getBytes(StandardCharsets.UTF_8)));

        String key = storage.save(id, "full", bytes);

        assertThat(key).isEqualTo(id + "-full.jpg");
        RecordedRequest req = lastRequest.get();
        assertThat(req.method()).isEqualTo("POST");
        assertThat(req.path()).isEqualTo("/storage/v1/object/" + BUCKET + "/" + key);
        assertThat(req.authorization()).isEqualTo("Bearer " + SERVICE_KEY);
        assertThat(req.apikey()).isEqualTo(SERVICE_KEY);
        assertThat(req.contentType()).isEqualTo("image/jpeg");
        assertThat(req.upsert()).isEqualTo("true");
        assertThat(req.body()).isEqualTo(bytes);
    }

    @Test
    void loadReturnsObjectBytesOn200() throws IOException {
        String key = UUID.randomUUID() + "-thumb.jpg";
        byte[] expected = new byte[] {9, 8, 7};
        nextResponse.set(new StubResponse(200, expected));

        byte[] actual = storage.load(key);

        assertThat(actual).isEqualTo(expected);
        RecordedRequest req = lastRequest.get();
        assertThat(req.method()).isEqualTo("GET");
        assertThat(req.path()).isEqualTo("/storage/v1/object/" + BUCKET + "/" + key);
        assertThat(req.authorization()).isEqualTo("Bearer " + SERVICE_KEY);
        assertThat(req.apikey()).isEqualTo(SERVICE_KEY);
    }

    @Test
    void loadThrowsResourceNotFoundOn404AndSupabase400NotFound() {
        String key = UUID.randomUUID() + "-full.jpg";
        nextResponse.set(new StubResponse(404, new byte[0]));
        assertThatThrownBy(() -> storage.load(key)).isInstanceOf(ResourceNotFoundException.class);

        nextResponse.set(new StubResponse(400,
                "{\"statusCode\":\"404\",\"error\":\"not_found\",\"message\":\"Object not found\"}"
                        .getBytes(StandardCharsets.UTF_8)));
        assertThatThrownBy(() -> storage.load(key)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void deleteSucceedsOn200And404AndSupabase400NotFound() {
        String key = UUID.randomUUID() + "-full.jpg";
        nextResponse.set(new StubResponse(200, "{}".getBytes(StandardCharsets.UTF_8)));
        assertThatCode(() -> storage.delete(key)).doesNotThrowAnyException();

        nextResponse.set(new StubResponse(404, new byte[0]));
        assertThatCode(() -> storage.delete(key)).doesNotThrowAnyException();

        nextResponse.set(new StubResponse(400,
                "{\"statusCode\":\"404\",\"error\":\"not_found\",\"message\":\"Object not found\"}"
                        .getBytes(StandardCharsets.UTF_8)));
        assertThatCode(() -> storage.delete(key)).doesNotThrowAnyException();

        RecordedRequest req = lastRequest.get();
        assertThat(req.method()).isEqualTo("DELETE");
        assertThat(req.path()).isEqualTo("/storage/v1/object/" + BUCKET + "/" + key);
    }

    @Test
    void rejectsInvalidVariantAndInvalidKeys() {
        UUID id = UUID.randomUUID();
        assertThatThrownBy(() -> storage.save(id, "raw", new byte[] {1}))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> storage.load("../secret.jpg"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> storage.delete("not-a-uuid.jpg"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> storage.resolve(id + "-full.jpg"))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void constructorFailsFastWhenRequiredSettingsAreBlank() {
        assertThatThrownBy(() -> new SupabaseImageStorage("", SERVICE_KEY, BUCKET))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new SupabaseImageStorage("https://proj.supabase.co", "   ", BUCKET))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new SupabaseImageStorage("https://proj.supabase.co", SERVICE_KEY, ""))
                .isInstanceOf(IllegalStateException.class);
    }
}
