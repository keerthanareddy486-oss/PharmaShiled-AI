package com.pharmashiled.pharmashiled.assistant;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AssistantLlmClientTests {

    private HttpServer providerStub;
    private AtomicReference<String> authorizationHeader;
    private volatile int responseStatus;
    private volatile String responseBody;
    private volatile long responseDelayMs;
    private AssistantLlmClient client;

    @BeforeEach
    void startLocalProviderStub() throws IOException {
        authorizationHeader = new AtomicReference<>();
        responseStatus = 200;
        responseBody = "{\"choices\":[{\"message\":{\"content\":\"Synthetic answer [1].\"}}]}";
        responseDelayMs = 0;
        providerStub = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        providerStub.createContext("/v1/chat/completions", exchange -> {
            authorizationHeader.set(exchange.getRequestHeaders().getFirst("Authorization"));
            if (responseDelayMs > 0) {
                try {
                    Thread.sleep(responseDelayMs);
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                }
            }
            byte[] bytes = responseBody.getBytes(StandardCharsets.UTF_8);
            try {
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(responseStatus, bytes.length);
                try (OutputStream output = exchange.getResponseBody()) {
                    output.write(bytes);
                }
            } catch (IOException ignored) {
                // A timed-out client may close the connection before the stub writes its response.
            }
        });
        providerStub.start();
        client = new AssistantLlmClient(baseUrl(), "synthetic-test-key", "synthetic-test-model", 500, 500);
    }

    @AfterEach
    void stopLocalProviderStub() {
        if (providerStub != null) {
            providerStub.stop(0);
        }
    }

    @Test
    void sendsOpenAiCompatibleRequestAndReadsTextResponse() {
        String answer = client.complete("Synthetic system prompt", "Synthetic user prompt", List.of());

        assertEquals("Synthetic answer [1].", answer);
        assertEquals("Bearer synthetic-test-key", authorizationHeader.get());
    }

    @Test
    void rejectsInvalidApiKeyWithGenericErrorWithoutEchoingCredentials() {
        responseStatus = 401;
        responseBody = "{\"error\":{\"message\":\"invalid key\"}}";

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> client.complete("system", "user", List.of()));

        assertEquals("Assistant provider request failed.", exception.getMessage());
        assertFalse(exception.getMessage().contains("synthetic-test-key"));
    }

    @Test
    void rejectsInvalidProviderResponseShapes() {
        responseBody = "{\"choices\":[]}";

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> client.complete("system", "user", List.of()));

        assertEquals("Assistant provider returned an invalid response.", exception.getMessage());
    }

    @Test
    void rejectsMalformedJsonResponses() {
        responseBody = "{";

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> client.complete("system", "user", List.of()));

        assertEquals("Assistant provider returned an invalid response.", exception.getMessage());
    }

    @Test
    void enforcesReadTimeout() {
        responseDelayMs = 300;
        AssistantLlmClient shortTimeoutClient = new AssistantLlmClient(
                baseUrl(), "synthetic-test-key", "synthetic-test-model", 500, 50);

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> shortTimeoutClient.complete("system", "user", List.of()));

        assertEquals("Assistant provider request failed.", exception.getMessage());
    }

    @Test
    void rejectsRemoteHttpAndCredentialBearingProviderUrls() {
        assertFalse(new AssistantLlmClient(
                "http://provider.example/v1", "test", "model", 500, 500).isConfigured());
        assertFalse(new AssistantLlmClient(
                "https://user:secret@provider.example/v1", "test", "model", 500, 500).isConfigured());
        assertTrue(client.isConfigured());
    }

    @Test
    void unavailableProviderReturnsGenericFailure() {
        providerStub.stop(0);
        AssistantLlmClient unavailableClient = new AssistantLlmClient(
                baseUrl(), "synthetic-test-key", "synthetic-test-model", 100, 100);

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> unavailableClient.complete("system", "user", List.of()));

        assertEquals("Assistant provider request failed.", exception.getMessage());
    }

    private String baseUrl() {
        return "http://127.0.0.1:" + providerStub.getAddress().getPort() + "/v1";
    }
}
