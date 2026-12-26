package ma.medvision.segmentation.client;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

class InferenceClientTest {
    @Test
    void sendsFastApiMultipartFieldsAndCorrelationHeader() throws Exception {
        AtomicReference<String> contentType = new AtomicReference<>();
        AtomicReference<String> body = new AtomicReference<>();
        AtomicReference<String> correlationId = new AtomicReference<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/v1/predict", exchange -> {
            contentType.set(exchange.getRequestHeaders().getFirst("Content-Type"));
            correlationId.set(exchange.getRequestHeaders().getFirst("X-Correlation-Id"));
            body.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] response = "{\"masque_png\":\"AQ==\",\"latence_ms\":12.5,\"surface_px\":4,\"largeur\":64,\"hauteur\":48}"
                    .getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, response.length);
            exchange.getResponseBody().write(response);
            exchange.close();
        });
        server.start();
        var env = new MockEnvironment().withProperty("ai-inference.url", "http://127.0.0.1:" + server.getAddress().getPort());
        var client = new InferenceClient(env, new ObjectMapper());
        try {
            var prediction = client.predict("unet", "busi", "image/png", new byte[]{1, 2, 3}, "corr-123");
            assertEquals("AQ==", prediction.maskBase64());
            assertEquals(12.5, prediction.latencyMs());
            assertEquals(4, prediction.area());
            assertEquals(64, prediction.width());
            assertEquals(48, prediction.height());
            assertNotNull(contentType.get());
            assertTrue(contentType.get().startsWith("multipart/form-data"), contentType.get());
            assertTrue(body.get().contains("name=\"modele\""));
            assertTrue(body.get().contains("name=\"dataset\""));
            assertTrue(body.get().contains("name=\"image\"; filename=\"exam-image\""));
            assertEquals("corr-123", correlationId.get());
        } finally {
            client.close();
            server.stop(0);
        }
    }
}
